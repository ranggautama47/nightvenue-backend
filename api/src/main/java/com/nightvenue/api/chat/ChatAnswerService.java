package com.nightvenue.api.chat;

import com.nightvenue.api.businessday.BusinessDateService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Provides local and fallback chat answers from PostgreSQL data.
 *
 * PENDING PM assumptions:
 * 1. All answers are Indonesian-only for this interim round.
 * 2. Menu answers exclude uncategorized products due to the existing repository INNER JOIN.
 * 3. Table status values are displayed as stored (lowercased), without a hardcoded status vocabulary.
 */
@Service
public class ChatAnswerService {

    /** Picks one wording variant for a given seed; must be deterministic. */
    @FunctionalInterface
    interface VariantSelector {
        int select(String seed, int variants);
    }

    private static final VariantSelector DETERMINISTIC_VARIANT =
            (seed, variants) -> Math.floorMod(seed.hashCode(), variants);

    private static final String NO_DATA = "Informasi ini belum tersedia untuk venue ini saat ini.";
    private static final String UNKNOWN_AREA_DISCLAIMER =
            "Jika area yang Anda maksud tidak ada di daftar berikut, area tersebut belum tersedia. ";
    private static final int MAX_ITEMS_PER_CATEGORY = 5;
    private static final int MAX_ITEMS_TOTAL = 30;
    private static final int MAX_QUICK_REPLIES = 3;
    private static final int MAX_QUICK_REPLY_LABEL_CODE_POINTS = 80;
    private static final int MAX_QUICK_REPLY_MESSAGE_CODE_POINTS = 500;

    record AnswerResult(String answer, List<QuickReply> quickReplies) {
        AnswerResult {
            quickReplies = quickReplies == null ? List.of() : List.copyOf(quickReplies);
        }

        static AnswerResult plain(String answer) {
            return new AnswerResult(answer, List.of());
        }
    }
    /**
     * Deterministic Indonesian/English question, domain, connector, preposition, weekday,
     * and time vocabulary. Exact and partial area mentions are removed before this filter.
     */
    private static final Set<String> GENERIC_MINIMUM_SPEND_TOKENS = Set.of(

            "a", "about", "active", "ada", "adakah", "aktif", "all", "am", "an", "and", "any", "apakah",
            "area", "areas", "are", "as", "at", "atau", "afternoon", "apply", "applies", "attached", "be",
            "belanja", "berapa", "berapakah", "besok", "bisa", "boleh", "bandingkan", "between", "can", "compare",
            "comparison", "could", "day", "days", "dengan", "do", "does", "dong", "evening", "exempt",
            "fixed", "for", "friday", "from", "have", "hari", "how", "if", "in", "is", "it", "jam",
            "jika", "jumat", "kamis", "kapan", "ke", "kena", "kemarin", "kalau", "lah", "lebih", "list", "malam",
            "mana", "masing", "mau", "me", "memiliki", "menjadi", "meja", "min", "minimal", "minimalnya",
            "minimum", "minggu", "monday", "month", "morning", "much", "mohon", "my", "nanti", "night",
            "no", "noon", "of", "on", "one", "or", "other", "others", "pagi", "please", "price",
            "prices", "punya", "pukul", "rabu", "require", "requires", "saat", "sabtu", "saturday",
            "sampai", "sebagian", "selasa", "semua", "senin", "siang", "some", "sore", "spend", "sunday",
            "table", "tables", "tanpa", "tell", "that", "the", "then", "there", "this", "thursday",
            "tiap", "today", "tomorrow", "tonight", "to", "tuesday", "untuk", "value", "values",
            "wednesday", "week", "weekday", "weekdays", "weekend", "weekends", "weekly", "what", "when",
            "where", "which", "while", "who", "why", "with", "without", "would", "yang", "next", "nilai",
            "nilainya", "tarif", "pilih", "pilihanku", "pesan", "dinihari", "dan", "vary", "give", "you",
            "di", "ya", "sih", "nih", "tolong", "orang", "harga", "info", "nya", "sini", "buat",
            "zona", "zone", "vs", "versus", "plus", "serta", "s", "t", "d", "m", "ll", "re", "ve",
            "kak", "kakak", "ka", "gan", "bang", "mas", "mbak", "bro", "sis", "om", "pak", "bu",
            "deh", "kok", "halo", "hai", "hi", "gak", "ga", "nggak", "berapaan", "brp", "kalo",
            "tau", "tahu", "disini", "sekarang", "saya", "aku", "tanya", "kira", "makasih", "here",
            "paling", "murah",
            "kan", "tuh", "loh", "lho", "yah", "mah", "doang", "bos", "boss", "guys",
            "mimin", "admin", "cuy", "gimana", "gmn", "kayak", "emang"
    );

    private final ChatRepository chatRepository;
    private final ChatVenueTimeRepository venueTimeRepository;
    private final BusinessDateService businessDateService;
    private final VariantSelector variantSelector;

    @Autowired
    public ChatAnswerService(ChatRepository chatRepository,
                             ChatVenueTimeRepository venueTimeRepository,
                             BusinessDateService businessDateService) {
        this(chatRepository, venueTimeRepository, businessDateService, DETERMINISTIC_VARIANT);
    }

    ChatAnswerService(ChatRepository chatRepository,
                      ChatVenueTimeRepository venueTimeRepository,
                      BusinessDateService businessDateService,
                      VariantSelector variantSelector) {
        this.chatRepository = chatRepository;
        this.venueTimeRepository = venueTimeRepository;
        this.businessDateService = businessDateService;
        this.variantSelector = variantSelector;
    }

    // -------------------------------------------------------------------------
    // Public API
    // -------------------------------------------------------------------------

    public String answerLocal(long venueId, PublicVenueProfile venue, ChatIntent intent) {
        return answerLocal(venueId, venue, intent, "");
    }

    public String answerLocal(long venueId, PublicVenueProfile venue, ChatIntent intent, String message) {
        return answerLocalResult(venueId, venue, intent, message).answer();
    }

    AnswerResult answerLocalResult(long venueId, PublicVenueProfile venue, ChatIntent intent, String message) {
        if (intent == null || !intent.isLocal()) {
            throw new IllegalArgumentException("Intent is not local: " + intent);
        }
        return switch (intent) {
            case OPENING_HOURS       -> AnswerResult.plain(buildOpeningHours(venue));
            case VENUE_AREA          -> AnswerResult.plain(buildVenueArea(venueId, venue));
            case MINIMUM_SPEND       -> buildMinimumSpend(venueId, venue, message);
            case MENU_INFORMATION    -> AnswerResult.plain(buildMenu(venueId, venue));
            case PROMOTION           -> AnswerResult.plain(buildPromotion(venueId, venue));
            case TABLE_AVAILABILITY  -> AnswerResult.plain(buildTableAvailability(venueId, venue));
            case RESERVATION         -> AnswerResult.plain(buildFaq(venueId, venue, intent));
            case BOTTLE_KEEPING      -> AnswerResult.plain(buildFaq(venueId, venue, intent));
            case GENERAL_VENUE_INFORMATION -> AnswerResult.plain(buildGeneralVenueInfo(venueId, venue, intent));
            case GREETING            -> AnswerResult.plain("Halo! Ada yang bisa saya bantu seputar venue ini?");
            case THANKS              -> AnswerResult.plain("Sama-sama! Ada yang bisa saya bantu seputar venue ini?");
            case FAREWELL            -> AnswerResult.plain("Sampai jumpa! Silakan kembali kapan saja jika membutuhkan informasi tentang venue ini.");
            default -> throw new IllegalArgumentException("Intent is not local: " + intent);
        };
    }

    public String answerCourtesyLowConfidence() {
        return "Maaf, saya belum yakin memahami pesan Anda. Bisa jelaskan apa yang ingin Anda ketahui tentang venue ini?";
    }

    public String answerFallback(long venueId, PublicVenueProfile venue, ChatFallbackCategory category) {
        return answerFallback(venueId, venue, category, "");
    }

    public String answerFallback(long venueId, PublicVenueProfile venue, ChatFallbackCategory category, String message) {
        return answerFallbackResult(venueId, venue, category, message).answer();
    }

    AnswerResult answerFallbackResult(long venueId, PublicVenueProfile venue, ChatFallbackCategory category, String message) {
        if (category == null) {
            throw new IllegalArgumentException("Category must not be null");
        }
        return switch (category) {
            case OPENING_HOURS        -> AnswerResult.plain(buildOpeningHours(venue));
            case VENUE_ADDRESS        -> AnswerResult.plain(buildVenueAddress(venue));
            case MINIMUM_SPEND        -> buildMinimumSpend(venueId, venue, message);
            case VENUE_AREA           -> AnswerResult.plain(buildVenueArea(venueId, venue));
            case BOTTLE_KEEPING_POLICY -> AnswerResult.plain(buildFaq(venueId, venue, ChatIntent.BOTTLE_KEEPING));
        };
    }

    public String answerInteraction(long venueId, PublicVenueProfile venue,
                                    ChatClassification.Interaction interaction, Clock clock) {
        String name = venueName(venue);
        String sal = (interaction.salutation() == null || interaction.salutation().isBlank())
                ? "" : " " + interaction.salutation();
        if (interaction.kind() == ChatClassification.Kind.FAREWELL) {
            return interaction.language() == ChatClassification.Language.EN
                    ? "Goodbye" + sal + "! Feel free to come back anytime if you need help with " + name + "."
                    : "Sampai jumpa" + sal + "! Silakan kembali kapan saja jika butuh info seputar " + name + ".";
        }
        if (interaction.kind() == ChatClassification.Kind.THANKS) {
            return interaction.language() == ChatClassification.Language.EN
                    ? "You're welcome! Let me know if you need anything else about " + name + "."
                    : "Sama-sama! Ada yang bisa saya bantu seputar " + name + "?";
        }
        Optional<VenueTimeContext> ctxOpt = venueTimeRepository.findActiveVenueTime(venueId);
        if (interaction.language() == ChatClassification.Language.EN) {
            String timeWord = ctxOpt.map(ctx -> englishTimeWord(clock.instant().atZone(ctx.zone()).getHour()))
                    .orElse(null);
            String greeting = timeWord == null ? "Hello" : "Good " + timeWord;
            return greeting + sal + "! How can I help you with " + name + "?";
        }
        String timeWord = ctxOpt.map(ctx -> indonesianTimeWord(clock.instant().atZone(ctx.zone()).getHour()))
                .orElse(null);
        String greeting = timeWord == null ? "Halo" : "Selamat " + timeWord;
        return greeting + sal + "! Ada yang bisa saya bantu seputar " + name + "?";
    }

    String addCourtesyPrefix(String answer, ChatClassification.CourtesyPrefix courtesyPrefix) {
        if (answer == null || answer.isBlank() || courtesyPrefix == null) {
            return answer;
        }
        String prefix = switch (courtesyPrefix) {
            case GREETING_ID -> "Halo!";
            case GREETING_EN -> "Hello!";
            case THANKS_ID -> "Sama-sama!";
            case THANKS_EN -> "You're welcome!";
        };
        return prefix + " " + answer;
    }

    private static String indonesianTimeWord(int hour) {
        if (hour >= 4 && hour <= 10) return "pagi";
        if (hour >= 11 && hour <= 14) return "siang";
        if (hour >= 15 && hour <= 17) return "sore";
        return "malam";
    }

    private static String englishTimeWord(int hour) {
        if (hour >= 4 && hour <= 11) return "morning";
        if (hour >= 12 && hour <= 17) return "afternoon";
        return "evening";
    }

    public String refusalAnswer() {
        return "Maaf, saya hanya dapat membantu pertanyaan seputar venue NightVenue ini, " +
               "seperti jam buka, menu, area, minimum spend, promo, status meja, dan reservasi.";
    }

    public String advancedAiRequiredAnswer() {
        return "Pertanyaan ini memerlukan asisten AI lanjutan yang belum tersedia saat ini. " +
               "Anda dapat menanyakan jam buka, alamat, menu, area, minimum spend, promo, status meja, atau reservasi.";
    }

    // -------------------------------------------------------------------------
    // Private builders
    // -------------------------------------------------------------------------

    private String buildOpeningHours(PublicVenueProfile venue) {
        return OpeningHoursFormatter.format(venue.openingHours())
            .orElse("Informasi jam operasional belum tersedia untuk venue ini.");
    }

    private String buildVenueAddress(PublicVenueProfile venue) {
        String address = venue.address();
        if (address == null || address.isBlank()) {
            return "Informasi alamat belum tersedia untuk venue ini.";
        }
        return "Alamat " + venueName(venue) + ": " + address + ".";
    }

    private String buildVenueArea(long venueId, PublicVenueProfile venue) {
        List<PublicTableInfo> tables = chatRepository.findActivePublicTables(venueId);
        List<String> areas = new ArrayList<>();
        for (PublicTableInfo t : tables) {
            String area = t.area();
            if (area != null && !area.isBlank() && !areas.contains(area)) {
                areas.add(area);
            }
        }
        if (areas.isEmpty()) return NO_DATA;
        return "Area yang tersedia di " + venueName(venue) + ": " + String.join(", ", areas) + ".";
    }

    private AnswerResult buildMinimumSpend(long venueId, PublicVenueProfile venue, String message) {
        List<PublicTableInfo> tables = chatRepository.findActivePublicTables(venueId);
        if (tables.isEmpty()) return AnswerResult.plain(NO_DATA);

        if (message != null && !message.isBlank()) {
            ChatAreaMatcher.Match match = ChatAreaMatcher.match(message, tables);
            List<String> conjoinedUnknown = meaningfulAreaTokens(match.conjoinedUnresolvedTokens());
            // Only an unresolved token immediately after a connector that follows an area mention
            // is treated as a second requested area; unrelated conjunctions/residual words are ignored.
            if (!conjoinedUnknown.isEmpty()) {
                ChatAreaMatcher.MultiAreaAnalysis multi = ChatAreaMatcher.analyzeMultiArea(message, tables);
                if (multi.hasAreaExclusionNegation()) {
                    return exclusionClarification(tables, multi.excludedDisplayNames());
                }
                if (multi.hasAlternativeConnector() || multi.hasUnresolvedAlternativeConnector()) {
                    if (conjoinedUnknown.size() == 1 && !multi.exactAreas().isEmpty()) {
                        return unknownAreaWithConfirmed(tables, multi.exactAreas(), " atau ");
                    }
                    return unknownArea(tables);
                }
                if (conjoinedUnknown.size() == 1 && !multi.exactAreas().isEmpty()) {
                    return unknownAreaWithConfirmed(tables, multi.exactAreas(), " dan ");
                }
                return unknownArea(tables);
            }
            if (match instanceof ChatAreaMatcher.Matched matched) {
                ChatAreaMatcher.MultiAreaAnalysis multi = ChatAreaMatcher.analyzeMultiArea(message, tables);
                if (multi.hasAreaExclusionNegation()) {
                    return exclusionClarification(tables, multi.excludedDisplayNames());
                }
                if (multi.hasAdjacentUnresolvedAreaCandidate()) {
                    return unknownAreaWithConfirmed(tables, List.of(matched.area()), " dan ");
                }
                return AnswerResult.plain(renderAreaMinimumSpend(venueId, message, matched.area()));
            }
            if (match instanceof ChatAreaMatcher.Ambiguous ambiguous) {
                return buildMultiAreaResponse(message, ambiguous, tables);
            }
            if (match instanceof ChatAreaMatcher.Partial partial) {
                return new AnswerResult("Apakah yang Anda maksud area " + partial.displayNames().get(0) + "?",
                        buildAreaQuickReplies(partial.displayNames()));
            }
            if (match instanceof ChatAreaMatcher.NoMatch noMatch) {
                List<String> markerFollowers = meaningfulAreaTokens(noMatch.areaMarkerFollowers());
                List<String> unresolved = meaningfulAreaTokens(noMatch.unresolvedTokens());
                if (!markerFollowers.isEmpty() || unresolved.size() == 1) {
                    return unknownArea(tables);
                }
                if (unresolved.size() >= 2) {
                    return AnswerResult.plain(UNKNOWN_AREA_DISCLAIMER + buildVenueWideMinimumSpend(tables, venue));
                }
            }
        }
        return AnswerResult.plain(buildVenueWideMinimumSpend(tables, venue));
    }

    private List<String> meaningfulAreaTokens(List<String> tokens) {
        return tokens.stream()
                .filter(token -> !GENERIC_MINIMUM_SPEND_TOKENS.contains(token))
                .filter(token -> !token.chars().allMatch(Character::isDigit))
                .toList();
    }

    private String buildVenueWideMinimumSpend(List<PublicTableInfo> tables, PublicVenueProfile venue) {
        // group by area, first-seen order
        Map<String, long[]> areaMinMax = new LinkedHashMap<>();
        for (PublicTableInfo t : tables) {
            String area = (t.area() == null || t.area().isBlank()) ? "Umum" : t.area();
            long spend = t.minimumSpend();
            areaMinMax.compute(area, (k, arr) -> {
                if (arr == null) return new long[]{spend, spend};
                arr[0] = Math.min(arr[0], spend);
                arr[1] = Math.max(arr[1], spend);
                return arr;
            });
        }

        StringBuilder sb = new StringBuilder("Minimum spend di ").append(venueName(venue)).append(": ");
        boolean first = true;
        for (Map.Entry<String, long[]> e : areaMinMax.entrySet()) {
            if (!first) sb.append("; ");
            first = false;
            sb.append(e.getKey()).append(" ");
            long min = e.getValue()[0];
            long max = e.getValue()[1];
            if (min == max) {
                sb.append(formatRupiah(min));
            } else {
                sb.append(formatRupiah(min)).append(" - ").append(formatRupiah(max));
            }
        }
        sb.append(".");
        return sb.toString();
    }

    private String renderAreaMinimumSpend(long venueId, String message, ChatAreaMatcher.AreaFacts area) {
        List<String> variants = areaMinimumSpendVariants(area);
        String seed = venueId + "|" + ChatAreaMatcher.normalize(message) + "|"
                + ChatAreaMatcher.normalize(area.displayName()) + "|"
                + area.hasZeroMinimumSpend() + "|" + area.minPositiveSpend() + "|" + area.maxPositiveSpend();
        int index = Math.floorMod(variantSelector.select(seed, variants.size()), variants.size());
        return variants.get(index);
    }

    private List<String> areaMinimumSpendVariants(ChatAreaMatcher.AreaFacts area) {
        String name = area.displayName();
        if (area.allValuesZero()) {
            return List.of(
                "Area " + name + " tidak menerapkan minimum spend.",
                "Untuk area " + name + ", tidak ada minimum spend yang berlaku.",
                "Di area " + name + " tidak berlaku minimum spend.");
        }
        if (area.hasZeroMinimumSpend()) {
            String amount = area.positiveValuesIdentical()
                    ? formatRupiah(area.minPositiveSpend())
                    : "berkisar " + formatRupiah(area.minPositiveSpend())
                            + " sampai " + formatRupiah(area.maxPositiveSpend());
            return List.of(
                "Sebagian meja di area " + name + " tidak memiliki minimum spend."
                        + " Untuk meja yang menerapkan minimum spend, nilainya " + amount + ".",
                "Di area " + name + " ada meja tanpa minimum spend, sementara meja yang lain"
                        + " memiliki minimum spend " + amount + ".",
                "Tidak semua meja di area " + name + " punya minimum spend. Yang punya, nilainya " + amount + ".");
        }
        if (area.positiveValuesIdentical()) {
            String amount = formatRupiah(area.minPositiveSpend());
            return List.of(
                "Minimum spend area " + name + " " + amount + ".",
                "Untuk area " + name + ", minimum spend-nya " + amount + ".",
                "Area " + name + " memiliki minimum spend " + amount + ".");
        }
        String range = formatRupiah(area.minPositiveSpend()) + " sampai " + formatRupiah(area.maxPositiveSpend());
        return List.of(
            "Minimum spend area " + name + " berkisar " + range + ".",
            "Untuk area " + name + ", minimum spend berada di rentang " + range + ".",
            "Area " + name + " punya minimum spend yang berbeda-beda, dari " + range + ".");
    }

    private AnswerResult buildMultiAreaResponse(String message, ChatAreaMatcher.Ambiguous ambiguous,
                                                  List<PublicTableInfo> tables) {
        ChatAreaMatcher.MultiAreaAnalysis multi = ChatAreaMatcher.analyzeMultiArea(message, tables);
        if (multi.hasAreaExclusionNegation()) {
            List<String> allowed = ambiguous.displayNames().stream()
                    .filter(name -> multi.excludedDisplayNames().stream().noneMatch(ex -> ex.equalsIgnoreCase(name)))
                    .toList();
            return new AnswerResult(clarification(ambiguous.displayNames()),
                    buildAreaQuickReplies(allowed));
        }
        if (multi.hasAlternativeConnector()) {
            return new AnswerResult(clarification(ambiguous.displayNames()),
                    buildAreaQuickReplies(ambiguous.displayNames()));
        }
        if (!multi.partialDisplayNames().isEmpty()) {
            List<QuickReply> chips = buildCombinedQuickReplies(
                    multi.exactAreas().stream().map(ChatAreaMatcher.AreaFacts::displayName).toList(),
                    multi.partialDisplayNames(), " dan ");
            return new AnswerResult(clarification(ambiguous.displayNames()), chips);
        }
        if (multi.hasConjunctiveConnector() && multi.exactAreas().size() >= 2) {
            return AnswerResult.plain(formatMultiAreaFacts(multi.exactAreas()));
        }
        return new AnswerResult(clarification(ambiguous.displayNames()),
                buildAreaQuickReplies(ambiguous.displayNames()));
    }

    private String formatMultiAreaFacts(List<ChatAreaMatcher.AreaFacts> areas) {
        List<String> parts = new ArrayList<>(areas.size());
        for (ChatAreaMatcher.AreaFacts area : areas) {
            parts.add(area.displayName() + ": " + formatAreaFactValue(area));
        }
        return String.join(". ", parts) + ".";
    }

    private String formatAreaFactValue(ChatAreaMatcher.AreaFacts area) {
        if (area.allValuesZero()) {
            return "tidak ada minimum spend";
        }
        if (area.hasZeroMinimumSpend()) {
            String range = area.positiveValuesIdentical()
                    ? formatRupiah(area.minPositiveSpend())
                    : formatRupiah(area.minPositiveSpend()) + " sampai " + formatRupiah(area.maxPositiveSpend());
            return "sebagian meja tanpa minimum spend, meja lainnya " + range;
        }
        if (area.positiveValuesIdentical()) {
            return formatRupiah(area.minPositiveSpend());
        }
        return formatRupiah(area.minPositiveSpend()) + " sampai " + formatRupiah(area.maxPositiveSpend());
    }

    private AnswerResult unknownAreaWithConfirmed(List<PublicTableInfo> tables,
                                                  List<ChatAreaMatcher.AreaFacts> confirmedAreas,
                                                  String connector) {
        Map<String, String> byNormalizedName = new LinkedHashMap<>();
        for (PublicTableInfo table : tables) {
            if (table.area() != null && !table.area().isBlank()) {
                String displayName = table.area().trim();
                byNormalizedName.putIfAbsent(displayName.toLowerCase(Locale.ROOT), displayName);
            }
        }
        List<String> allAreas = new ArrayList<>(byNormalizedName.values());
        List<String> confirmedNames = confirmedAreas.stream()
                .map(ChatAreaMatcher.AreaFacts::displayName)
                .toList();
        List<String> candidates = allAreas.stream()
                .filter(name -> confirmedNames.stream().noneMatch(c -> c.equalsIgnoreCase(name)))
                .toList();
        String answer = "Area yang Anda maksud belum dapat dipastikan. Area aktif: "
                + String.join(", ", allAreas) + ". Silakan pilih salah satu area tersebut.";
        return new AnswerResult(answer, buildCombinedQuickReplies(confirmedNames, candidates, connector));
    }

    private static List<QuickReply> buildCombinedQuickReplies(List<String> confirmedNames,
                                                              List<String> candidates,
                                                              String connector) {
        if (candidates.isEmpty() || candidates.size() > MAX_QUICK_REPLIES) {
            return List.of();
        }
        List<QuickReply> replies = new ArrayList<>(candidates.size());
        for (String candidate : candidates) {
            if (candidate == null || candidate.isBlank()) {
                continue;
            }
            String label = candidate.strip();
            if (label.codePointCount(0, label.length()) > MAX_QUICK_REPLY_LABEL_CODE_POINTS) {
                continue;
            }
            List<String> combined = new ArrayList<>(confirmedNames);
            combined.add(label);
            String message = "Berapa minimum spend area " + String.join(connector, combined) + "?";
            if (message.codePointCount(0, message.length()) > MAX_QUICK_REPLY_MESSAGE_CODE_POINTS) {
                continue;
            }
            replies.add(new QuickReply(label, message));
        }
        return List.copyOf(replies);
    }

    private AnswerResult exclusionClarification(List<PublicTableInfo> tables, List<String> excludedNames) {
        Map<String, String> byNormalizedName = new LinkedHashMap<>();
        for (PublicTableInfo table : tables) {
            if (table.area() != null && !table.area().isBlank()) {
                String displayName = table.area().trim();
                byNormalizedName.putIfAbsent(displayName.toLowerCase(Locale.ROOT), displayName);
            }
        }
        List<String> allAreas = new ArrayList<>(byNormalizedName.values());
        List<String> allowed = allAreas.stream()
                .filter(name -> excludedNames.stream().noneMatch(ex -> ex.equalsIgnoreCase(name)))
                .toList();
        String answer = "Area yang Anda maksud belum dapat dipastikan. Area aktif: "
                + String.join(", ", allAreas) + ". Silakan pilih salah satu area tersebut.";
        return new AnswerResult(answer, buildAreaQuickReplies(allowed));
    }

    private String clarification(List<String> displayNames) {
        return "Saya menemukan beberapa area yang cocok: " + String.join(", ", displayNames)
                + ". Area mana yang Anda maksud?";
    }

    private AnswerResult unknownArea(List<PublicTableInfo> tables) {
        Map<String, String> byNormalizedName = new LinkedHashMap<>();
        for (PublicTableInfo table : tables) {
            if (table.area() != null && !table.area().isBlank()) {
                String displayName = table.area().trim();
                byNormalizedName.putIfAbsent(displayName.toLowerCase(Locale.ROOT), displayName);
            }
        }
        List<String> areas = new ArrayList<>(byNormalizedName.values());
        String answer = "Area yang Anda maksud belum dapat dipastikan. Area aktif: "
                + String.join(", ", areas) + ". Silakan pilih salah satu area tersebut.";
        return new AnswerResult(answer, buildAreaQuickReplies(areas));
    }

    private static List<QuickReply> buildAreaQuickReplies(List<String> candidateNames) {
        if (candidateNames.isEmpty() || candidateNames.size() > MAX_QUICK_REPLIES) {
            return List.of();
        }
        List<QuickReply> replies = new ArrayList<>(candidateNames.size());
        for (String name : candidateNames) {
            if (name == null || name.isBlank()) {
                continue;
            }
            String label = name.strip();
            String message = "Berapa minimum spend area " + label + "?";
            if (label.codePointCount(0, label.length()) > MAX_QUICK_REPLY_LABEL_CODE_POINTS) {
                continue;
            }
            if (message.codePointCount(0, message.length()) > MAX_QUICK_REPLY_MESSAGE_CODE_POINTS) {
                continue;
            }
            replies.add(new QuickReply(label, message));
        }
        return List.copyOf(replies);
    }

    private String buildMenu(long venueId, PublicVenueProfile venue) {
        List<PublicProductInfo> products = chatRepository.findActiveProductsWithCategory(venueId);
        if (products.isEmpty()) return NO_DATA;

        // group by category, first-seen order
        Map<String, List<PublicProductInfo>> byCat = new LinkedHashMap<>();
        for (PublicProductInfo p : products) {
            String cat = (p.category() == null || p.category().isBlank()) ? "Lainnya" : p.category();
            byCat.computeIfAbsent(cat, k -> new ArrayList<>()).add(p);
        }

        StringBuilder sb = new StringBuilder("Menu di ").append(venueName(venue)).append(": ");
        int totalRendered = 0;
        boolean truncated = false;
        boolean firstCat = true;

        for (Map.Entry<String, List<PublicProductInfo>> e : byCat.entrySet()) {
            if (totalRendered >= MAX_ITEMS_TOTAL) { truncated = true; break; }
            if (!firstCat) sb.append("; ");
            firstCat = false;
            sb.append(e.getKey()).append(": ");
            List<PublicProductInfo> items = e.getValue();
            int limit = Math.min(MAX_ITEMS_PER_CATEGORY, items.size());
            if (limit < items.size()) truncated = true;
            for (int i = 0; i < limit; i++) {
                if (totalRendered >= MAX_ITEMS_TOTAL) { truncated = true; break; }
                if (i > 0) sb.append(", ");
                PublicProductInfo p = items.get(i);
                sb.append(p.name()).append(" (").append(formatRupiah(p.price())).append(")");
                totalRendered++;
            }
        }
        if (truncated) sb.append(", dan menu lainnya.");
        else sb.append(".");
        return sb.toString();
    }

    private String buildPromotion(long venueId, PublicVenueProfile venue) {
        Optional<VenueTimeContext> ctxOpt = venueTimeRepository.findActiveVenueTime(venueId);
        if (ctxOpt.isEmpty()) {
            return "Informasi promo belum tersedia untuk venue ini saat ini.";
        }
        VenueTimeContext ctx = ctxOpt.get();
        LocalDate businessDate = businessDateService.currentBusinessDate(ctx.zone(), ctx.cutoffHour());
        List<PromotionWindow> promos = chatRepository.findActivePromotions(venueId, businessDate);
        if (promos.isEmpty()) {
            return "Tidak ada promo yang sedang berlaku di " + venueName(venue) +
                   " pada " + businessDate + ".";
        }
        StringBuilder sb = new StringBuilder("Promo yang sedang berlaku di ")
            .append(venueName(venue)).append(": ");
        for (int i = 0; i < promos.size(); i++) {
            if (i > 0) sb.append("; ");
            PromotionWindow p = promos.get(i);
            sb.append(p.title());
            if (p.endsOn() != null) {
                sb.append(" (hingga ").append(p.endsOn()).append(")");
            }
        }
        sb.append(".");
        return sb.toString();
    }

    private String buildTableAvailability(long venueId, PublicVenueProfile venue) {
        List<PublicTableInfo> tables = chatRepository.findActivePublicTables(venueId);
        if (tables.isEmpty()) return NO_DATA;

        // group by area, then count by status, first-seen order
        Map<String, Map<String, Integer>> areaStatusCount = new LinkedHashMap<>();
        for (PublicTableInfo t : tables) {
            String area = (t.area() == null || t.area().isBlank()) ? "Umum" : t.area();
            String status = (t.status() == null || t.status().isBlank())
                ? "tidak diketahui"
                : t.status().toLowerCase(Locale.ROOT);
            areaStatusCount.computeIfAbsent(area, k -> new LinkedHashMap<>())
                .merge(status, 1, Integer::sum);
        }

        StringBuilder sb = new StringBuilder("Status meja saat ini di ").append(venueName(venue)).append(": ");
        boolean firstArea = true;
        for (Map.Entry<String, Map<String, Integer>> aEntry : areaStatusCount.entrySet()) {
            if (!firstArea) sb.append(". ");
            firstArea = false;
            sb.append(aEntry.getKey()).append(": ");
            boolean firstStatus = true;
            for (Map.Entry<String, Integer> sEntry : aEntry.getValue().entrySet()) {
                if (!firstStatus) sb.append(", ");
                firstStatus = false;
                sb.append(sEntry.getValue()).append(" ").append(sEntry.getKey());
            }
        }
        sb.append(". Ini status saat ini dan bukan jaminan ketersediaan pada waktu lain.");
        return sb.toString();
    }

    private String buildFaq(long venueId, PublicVenueProfile venue, ChatIntent intent) {
        Optional<String> template = chatRepository.findActiveAnswerTemplate(venueId, intent.name());
        if (template.isEmpty() || template.get().isBlank()) return NO_DATA;
        return template.get();
    }

    private String buildGeneralVenueInfo(long venueId, PublicVenueProfile venue, ChatIntent intent) {
        Optional<String> template = chatRepository.findActiveAnswerTemplate(venueId, intent.name());
        if (template.isPresent() && !template.get().isBlank()) return template.get();
        String address = venue.address();
        if (address != null && !address.isBlank()) {
            return venueName(venue) + " berlokasi di " + address + ".";
        }
        return NO_DATA;
    }

    // -------------------------------------------------------------------------
    // Utilities
    // -------------------------------------------------------------------------

    private String venueName(PublicVenueProfile venue) {
        String name = venue.name();
        return (name == null || name.isBlank()) ? "venue ini" : name;
    }

    static String formatRupiah(long amount) {
        // locale-independent manual grouping with '.'
        String digits = Long.toString(amount);
        StringBuilder sb = new StringBuilder();
        int len = digits.length();
        for (int i = 0; i < len; i++) {
            if (i > 0 && (len - i) % 3 == 0) sb.append('.');
            sb.append(digits.charAt(i));
        }
        return "Rp " + sb;
    }
}
