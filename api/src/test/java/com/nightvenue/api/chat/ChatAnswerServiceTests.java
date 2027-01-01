package com.nightvenue.api.chat;

import com.nightvenue.api.businessday.BusinessDateService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ChatAnswerServiceTests {

    // Fixed clock: 2026-06-01T20:00:00Z
    // Asia/Jakarta = UTC+7, so local time = 2026-06-02T03:00:00+07
    // cutoffHour=6: businessDate = 03:00 - 6h = previous day = 2026-06-01
    private static final Clock FIXED_CLOCK =
        Clock.fixed(Instant.parse("2026-06-01T20:00:00Z"), ZoneOffset.UTC);

    private ChatRepository chatRepo;
    private ChatVenueTimeRepository timeRepo;
    private ChatAnswerService service;

    private static final long VENUE_ID = 1L;
    private static final PublicVenueProfile VENUE =
        new PublicVenueProfile("Moon Harbor", "North District, Jakarta",
            "{\"mon\":[\"18:00\",\"02:00\"],\"tue\":[\"18:00\",\"02:00\"]," +
            "\"wed\":[\"18:00\",\"02:00\"],\"thu\":[\"18:00\",\"02:00\"]," +
            "\"fri\":[\"18:00\",\"03:00\"],\"sat\":[\"18:00\",\"03:00\"]," +
            "\"sun\":[\"18:00\",\"02:00\"]}");
    private static final String UNKNOWN_AREA_RESPONSE = "Area yang Anda maksud belum dapat dipastikan. "
            + "Area aktif: VIP, VIP Lounge, Main Floor, Bar Side. Silakan pilih salah satu area tersebut.";
    private static final String VIP_MINIMUM_SPEND_RESPONSE = "Sebagian meja di area VIP tidak memiliki minimum spend. "
            + "Untuk meja yang menerapkan minimum spend, nilainya berkisar Rp 1.000.000 sampai Rp 3.000.000.";
    private static final String VENUE_WIDE_MINIMUM_SPEND_RESPONSE = "Minimum spend di Moon Harbor: "
            + "VIP Rp 0 - Rp 3.000.000; VIP Lounge Rp 7.000.000; Main Floor Rp 0; Bar Side Rp 0.";
    private static final String UNKNOWN_AREA_DISCLAIMER =
            "Jika area yang Anda maksud tidak ada di daftar berikut, area tersebut belum tersedia. ";

    @BeforeEach
    void setUp() {
        chatRepo = mock(ChatRepository.class);
        timeRepo = mock(ChatVenueTimeRepository.class);
        BusinessDateService bds = new BusinessDateService(FIXED_CLOCK);
        service = new ChatAnswerService(chatRepo, timeRepo, bds);
    }

    // -------------------------------------------------------------------------
    // OPENING_HOURS
    // -------------------------------------------------------------------------

    @Test
    void openingHoursWithData() {
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.OPENING_HOURS);
        assertNotBlank(result);
        assertTrue(result.contains("Senin"), "Must contain Senin");
        assertTrue(result.contains("hingga keesokan harinya"), "Must mention next day");
        verify(chatRepo, never()).findActiveAnswerTemplate(anyLong(), anyString());
    }

    @Test
    void openingHoursNoData() {
        PublicVenueProfile v = new PublicVenueProfile("V", "A", null);
        String result = service.answerLocal(VENUE_ID, v, ChatIntent.OPENING_HOURS);
        assertNotBlank(result);
        assertNoNullLiteral(result);
    }

    // -------------------------------------------------------------------------
    // VENUE_AREA
    // -------------------------------------------------------------------------

    @Test
    void venueAreaWithData() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("Main Floor", 0, "AVAILABLE"),
            new PublicTableInfo("VIP", 5_000_000, "AVAILABLE"),
            new PublicTableInfo("Main Floor", 0, "OCCUPIED")
        ));
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.VENUE_AREA);
        assertNotBlank(result);
        assertTrue(result.contains("Main Floor"));
        assertTrue(result.contains("VIP"));
        verify(chatRepo, never()).findActiveAnswerTemplate(anyLong(), anyString());
    }

    @Test
    void venueAreaNoData() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(Collections.emptyList());
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.VENUE_AREA);
        assertNotBlank(result);
        assertNoNullLiteral(result);
    }

    @Test
    void d8_27VenueAreaQuestionListsActiveAreasWithoutReturningMinimumSpend() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("VIP", 5_000_000, "AVAILABLE"),
            new PublicTableInfo("Main Floor", 0, "AVAILABLE"),
            new PublicTableInfo("VIP Lounge", 7_000_000, "AVAILABLE")
        ));
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.VENUE_AREA,
                "Apakah VIP Lounge termasuk area aktif?");
        assertTrue(result.contains("VIP") && result.contains("Main Floor") && result.contains("VIP Lounge"));
        assertFalse(result.contains("Rp "));
    }

    // -------------------------------------------------------------------------
    // MINIMUM_SPEND
    // -------------------------------------------------------------------------

    @Test
    void minimumSpendSingleValue() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("VIP", 1_500_000, "AVAILABLE"),
            new PublicTableInfo("VIP", 1_500_000, "OCCUPIED")
        ));
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND);
        assertNotBlank(result);
        assertTrue(result.contains("Rp 1.500.000"), "Must render Rp 1.500.000");
    }

    @Test
    void minimumSpendRange() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("VIP", 1_000_000, "AVAILABLE"),
            new PublicTableInfo("VIP", 2_000_000, "AVAILABLE")
        ));
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND);
        assertNotBlank(result);
        assertTrue(result.contains("Rp 1.000.000"), "Must contain lower bound");
        assertTrue(result.contains("Rp 2.000.000"), "Must contain upper bound");
    }

    @Test
    void minimumSpendNoData() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(Collections.emptyList());
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND);
        assertNotBlank(result);
        assertNoNullLiteral(result);
    }

    // -------------------------------------------------------------------------
    // MENU_INFORMATION
    // -------------------------------------------------------------------------

    @Test
    void menuWithData() {
        when(chatRepo.findActiveProductsWithCategory(VENUE_ID)).thenReturn(List.of(
            new PublicProductInfo("Citrus Highball", "Cocktails", 95_000),
            new PublicProductInfo("Garden Mule", "Cocktails", 105_000)
        ));
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.MENU_INFORMATION);
        assertNotBlank(result);
        assertTrue(result.contains("Cocktails"));
        assertTrue(result.contains("Citrus Highball"));
        assertTrue(result.contains("Rp 95.000"));
        verify(chatRepo, never()).findActiveAnswerTemplate(anyLong(), anyString());
    }

    @Test
    void menuNoData() {
        when(chatRepo.findActiveProductsWithCategory(VENUE_ID)).thenReturn(Collections.emptyList());
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.MENU_INFORMATION);
        assertNotBlank(result);
        assertNoNullLiteral(result);
    }

    @Test
    void menuTruncatesAtFivePerCategory() {
        List<PublicProductInfo> items = List.of(
            new PublicProductInfo("P1", "Cat", 100_000),
            new PublicProductInfo("P2", "Cat", 100_000),
            new PublicProductInfo("P3", "Cat", 100_000),
            new PublicProductInfo("P4", "Cat", 100_000),
            new PublicProductInfo("P5", "Cat", 100_000),
            new PublicProductInfo("P6", "Cat", 100_000)  // should be cut
        );
        when(chatRepo.findActiveProductsWithCategory(VENUE_ID)).thenReturn(items);
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.MENU_INFORMATION);
        assertTrue(result.contains("dan menu lainnya."), "Must append truncation notice");
        assertFalse(result.contains("P6"), "P6 must be omitted");
    }

    @Test
    void menuTruncatesAt30Total() {
        // 4 categories × 8 items = 32 items → truncation at 30
        List<PublicProductInfo> items = new java.util.ArrayList<>();
        for (int cat = 1; cat <= 4; cat++) {
            for (int i = 1; i <= 8; i++) {
                items.add(new PublicProductInfo("P" + cat + "_" + i, "Cat" + cat, 50_000));
            }
        }
        when(chatRepo.findActiveProductsWithCategory(VENUE_ID)).thenReturn(items);
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.MENU_INFORMATION);
        assertTrue(result.contains("dan menu lainnya."), "Must append truncation notice");
    }

    // -------------------------------------------------------------------------
    // PROMOTION
    // -------------------------------------------------------------------------

    @Test
    void promotionWithData() {
        VenueTimeContext ctx = new VenueTimeContext(ZoneId.of("Asia/Jakarta"), 6);
        when(timeRepo.findActiveVenueTime(VENUE_ID)).thenReturn(Optional.of(ctx));
        when(chatRepo.findActivePromotions(eq(VENUE_ID), eq(LocalDate.of(2026, 6, 1))))
            .thenReturn(List.of(
                new PromotionWindow(1L, "Welcome Visit Offer", LocalDate.of(2026, 6, 1), LocalDate.of(2026, 12, 31))
            ));
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.PROMOTION);
        assertNotBlank(result);
        assertTrue(result.contains("Welcome Visit Offer"));
        assertTrue(result.contains("2026-12-31"));
        verify(chatRepo, never()).findActiveAnswerTemplate(anyLong(), anyString());
    }

    @Test
    void promotionBusinessDateIsJune1NotJune2() {
        // At 2026-06-01T20:00Z → Asia/Jakarta 2026-06-02T03:00 → minus 6h = 2026-06-01
        VenueTimeContext ctx = new VenueTimeContext(ZoneId.of("Asia/Jakarta"), 6);
        when(timeRepo.findActiveVenueTime(VENUE_ID)).thenReturn(Optional.of(ctx));
        when(chatRepo.findActivePromotions(anyLong(), any())).thenReturn(Collections.emptyList());
        service.answerLocal(VENUE_ID, VENUE, ChatIntent.PROMOTION);
        verify(chatRepo).findActivePromotions(VENUE_ID, LocalDate.of(2026, 6, 1));
    }

    @Test
    void promotionEmptyTimeContextReturnsNoDataWithoutCallingRepo() {
        when(timeRepo.findActiveVenueTime(VENUE_ID)).thenReturn(Optional.empty());
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.PROMOTION);
        assertNotBlank(result);
        assertNoNullLiteral(result);
        verify(chatRepo, never()).findActivePromotions(anyLong(), any());
    }

    @Test
    void promotionNoActivePromotions() {
        VenueTimeContext ctx = new VenueTimeContext(ZoneId.of("Asia/Jakarta"), 6);
        when(timeRepo.findActiveVenueTime(VENUE_ID)).thenReturn(Optional.of(ctx));
        when(chatRepo.findActivePromotions(anyLong(), any())).thenReturn(Collections.emptyList());
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.PROMOTION);
        assertNotBlank(result);
        assertNoNullLiteral(result);
    }

    // -------------------------------------------------------------------------
    // TABLE_AVAILABILITY
    // -------------------------------------------------------------------------

    @Test
    void tableAvailabilityWithData() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("Main Floor", 0, "AVAILABLE"),
            new PublicTableInfo("Main Floor", 0, "AVAILABLE"),
            new PublicTableInfo("Main Floor", 0, "OCCUPIED")
        ));
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.TABLE_AVAILABILITY);
        assertNotBlank(result);
        assertTrue(result.contains("2 available"), "Must count AVAILABLE lowercased");
        assertTrue(result.contains("1 occupied"), "Must count OCCUPIED lowercased");
        verify(chatRepo, never()).findActiveAnswerTemplate(anyLong(), anyString());
    }

    @Test
    void tableAvailabilityStatusLowercased() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("Bar", 0, "RESERVED")
        ));
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.TABLE_AVAILABILITY);
        assertTrue(result.contains("reserved"), "Status must be lowercased");
        assertFalse(result.contains("RESERVED"), "Status must not be uppercase");
    }

    @Test
    void tableAvailabilityNullStatusBecomesUnknown() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("Bar", 0, null)
        ));
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.TABLE_AVAILABILITY);
        assertNotBlank(result);
        assertFalse(result.contains("null"), "Null status must not appear as 'null'");
        assertTrue(result.contains("tidak diketahui"), "Null status must become 'tidak diketahui'");
    }

    @Test
    void tableAvailabilityNoData() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(Collections.emptyList());
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.TABLE_AVAILABILITY);
        assertNotBlank(result);
        assertNoNullLiteral(result);
    }

    // -------------------------------------------------------------------------
    // RESERVATION
    // -------------------------------------------------------------------------

    @Test
    void reservationWithFaq() {
        when(chatRepo.findActiveAnswerTemplate(VENUE_ID, "RESERVATION"))
            .thenReturn(Optional.of("Reservasi tidak tersedia melalui sistem ini."));
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.RESERVATION);
        assertNotBlank(result);
        assertTrue(result.contains("Reservasi tidak tersedia"));
        verify(chatRepo).findActiveAnswerTemplate(VENUE_ID, "RESERVATION");
    }

    @Test
    void reservationNoFaq() {
        when(chatRepo.findActiveAnswerTemplate(VENUE_ID, "RESERVATION")).thenReturn(Optional.empty());
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.RESERVATION);
        assertNotBlank(result);
        assertNoNullLiteral(result);
    }

    // -------------------------------------------------------------------------
    // BOTTLE_KEEPING
    // -------------------------------------------------------------------------

    @Test
    void bottleKeepingWithFaq() {
        when(chatRepo.findActiveAnswerTemplate(VENUE_ID, "BOTTLE_KEEPING"))
            .thenReturn(Optional.of("Bottle keeping tersedia untuk produk tertentu."));
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.BOTTLE_KEEPING);
        assertNotBlank(result);
        assertTrue(result.contains("Bottle keeping"));
        verify(chatRepo).findActiveAnswerTemplate(VENUE_ID, "BOTTLE_KEEPING");
    }

    @Test
    void bottleKeepingNoFaq() {
        when(chatRepo.findActiveAnswerTemplate(VENUE_ID, "BOTTLE_KEEPING")).thenReturn(Optional.empty());
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.BOTTLE_KEEPING);
        assertNotBlank(result);
        assertNoNullLiteral(result);
    }

    // -------------------------------------------------------------------------
    // GENERAL_VENUE_INFORMATION
    // -------------------------------------------------------------------------

    @Test
    void generalVenueInfoWithFaq() {
        when(chatRepo.findActiveAnswerTemplate(VENUE_ID, "GENERAL_VENUE_INFORMATION"))
            .thenReturn(Optional.of("Moon Harbor di North District."));
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.GENERAL_VENUE_INFORMATION);
        assertNotBlank(result);
        assertTrue(result.contains("Moon Harbor"));
        verify(chatRepo).findActiveAnswerTemplate(VENUE_ID, "GENERAL_VENUE_INFORMATION");
    }

    @Test
    void generalVenueInfoFallsBackToAddress() {
        when(chatRepo.findActiveAnswerTemplate(VENUE_ID, "GENERAL_VENUE_INFORMATION"))
            .thenReturn(Optional.empty());
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.GENERAL_VENUE_INFORMATION);
        assertNotBlank(result);
        assertTrue(result.contains("North District, Jakarta"));
    }

    @Test
    void generalVenueInfoNoData() {
        PublicVenueProfile v = new PublicVenueProfile("V", "", null);
        when(chatRepo.findActiveAnswerTemplate(VENUE_ID, "GENERAL_VENUE_INFORMATION"))
            .thenReturn(Optional.empty());
        String result = service.answerLocal(VENUE_ID, v, ChatIntent.GENERAL_VENUE_INFORMATION);
        assertNotBlank(result);
        assertNoNullLiteral(result);
    }

    // -------------------------------------------------------------------------
    // FAQ guard: non-FAQ intents must NOT call findActiveAnswerTemplate
    // -------------------------------------------------------------------------

    @Test
    void nonFaqIntentsNeverCallAnswerTemplate() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(Collections.emptyList());
        when(chatRepo.findActiveProductsWithCategory(VENUE_ID)).thenReturn(Collections.emptyList());
        when(timeRepo.findActiveVenueTime(VENUE_ID)).thenReturn(Optional.empty());

        for (ChatIntent intent : List.of(
            ChatIntent.OPENING_HOURS,
            ChatIntent.VENUE_AREA,
            ChatIntent.MINIMUM_SPEND,
            ChatIntent.MENU_INFORMATION,
            ChatIntent.PROMOTION,
            ChatIntent.TABLE_AVAILABILITY
        )) {
            service.answerLocal(VENUE_ID, VENUE, intent);
        }
        verify(chatRepo, never()).findActiveAnswerTemplate(anyLong(), anyString());
    }

    @Test
    void faqIntentsCallAnswerTemplateWithIntentName() {
        when(chatRepo.findActiveAnswerTemplate(anyLong(), anyString())).thenReturn(Optional.empty());
        service.answerLocal(VENUE_ID, VENUE, ChatIntent.RESERVATION);
        service.answerLocal(VENUE_ID, VENUE, ChatIntent.BOTTLE_KEEPING);
        service.answerLocal(VENUE_ID, VENUE, ChatIntent.GENERAL_VENUE_INFORMATION);
        verify(chatRepo).findActiveAnswerTemplate(VENUE_ID, "RESERVATION");
        verify(chatRepo).findActiveAnswerTemplate(VENUE_ID, "BOTTLE_KEEPING");
        verify(chatRepo).findActiveAnswerTemplate(VENUE_ID, "GENERAL_VENUE_INFORMATION");
    }

    @Test
    void blankTemplateCountsAsMissing() {
        when(chatRepo.findActiveAnswerTemplate(VENUE_ID, "RESERVATION"))
            .thenReturn(Optional.of("   "));
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.RESERVATION);
        assertNotBlank(result);
        assertFalse(result.isBlank());
    }

    // -------------------------------------------------------------------------
    // Non-local intents throw IllegalArgumentException
    // -------------------------------------------------------------------------

    @Test
    void advancedConversationThrows() {
        assertThrows(IllegalArgumentException.class,
            () -> service.answerLocal(VENUE_ID, VENUE, ChatIntent.ADVANCED_CONVERSATION));
    }

    @Test
    void outOfScopeThrows() {
        assertThrows(IllegalArgumentException.class,
            () -> service.answerLocal(VENUE_ID, VENUE, ChatIntent.OUT_OF_SCOPE));
    }

    // -------------------------------------------------------------------------
    // answerFallback covers all five categories
    // -------------------------------------------------------------------------

    @Test
    void fallbackOpeningHours() {
        String result = service.answerFallback(VENUE_ID, VENUE, ChatFallbackCategory.OPENING_HOURS);
        assertNotBlank(result);
        assertTrue(result.contains("Senin"));
    }

    @Test
    void fallbackVenueAddress() {
        String result = service.answerFallback(VENUE_ID, VENUE, ChatFallbackCategory.VENUE_ADDRESS);
        assertNotBlank(result);
        assertTrue(result.contains("North District, Jakarta"));
    }

    @Test
    void fallbackVenueAddressBlankReturnsNoData() {
        PublicVenueProfile v = new PublicVenueProfile("V", "", null);
        String result = service.answerFallback(VENUE_ID, v, ChatFallbackCategory.VENUE_ADDRESS);
        assertNotBlank(result);
        assertNoNullLiteral(result);
    }

    @Test
    void fallbackMinimumSpend() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("Bar Side", 0, "AVAILABLE")
        ));
        String result = service.answerFallback(VENUE_ID, VENUE, ChatFallbackCategory.MINIMUM_SPEND);
        assertNotBlank(result);
    }

    @Test
    void fallbackVenueArea() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("Bar Side", 0, "AVAILABLE")
        ));
        String result = service.answerFallback(VENUE_ID, VENUE, ChatFallbackCategory.VENUE_AREA);
        assertNotBlank(result);
        assertTrue(result.contains("Bar Side"));
    }

    @Test
    void fallbackBottleKeepingPolicy() {
        when(chatRepo.findActiveAnswerTemplate(VENUE_ID, "BOTTLE_KEEPING"))
            .thenReturn(Optional.of("Bottle keeping policy info."));
        String result = service.answerFallback(VENUE_ID, VENUE, ChatFallbackCategory.BOTTLE_KEEPING_POLICY);
        assertNotBlank(result);
        assertTrue(result.contains("Bottle keeping policy info."));
    }

    // -------------------------------------------------------------------------
    // Fixed response methods
    // -------------------------------------------------------------------------

    @Test
    void refusalAnswerIsNonBlankAndDoesNotContainAiAkan() {
        String result = service.refusalAnswer();
        assertNotBlank(result);
        assertFalse(result.contains("AI akan"), "Must not promise AI later");
    }

    @Test
    void advancedAiRequiredAnswerIsNonBlankAndDoesNotContainAiAkan() {
        String result = service.advancedAiRequiredAnswer();
        assertNotBlank(result);
        assertFalse(result.contains("AI akan"), "Must not promise AI later");
    }

    // MINIMUM_SPEND — area-specific slice (Phase 12 PR1)
    // -------------------------------------------------------------------------

    private ChatAnswerService serviceWithVariant(int variantIndex) {
        BusinessDateService bds = new BusinessDateService(FIXED_CLOCK);
        return new ChatAnswerService(chatRepo, timeRepo, bds, (seed, variants) -> variantIndex);
    }

    private void stubCompleteMinimumSpendAreas() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("VIP", 0, "AVAILABLE"),
            new PublicTableInfo("VIP", 1_000_000, "AVAILABLE"),
            new PublicTableInfo("VIP", 3_000_000, "AVAILABLE"),
            new PublicTableInfo("VIP Lounge", 7_000_000, "AVAILABLE"),
            new PublicTableInfo("Main Floor", 0, "AVAILABLE"),
            new PublicTableInfo("Bar Side", 0, "AVAILABLE")
        ));
    }

    @Test
    void minimumSpendAreaMatchReturnsOnlyThatArea() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("VIP", 5_000_000, "AVAILABLE"),
            new PublicTableInfo("Main Floor", 0, "AVAILABLE")
        ));
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "Minimum spend VIP berapa?");

        assertTrue(result.contains("VIP"), "Must name the matched area");
        assertTrue(result.contains("Rp 5.000.000"), "Must render the matched area amount");
        assertFalse(result.contains("Main Floor"), "Must not mention unmatched areas");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "VIP", "Berapa minimum spend VIP?", "VIP-nya", "VIPnya", "VIPnya,", "VIPlah", "VIP's",
            "VIP-nya ada meja tanpa minimum, atau semua kena?",
            "For VIP's tables, is the spend minimum fixed or does it vary?",
            "Kalau pesan VIPnya, which minimum-spend values can apply?",
            "VIPlah pilihanku; are any tables there exempt from minimum spend?"
    })
    void minimumSpendSuffixQueriesResolveToExactVipFacts(String query) {
        stubCompleteMinimumSpendAreas();

        assertEquals(VIP_MINIMUM_SPEND_RESPONSE, serviceWithVariant(0).answerLocal(
                VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, query));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "What's the minimum spend for VIP?",
            "Minimum spend di VIP berapa?",
            "minimum spend VIP ya?",
            "Berapa minimum spend VIP untuk 4 orang?",
            "Tolong info minimum spend VIP dong",
            "minimum spend VIP nya berapa?",
            "Berapakah minimum spend VIP?",
            "Do you have a minimum spend for VIP? I'm curious",
            "VIP, apa saja syaratnya?",
            "Berapa minimum spend VIP, dan apakah ada promo?",
            "VIP and what time do you open?",
            "Is VIP, and the bar, open late?",
            "minimum spend VIP atau tidak ada?",
            "minimum spend VIP dengan Skybox berapa?"
    })
    void ordinaryResidualTokensDoNotInvalidateExactVipMatch(String query) {
        stubCompleteMinimumSpendAreas();

        assertEquals(VIP_MINIMUM_SPEND_RESPONSE, serviceWithVariant(0).answerLocal(
                VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, query));
    }

    @ParameterizedTest
    @ValueSource(strings = {"VIP/Skybox", "VIP / Skybox"})
    void slashSeparatedVipAndUnknownNameKeepsExistingVipOnlyBehavior(String query) {
        stubCompleteMinimumSpendAreas();

        assertEquals(VIP_MINIMUM_SPEND_RESPONSE, serviceWithVariant(0).answerLocal(
                VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, query));
    }

    @Test
    void genericPriceMinimumSpendQuestionKeepsVenueWideSummary() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("VIP", 5_000_000, "AVAILABLE"),
            new PublicTableInfo("Main Floor", 0, "AVAILABLE")
        ));
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "harga minimum spend dong");
        assertEquals("Minimum spend di Moon Harbor: VIP Rp 5.000.000; Main Floor Rp 0.", result);
    }

    @Test
    void unknownAreaSuggestionTrimsAndDeduplicatesCaseInsensitiveNames() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("  vip ", 1_000_000, "AVAILABLE"),
            new PublicTableInfo("VIP", 3_000_000, "AVAILABLE"),
            new PublicTableInfo("vip", 5_000_000, "AVAILABLE"),
            new PublicTableInfo(" VIP Lounge ", 7_000_000, "AVAILABLE")
        ));
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND,
                "minimum spend Skybox berapa?");
        assertEquals(1, result.split("vip,", -1).length - 1);
        assertTrue(result.contains("Area aktif: vip, VIP Lounge."), result);
        assertFalse(result.contains("Rp "));
    }

    @Test
    void d8_02VipLoungeReturnsItsOwnMinimumSpendOnly() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("VIP", 1_000_000, "AVAILABLE"),
            new PublicTableInfo("VIP Lounge", 7_000_000, "AVAILABLE")
        ));
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND,
                "Could you give me the spend minimum for VIP Lounge?");
        assertTrue(result.contains("VIP Lounge") && result.contains("Rp 7.000.000"));
        assertFalse(result.contains("Rp 1.000.000"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "VIP, Skybox", "VIP & Skybox", "VIP vs Skybox", "Skybox dan VIP", "Skybox atau VIP",
            "VIP and the Skybox", "VIP dan area Skybox", "VIP dan juga Skybox", "VIP serta Skybox",
            "minimum spend VVIP berapa?", "minimum spend VIPS berapa?", "minimum spend Skybox berapa?",
            "VIP and Skybox", "VIP dan Skybox", "VIP atau Skybox"
    })
    void unresolvedAreasReturnOnlyTheUnknownAreaResponse(String query) {
        stubCompleteMinimumSpendAreas();

        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, query);

        assertEquals(UNKNOWN_AREA_RESPONSE, result);
        assertFalse(result.contains("Rp "));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "minimum spend area Skybox berapa?",
            "minimum spend zona Skybox berapa?",
            "minimum spend zone Skybox Ghost"
    })
    void explicitAreaMarkerMakesUnknownAreaRequestUnambiguous(String query) {
        stubCompleteMinimumSpendAreas();

        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, query);

        assertEquals(UNKNOWN_AREA_RESPONSE, result);
        assertFalse(result.contains("Rp "));
    }

    @ParameterizedTest
    @CsvSource({
            "'Bar', 'Bar Side'",
            "'What minimum spend applies at Bar?', 'Bar Side'",
            "'minimum spend Bar berapa?', 'Bar Side'",
            "'floor', 'Main Floor'",
            "'Is a minimum spend attached to the floor?', 'Main Floor'",
            "'minimum spend floor berapa?', 'Main Floor'"
    })
    void uniquePartialAreaCandidateRequiresConfirmation(String query, String candidate) {
        stubCompleteMinimumSpendAreas();

        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, query);

        assertEquals("Apakah yang Anda maksud area " + candidate + "?", result);
        assertFalse(result.contains("Rp "));
    }

    @Test
    void multipleExactAreasConnectedByDanReturnAllFactsInMentionOrderWithoutQuickReplies() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("VIP", 5_000_000, "AVAILABLE"),
            new PublicTableInfo("Bar Side", 0, "AVAILABLE"),
            new PublicTableInfo("Main Floor", 1_500_000, "AVAILABLE")
        ));

        ChatAnswerService.AnswerResult two = service.answerLocalResult(
                VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "Minimum spend Bar Side dan VIP berapa?");
        assertEquals("Bar Side: tidak ada minimum spend. VIP: Rp 5.000.000.", two.answer());
        assertFalse(two.answer().contains("Rp 0"));
        assertTrue(two.quickReplies().isEmpty());

        ChatAnswerService.AnswerResult three = service.answerLocalResult(
                VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "VIP dan Main Floor dan Bar Side?");
        assertEquals("VIP: Rp 5.000.000. Main Floor: Rp 1.500.000. Bar Side: tidak ada minimum spend.", three.answer());
        assertTrue(three.quickReplies().isEmpty());

        ChatAnswerService.AnswerResult predicateNegation = service.answerLocalResult(
                VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "VIP dan Bar Side tidak ada minimum spend kan?");
        assertEquals("VIP: Rp 5.000.000. Bar Side: tidak ada minimum spend.", predicateNegation.answer());
        assertTrue(predicateNegation.quickReplies().isEmpty());
    }

    @Test
    void alternativeConnectorAtauBetweenAreasReturnsClarificationWithoutPrices() {
        stubCompleteMinimumSpendAreas();

        ChatAnswerService.AnswerResult result = service.answerLocalResult(
                VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "Bandingkan minimum spend VIP atau Main Floor?");
        assertEquals("Saya menemukan beberapa area yang cocok: Main Floor, VIP. Area mana yang Anda maksud?",
                result.answer());
        assertFalse(result.answer().contains("Rp "));
        assertEquals(2, result.quickReplies().size());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "VIP with Skybox",
            "VIP Skybox",
            "minimum spend VIP with Skybox berapa?",
            "minimum spend VIP Skybox berapa?",
            "VIP dan Skybox",
            "VIP dan Bar"
    })
    void unresolvedSecondAreaReturnsNoPartialPricing(String query) {
        stubCompleteMinimumSpendAreas();

        ChatAnswerService.AnswerResult result = service.answerLocalResult(
                VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, query);
        assertFalse(result.answer().contains("Rp "), "Must not return partial price for: " + query);
        assertFalse(result.quickReplies().isEmpty(), "Must offer clarification choices for: " + query);
        assertTrue(result.quickReplies().stream().allMatch(reply -> reply.message().contains("VIP")),
                "Clarification must preserve the confirmed VIP area for: " + query);
    }

    @ParameterizedTest
    @ValueSource(strings = {"VIP with Skybox", "VIP Skybox"})
    void adjacentUnknownAreaQuickRepliesPreserveConfirmedArea(String query) {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("VIP", 5_000_000, "AVAILABLE"),
            new PublicTableInfo("Bar Side", 0, "AVAILABLE"),
            new PublicTableInfo("Main Floor", 0, "AVAILABLE")
        ));

        ChatAnswerService.AnswerResult result = service.answerLocalResult(
                VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, query);

        assertFalse(result.answer().contains("Rp "));
        assertEquals(List.of(
                new QuickReply("Bar Side", "Berapa minimum spend area VIP dan Bar Side?"),
                new QuickReply("Main Floor", "Berapa minimum spend area VIP dan Main Floor?")),
                result.quickReplies());
    }

    @Test
    void singleAreaExclusionNegationReturnsNoPriceAndExcludesAreaFromQuickReplies() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("VIP", 5_000_000, "AVAILABLE"),
            new PublicTableInfo("Bar Side", 0, "AVAILABLE"),
            new PublicTableInfo("Main Floor", 0, "AVAILABLE")
        ));

        ChatAnswerService.AnswerResult result = service.answerLocalResult(
                VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "Bukan VIP");
        assertFalse(result.answer().contains("Rp "));
        assertTrue(result.quickReplies().stream().noneMatch(q -> q.label().equalsIgnoreCase("VIP")));
        assertEquals(List.of("Bar Side", "Main Floor"),
                result.quickReplies().stream().map(QuickReply::label).toList());
    }

    @Test
    void unknownAlternativePreservesAlternativeSemanticsWithoutConjunctiveQuickReply() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("VIP", 5_000_000, "AVAILABLE"),
            new PublicTableInfo("Bar Side", 0, "AVAILABLE"),
            new PublicTableInfo("Main Floor", 0, "AVAILABLE")
        ));

        ChatAnswerService.AnswerResult result = service.answerLocalResult(
                VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "VIP atau Skybox");
        assertFalse(result.answer().contains("Rp "));
        assertTrue(result.quickReplies().stream().noneMatch(q -> q.message().contains(" dan ")));
    }

    @Test
    void combinedQuickRepliesReturnEmptyWhenMoreThanThreeCandidates() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("VIP", 5_000_000, "AVAILABLE"),
            new PublicTableInfo("Bar Side", 0, "AVAILABLE"),
            new PublicTableInfo("Main Floor", 0, "AVAILABLE"),
            new PublicTableInfo("Rooftop", 2_000_000, "AVAILABLE"),
            new PublicTableInfo("Garden", 1_000_000, "AVAILABLE")
        ));

        ChatAnswerService.AnswerResult result = service.answerLocalResult(
                VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "VIP dan Skybox");
        assertFalse(result.answer().contains("Rp "));
        assertTrue(result.quickReplies().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Bukan VIP, Bar Side.", "VIP, bukan Bar Side."})
    void areaExclusionNegationReturnsClarificationWithoutPrices(String query) {
        stubCompleteMinimumSpendAreas();

        ChatAnswerService.AnswerResult result = service.answerLocalResult(
                VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, query);
        assertFalse(result.answer().contains("Rp "));
        assertTrue(result.answer().contains("Area mana yang Anda maksud?"));
    }

    @Test
    void partialMultiAreaReturnsNoPricesAndCompleteCombinedQuickReplyMessage() {
        stubCompleteMinimumSpendAreas();

        ChatAnswerService.AnswerResult result = service.answerLocalResult(
                VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend VIP and Bar berapa?");

        assertEquals("Saya menemukan beberapa area yang cocok: Bar Side, VIP. Area mana yang Anda maksud?",
                result.answer());
        assertFalse(result.answer().contains("Rp "));
        assertEquals(List.of(new QuickReply("Bar Side", "Berapa minimum spend area VIP dan Bar Side?")),
                result.quickReplies());
    }

    @Test
    void unknownAreaWithConfirmedExactAreaReturnsNoPricesAndCompleteCombinedQuickReplies() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("VIP", 5_000_000, "AVAILABLE"),
            new PublicTableInfo("Bar Side", 0, "AVAILABLE"),
            new PublicTableInfo("Main Floor", 0, "AVAILABLE")
        ));

        ChatAnswerService.AnswerResult result = service.answerLocalResult(
                VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "VIP dan Skybox");
        assertFalse(result.answer().contains("Rp "));
        assertEquals(List.of(
                new QuickReply("Bar Side", "Berapa minimum spend area VIP dan Bar Side?"),
                new QuickReply("Main Floor", "Berapa minimum spend area VIP dan Main Floor?")),
                result.quickReplies());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "minimum spend berapa?",
            "minimum spend malam Sabtu berapa?",
            "Kalau tanpa pilih area, list all minimum-spend values dong.",
            "Do any active areas have no minimum spend?",
            "minimum spend nya berapa?",
            "minimum spend-nya berapa?",
            "berapa minimum spend di sini?",
            "minimum spend buat 4 orang berapa?",
            "minimum spend yang paling murah?",
            "harga minimum spend dong"
    })
    void genericMinimumSpendQuestionsKeepVenueWideSummary(String query) {
        stubCompleteMinimumSpendAreas();

        assertEquals(VENUE_WIDE_MINIMUM_SPEND_RESPONSE, service.answerLocal(
                VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, query));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "minimum spend berapa kak?",
            "berapa min spend gan?",
            "halo kak, minimum spend berapa?",
            "saya mau tanya minimum spend",
            "min spend nya brp?",
            "ada minimum spend gak?"
    })
    void conversationalWordingKeepsPlainVenueWideSummary(String query) {
        stubCompleteMinimumSpendAreas();

        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, query);
        assertEquals(VENUE_WIDE_MINIMUM_SPEND_RESPONSE, result);
        assertFalse(result.contains("Jika area yang Anda maksud"), "Plain summary must not carry the disclaimer");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "minimum spend VIP, kak?",
            "halo, minimum spend VIP berapa?"
    })
    void conversationalWordingStillReturnsExactVipFacts(String query) {
        stubCompleteMinimumSpendAreas();

        String result = serviceWithVariant(0).answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, query);
        assertEquals(VIP_MINIMUM_SPEND_RESPONSE, result);
        assertFalse(result.contains("Main Floor"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "minimum spend sky box berapa?",
            "minimum spend private room berapa?"
    })
    void multiTokenUnresolvedAreaGetsDisclaimerAndVenueWideSummary(String query) {
        stubCompleteMinimumSpendAreas();

        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, query);
        assertEquals(UNKNOWN_AREA_DISCLAIMER + VENUE_WIDE_MINIMUM_SPEND_RESPONSE, result);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "minimum spend rooftop berapa?",
            "berapa minimum spend rooftop kak?"
    })
    void singleTokenUnknownAreaStillReturnsUnknownAreaResponse(String query) {
        stubCompleteMinimumSpendAreas();

        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, query);
        assertEquals(UNKNOWN_AREA_RESPONSE, result);
        assertFalse(result.contains("Rp "));
    }

    @Test
    void newlyAddedGenericTokensNeverTriggerUnknownAreaOrDisclaimer() {
        stubCompleteMinimumSpendAreas();
        List<String> newTokens = List.of(
                "kak", "kakak", "ka", "gan", "bang", "mas", "mbak", "bro", "sis", "om", "pak", "bu",
                "deh", "kok", "halo", "hai", "hi", "gak", "ga", "nggak", "berapaan", "brp", "kalo",
                "tau", "tahu", "disini", "sekarang", "saya", "aku", "tanya", "kira", "makasih", "here",
                "paling", "murah");
        for (String token : newTokens) {
            String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND,
                    "minimum spend " + token);
            assertEquals(VENUE_WIDE_MINIMUM_SPEND_RESPONSE, result, "Token must be generic: " + token);
        }
    }

    @Test
    void exactWeekdayAreaNameIsResolvedBeforeGenericFiltering() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("Saturday", 2_000_000, "AVAILABLE")
        ));
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND,
                "minimum spend Saturday berapa?");
        assertTrue(result.contains("Saturday") && result.contains("Rp 2.000.000"));
    }

    @Test
    void d8_15To18ResolveSpecificAreaFactsOrAskForClarification() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("VIP", 0, "AVAILABLE"),
            new PublicTableInfo("VIP", 1_000_000, "AVAILABLE"),
            new PublicTableInfo("VIP", 3_000_000, "AVAILABLE"),
            new PublicTableInfo("Main Floor", 0, "AVAILABLE"),
            new PublicTableInfo("Bar Side", 0, "AVAILABLE")
        ));
        String mainFloor = service.answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND,
                "Apakah Main Floor punya minimum spend?");
        assertTrue(mainFloor.contains("Main Floor") && mainFloor.contains("tidak"));
        assertFalse(mainFloor.contains("Rp "));

        String vip = service.answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND,
                "For VIP, do some tables have no minimum while others require one?");
        assertTrue(vip.contains("VIP") && vip.toLowerCase(java.util.Locale.ROOT).contains("tidak")
                && vip.contains("Rp 1.000.000") && vip.contains("Rp 3.000.000"), vip);
        assertFalse(vip.contains("Main Floor"));

        String barSide = service.answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND,
                "Apakah Bar Side ada minimum belanja?");
        assertTrue(barSide.contains("Bar Side") && barSide.contains("tidak"));
        assertFalse(barSide.contains("Rp "));

        String skybox = service.answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND,
                "What is the minimum spend for Skybox?");
        assertTrue(skybox.contains("belum dapat dipastikan") && skybox.contains("VIP"));
        assertFalse(skybox.contains("Rp "));
    }

    @Test
    void minimumSpendAllZeroAreaNeverShowsRupiahZero() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("Main Floor", 0, "AVAILABLE")
        ));
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend main floor");

        assertTrue(result.contains("Main Floor"));
        assertFalse(result.contains("Rp 0"), "Must not show Rp 0 as a price");
        assertTrue(result.contains("minimum spend"));
    }

    @Test
    void minimumSpendAllZeroVariantsAreExact() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("Main Floor", 0, "AVAILABLE")
        ));
        assertEquals("Area Main Floor tidak menerapkan minimum spend.",
                serviceWithVariant(0).answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend main floor"));
        assertEquals("Untuk area Main Floor, tidak ada minimum spend yang berlaku.",
                serviceWithVariant(1).answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend main floor"));
        assertEquals("Di area Main Floor tidak berlaku minimum spend.",
                serviceWithVariant(2).answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend main floor"));
    }

    @Test
    void minimumSpendEqualPositiveVariantsAreExact() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("VIP", 5_000_000, "AVAILABLE")
        ));
        assertEquals("Minimum spend area VIP Rp 5.000.000.",
                serviceWithVariant(0).answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend vip"));
        assertEquals("Untuk area VIP, minimum spend-nya Rp 5.000.000.",
                serviceWithVariant(1).answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend vip"));
        assertEquals("Area VIP memiliki minimum spend Rp 5.000.000.",
                serviceWithVariant(2).answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend vip"));
    }

    @Test
    void minimumSpendPositiveRangeVariantsAreExact() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("VIP", 1_000_000, "AVAILABLE"),
            new PublicTableInfo("VIP", 3_000_000, "AVAILABLE")
        ));
        assertEquals("Minimum spend area VIP berkisar Rp 1.000.000 sampai Rp 3.000.000.",
                serviceWithVariant(0).answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend vip"));
        assertEquals("Untuk area VIP, minimum spend berada di rentang Rp 1.000.000 sampai Rp 3.000.000.",
                serviceWithVariant(1).answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend vip"));
        assertEquals("Area VIP punya minimum spend yang berbeda-beda, dari Rp 1.000.000 sampai Rp 3.000.000.",
                serviceWithVariant(2).answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend vip"));
    }

    @Test
    void minimumSpendMixedZeroAndSinglePositiveVariantsAreExact() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("VIP", 0, "AVAILABLE"),
            new PublicTableInfo("VIP", 2_000_000, "AVAILABLE")
        ));
        assertEquals("Sebagian meja di area VIP tidak memiliki minimum spend. Untuk meja yang menerapkan minimum spend, nilainya Rp 2.000.000.",
                serviceWithVariant(0).answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend vip"));
        assertEquals("Di area VIP ada meja tanpa minimum spend, sementara meja yang lain memiliki minimum spend Rp 2.000.000.",
                serviceWithVariant(1).answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend vip"));
        assertEquals("Tidak semua meja di area VIP punya minimum spend. Yang punya, nilainya Rp 2.000.000.",
                serviceWithVariant(2).answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend vip"));
    }

    @Test
    void minimumSpendMixedZeroAndMultiplePositiveVariantsAreExact() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("VIP", 0, "AVAILABLE"),
            new PublicTableInfo("VIP", 1_000_000, "AVAILABLE"),
            new PublicTableInfo("VIP", 3_000_000, "AVAILABLE")
        ));
        assertEquals("Sebagian meja di area VIP tidak memiliki minimum spend. Untuk meja yang menerapkan minimum spend, nilainya berkisar Rp 1.000.000 sampai Rp 3.000.000.",
                serviceWithVariant(0).answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend vip"));
        assertEquals("Di area VIP ada meja tanpa minimum spend, sementara meja yang lain memiliki minimum spend berkisar Rp 1.000.000 sampai Rp 3.000.000.",
                serviceWithVariant(1).answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend vip"));
        assertEquals("Tidak semua meja di area VIP punya minimum spend. Yang punya, nilainya berkisar Rp 1.000.000 sampai Rp 3.000.000.",
                serviceWithVariant(2).answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend vip"));
    }

    @Test
    void minimumSpendMixedUsesPositiveLowerBoundAndNeverShowsRupiahZero() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("VIP", 0, "AVAILABLE"),
            new PublicTableInfo("VIP", 1_000_000, "AVAILABLE"),
            new PublicTableInfo("VIP", 3_000_000, "AVAILABLE")
        ));
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend vip");

        assertFalse(result.contains("Rp 0"), "Zero must not be the displayed lower bound");
        assertTrue(result.contains("Rp 1.000.000"));
        assertTrue(result.contains("Rp 3.000.000"));
    }

    @Test
    void minimumSpendWithoutAreaKeepsExactLegacyOutput() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("Main Floor", 0, "AVAILABLE"),
            new PublicTableInfo("VIP", 5_000_000, "AVAILABLE")
        ));
        String expected = "Minimum spend di Moon Harbor: Main Floor Rp 0; VIP Rp 5.000.000.";

        assertEquals(expected,
                service.answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend berapa?"));
        assertEquals(expected,
                service.answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "   "));
        assertEquals(expected,
                service.answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND));
    }

    @Test
    void minimumSpendAmbiguousAreaReturnsDeterministicClarification() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("VIP", 5_000_000, "AVAILABLE"),
            new PublicTableInfo("Main Floor", 0, "AVAILABLE")
        ));
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND,
                "minimum spend VIP atau Main Floor berapa?");

        assertEquals("Saya menemukan beberapa area yang cocok: Main Floor, VIP. Area mana yang Anda maksud?", result);
        assertEquals(result,
                service.answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND,
                        "minimum spend VIP atau Main Floor berapa?"));
    }

    @Test
    void minimumSpendSelectorCanForceEachVariantAndIsDeterministic() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("VIP", 5_000_000, "AVAILABLE")
        ));
        String first = serviceWithVariant(0).answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend vip");
        String second = serviceWithVariant(1).answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend vip");
        String third = serviceWithVariant(2).answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend vip");

        assertNotEquals(first, second);
        assertNotEquals(second, third);
        assertNotEquals(first, third);

        String repeated = service.answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend vip");
        assertEquals(repeated,
                service.answerLocal(VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend vip"));
        assertTrue(List.of(first, second, third).contains(repeated),
                "Default selector must pick one of the three controlled variants");
    }

    @Test
    void fallbackMinimumSpendWithMessageResolvesArea() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("VIP", 5_000_000, "AVAILABLE"),
            new PublicTableInfo("Main Floor", 0, "AVAILABLE")
        ));
        String result = service.answerFallback(VENUE_ID, VENUE, ChatFallbackCategory.MINIMUM_SPEND,
                "minimum spend vip berapa?");

        assertTrue(result.contains("VIP"));
        assertTrue(result.contains("Rp 5.000.000"));
        assertFalse(result.contains("Main Floor"), "Must not mention the unmatched area");
    }

    @Test
    void fallbackMinimumSpendWithoutMessageKeepsLegacyOutput() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("VIP", 5_000_000, "AVAILABLE")
        ));
        assertEquals("Minimum spend di Moon Harbor: VIP Rp 5.000.000.",
                service.answerFallback(VENUE_ID, VENUE, ChatFallbackCategory.MINIMUM_SPEND));
    }

    @Test
    void nonMinimumSpendIntentIgnoresTheMessage() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("VIP", 5_000_000, "AVAILABLE"),
            new PublicTableInfo("Main Floor", 0, "AVAILABLE")
        ));
        String result = service.answerLocal(VENUE_ID, VENUE, ChatIntent.VENUE_AREA, "VIP");

        assertTrue(result.contains("VIP"));
        assertTrue(result.contains("Main Floor"));
    }

    // -------------------------------------------------------------------------
    // MINIMUM_SPEND quickReplies (Phase 12 PR2-B1)
    // -------------------------------------------------------------------------

    @Test
    void quickRepliesPartialAreaEmitsSingleChipAndQueriesTablesOnce() {
        stubCompleteMinimumSpendAreas();

        ChatAnswerService.AnswerResult result = service.answerLocalResult(
                VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend Bar berapa?");

        assertEquals("Apakah yang Anda maksud area Bar Side?", result.answer());
        assertEquals(List.of(new QuickReply("Bar Side", "Berapa minimum spend area Bar Side?")),
                result.quickReplies());
        verify(chatRepo, times(1)).findActivePublicTables(VENUE_ID);
    }

    @Test
    void quickRepliesAmbiguousAreaEmitsChipsForEachCandidate() {
        stubCompleteMinimumSpendAreas();

        ChatAnswerService.AnswerResult result = service.answerLocalResult(
                VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend VIP atau Main Floor berapa?");

        assertEquals("Saya menemukan beberapa area yang cocok: Main Floor, VIP. Area mana yang Anda maksud?",
                result.answer());
        assertEquals(List.of(
                new QuickReply("Main Floor", "Berapa minimum spend area Main Floor?"),
                new QuickReply("VIP", "Berapa minimum spend area VIP?")),
                result.quickReplies());
        verify(chatRepo, times(1)).findActivePublicTables(VENUE_ID);
    }

    @Test
    void quickRepliesUnknownAreaWithUpToThreeAreasEmitsChipsAndPreservesOutOfService() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("  vip ", 1_000_000, "AVAILABLE"),
            new PublicTableInfo("VIP", 3_000_000, "OCCUPIED"),
            new PublicTableInfo("Sky Deck", 2_000_000, "OUT_OF_SERVICE"),
            new PublicTableInfo("Garden Room", 0, "AVAILABLE")
        ));

        ChatAnswerService.AnswerResult result = service.answerLocalResult(
                VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend Skybox berapa?");

        assertEquals("Area yang Anda maksud belum dapat dipastikan. Area aktif: vip, Sky Deck, Garden Room. Silakan pilih salah satu area tersebut.",
                result.answer());
        assertEquals(List.of(
                new QuickReply("vip", "Berapa minimum spend area vip?"),
                new QuickReply("Sky Deck", "Berapa minimum spend area Sky Deck?"),
                new QuickReply("Garden Room", "Berapa minimum spend area Garden Room?")),
                result.quickReplies());
        verify(chatRepo, times(1)).findActivePublicTables(VENUE_ID);
    }

    @Test
    void quickRepliesUnknownAreaWithMoreThanThreeAreasReturnsEmpty() {
        stubCompleteMinimumSpendAreas();

        ChatAnswerService.AnswerResult result = service.answerLocalResult(
                VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend rooftop berapa?");

        assertEquals(UNKNOWN_AREA_RESPONSE, result.answer());
        assertEquals(List.of(), result.quickReplies());
    }

    @Test
    void quickRepliesDisclaimerBranchAlwaysReturnsEmpty() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("VIP", 5_000_000, "AVAILABLE"),
            new PublicTableInfo("Main Floor", 0, "AVAILABLE")
        ));

        ChatAnswerService.AnswerResult result = service.answerLocalResult(
                VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend sky box berapa?");

        assertTrue(result.answer().startsWith(UNKNOWN_AREA_DISCLAIMER));
        assertEquals(List.of(), result.quickReplies());
    }

    @Test
    void quickRepliesExactMatchReturnsEmpty() {
        stubCompleteMinimumSpendAreas();

        ChatAnswerService.AnswerResult result = serviceWithVariant(0).answerLocalResult(
                VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend VIP berapa?");

        assertEquals(VIP_MINIMUM_SPEND_RESPONSE, result.answer());
        assertEquals(List.of(), result.quickReplies());
    }

    @Test
    void quickRepliesOtherIntentReturnsEmpty() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("VIP", 5_000_000, "AVAILABLE")
        ));

        ChatAnswerService.AnswerResult result = service.answerLocalResult(
                VENUE_ID, VENUE, ChatIntent.VENUE_AREA, "minimum spend Bar berapa?");

        assertEquals(List.of(), result.quickReplies());
    }

    @Test
    void quickRepliesOmitsOverLongAreaNameNeverTruncates() {
        String longArea = "A".repeat(81);
        String maxArea = "B".repeat(80);
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo(longArea, 1_000_000, "AVAILABLE"),
            new PublicTableInfo(maxArea, 2_000_000, "AVAILABLE")
        ));

        ChatAnswerService.AnswerResult result = service.answerLocalResult(
                VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend Skybox berapa?");

        assertEquals(List.of(new QuickReply(maxArea, "Berapa minimum spend area " + maxArea + "?")),
                result.quickReplies());
    }

    @Test
    void quickRepliesFallbackMinimumSpendEmitsClarificationChips() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("Bar Side", 0, "AVAILABLE"),
            new PublicTableInfo("VIP", 5_000_000, "AVAILABLE")
        ));

        ChatAnswerService.AnswerResult result = service.answerFallbackResult(
                VENUE_ID, VENUE, ChatFallbackCategory.MINIMUM_SPEND, "minimum spend Bar berapa?");

        assertEquals("Apakah yang Anda maksud area Bar Side?", result.answer());
        assertEquals(List.of(new QuickReply("Bar Side", "Berapa minimum spend area Bar Side?")),
                result.quickReplies());
    }

    @ParameterizedTest
    @ValueSource(strings = {"VIP atau Skybox", "VIP or Skybox"})
    void quickRepliesAlternativeWithUnknownAreaPreservesConfirmedAreaAndOrSemantics(String query) {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("VIP", 5_000_000, "AVAILABLE"),
            new PublicTableInfo("Main Floor", 0, "AVAILABLE"),
            new PublicTableInfo("Bar Side", 1_000_000, "AVAILABLE")
        ));

        ChatAnswerService.AnswerResult result = service.answerLocalResult(
                VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, query);

        assertEquals("Area yang Anda maksud belum dapat dipastikan. Area aktif: VIP, Main Floor, Bar Side. Silakan pilih salah satu area tersebut.",
                result.answer());
        assertFalse(result.answer().contains("Rp "), "Must not give partial price");
        assertEquals(List.of(
                new QuickReply("Main Floor", "Berapa minimum spend area VIP atau Main Floor?"),
                new QuickReply("Bar Side", "Berapa minimum spend area VIP atau Bar Side?")),
                result.quickReplies());
    }

    @Test
    void englishAndWithUnknownAreaReturnsClarificationWithoutPartialPrice() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("VIP", 5_000_000, "AVAILABLE"),
            new PublicTableInfo("Main Floor", 0, "AVAILABLE"),
            new PublicTableInfo("Bar Side", 1_000_000, "AVAILABLE")
        ));

        ChatAnswerService.AnswerResult result = service.answerLocalResult(
                VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "VIP and Skybox");

        assertEquals("Area yang Anda maksud belum dapat dipastikan. Area aktif: VIP, Main Floor, Bar Side. Silakan pilih salah satu area tersebut.",
                result.answer());
        assertFalse(result.answer().contains("Rp "), "Must not give partial price");
        assertEquals(List.of(
                new QuickReply("Main Floor", "Berapa minimum spend area VIP dan Main Floor?"),
                new QuickReply("Bar Side", "Berapa minimum spend area VIP dan Bar Side?")),
                result.quickReplies());
    }

    @Test
    void exactValidMultiAreaWithEnglishAndReturnsCombinedFacts() {
        stubCompleteMinimumSpendAreas();

        ChatAnswerService.AnswerResult result = service.answerLocalResult(
                VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend VIP and Main Floor?");

        assertEquals(
                "VIP: sebagian meja tanpa minimum spend, meja lainnya Rp 1.000.000 sampai Rp 3.000.000. Main Floor: tidak ada minimum spend.",
                result.answer());
        assertEquals(List.of(), result.quickReplies());
    }

    @Test
    void exactValidMultiAreaTreatsVipAndVvipAsDistinctAreas() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("VIP", 2_000_000, "AVAILABLE"),
            new PublicTableInfo("VVIP", 5_000_000, "AVAILABLE")
        ));

        ChatAnswerService.AnswerResult result = service.answerLocalResult(
                VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend VIP dan VVIP?");

        assertEquals("VIP: Rp 2.000.000. VVIP: Rp 5.000.000.", result.answer());
        assertEquals(List.of(), result.quickReplies());
    }

    @Test
    void validAreaCombinedWithInactiveAreaReturnsClarificationWithoutPartialPrice() {
        when(chatRepo.findActivePublicTables(VENUE_ID)).thenReturn(List.of(
            new PublicTableInfo("VIP", 5_000_000, "AVAILABLE"),
            new PublicTableInfo("Main Floor", 0, "AVAILABLE")
        ));

        ChatAnswerService.AnswerResult result = service.answerLocalResult(
                VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "VIP dan Rooftop");

        assertFalse(result.answer().contains("Rp "), "Must not give partial price");
        assertTrue(result.answer().contains("Area yang Anda maksud belum dapat dipastikan."), result.answer());
        assertEquals(List.of(
                new QuickReply("Main Floor", "Berapa minimum spend area VIP dan Main Floor?")),
                result.quickReplies());
    }

    @Test
    void englishOrConnectorReturnsClarificationWithoutMultiAreaFacts() {
        stubCompleteMinimumSpendAreas();

        ChatAnswerService.AnswerResult result = service.answerLocalResult(
                VENUE_ID, VENUE, ChatIntent.MINIMUM_SPEND, "minimum spend VIP or Main Floor?");

        assertEquals("Saya menemukan beberapa area yang cocok: Main Floor, VIP. Area mana yang Anda maksud?",
                result.answer());
        assertFalse(result.answer().contains("Rp "), "Must not give partial price or multi-area facts");
        assertEquals(List.of(
                new QuickReply("Main Floor", "Berapa minimum spend area Main Floor?"),
                new QuickReply("VIP", "Berapa minimum spend area VIP?")),
                result.quickReplies());
    }

    @Test
    void interactionGreetingUsesVenueTimezoneNotJakartaForTimeWord() {
        // 2026-12-28T09:00:00Z = 01:00 in America/Los_Angeles (UTC-8), 16:00 in Asia/Jakarta (UTC+7)
        java.time.Clock fixed = java.time.Clock.fixed(
                java.time.Instant.parse("2026-12-28T09:00:00Z"), java.time.ZoneOffset.UTC);
        when(timeRepo.findActiveVenueTime(VENUE_ID)).thenReturn(
                Optional.of(new VenueTimeContext(java.time.ZoneId.of("America/Los_Angeles"), 4)));

        String idReply = service.answerInteraction(VENUE_ID, VENUE,
                new ChatClassification.Interaction(
                        ChatClassification.Kind.GREETING, ChatClassification.Language.ID, "kak"), fixed);
        String enReply = service.answerInteraction(VENUE_ID, VENUE,
                new ChatClassification.Interaction(
                        ChatClassification.Kind.GREETING, ChatClassification.Language.EN, null), fixed);

        assertEquals("Selamat malam kak! Ada yang bisa saya bantu seputar Moon Harbor?", idReply);
        assertEquals("Good evening! How can I help you with Moon Harbor?", enReply);
    }

    @Test
    void interactionGreetingWithoutTimezoneOmitsTimeWord() {
        when(timeRepo.findActiveVenueTime(VENUE_ID)).thenReturn(Optional.empty());

        String idReply = service.answerInteraction(VENUE_ID, VENUE,
                new ChatClassification.Interaction(
                        ChatClassification.Kind.GREETING, ChatClassification.Language.ID, null), FIXED_CLOCK);
        String enReply = service.answerInteraction(VENUE_ID, VENUE,
                new ChatClassification.Interaction(
                        ChatClassification.Kind.GREETING, ChatClassification.Language.EN, "bro"), FIXED_CLOCK);

        assertEquals("Halo! Ada yang bisa saya bantu seputar Moon Harbor?", idReply);
        assertEquals("Hello bro! How can I help you with Moon Harbor?", enReply);
    }

    @Test
    void interactionFarewellNeedsNoTimeWordAndMirrorsSalutation() {
        String idReply = service.answerInteraction(VENUE_ID, VENUE,
                new ChatClassification.Interaction(
                        ChatClassification.Kind.FAREWELL, ChatClassification.Language.ID, null), FIXED_CLOCK);
        String enReply = service.answerInteraction(VENUE_ID, VENUE,
                new ChatClassification.Interaction(
                        ChatClassification.Kind.FAREWELL, ChatClassification.Language.EN, "sis"), FIXED_CLOCK);

        assertEquals("Sampai jumpa! Silakan kembali kapan saja jika butuh info seputar Moon Harbor.", idReply);
        assertEquals("Goodbye sis! Feel free to come back anytime if you need help with Moon Harbor.", enReply);
        verify(timeRepo, never()).findActiveVenueTime(VENUE_ID);
    }

    @Test
    void interactionThanksReturnsLocalizedPoliteReply() {
        String idReply = service.answerInteraction(VENUE_ID, VENUE,
                new ChatClassification.Interaction(
                        ChatClassification.Kind.THANKS, ChatClassification.Language.ID, null), FIXED_CLOCK);
        String enReply = service.answerInteraction(VENUE_ID, VENUE,
                new ChatClassification.Interaction(
                        ChatClassification.Kind.THANKS, ChatClassification.Language.EN, null), FIXED_CLOCK);

        assertEquals("Sama-sama! Ada yang bisa saya bantu seputar Moon Harbor?", idReply);
        assertEquals("You're welcome! Let me know if you need anything else about Moon Harbor.", enReply);
        verify(timeRepo, never()).findActiveVenueTime(VENUE_ID);
    }

    @Test
    void courtesyPrefixUsesOnlyApprovedLocalizedTemplatesAndPreservesAnswerTail() {
        assertEquals("Halo! Jawaban faktual.", service.addCourtesyPrefix(
                "Jawaban faktual.", ChatClassification.CourtesyPrefix.GREETING_ID));
        assertEquals("Hello! Factual answer.", service.addCourtesyPrefix(
                "Factual answer.", ChatClassification.CourtesyPrefix.GREETING_EN));
        assertEquals("Sama-sama! Jawaban faktual.", service.addCourtesyPrefix(
                "Jawaban faktual.", ChatClassification.CourtesyPrefix.THANKS_ID));
        assertEquals("You're welcome! Factual answer.", service.addCourtesyPrefix(
                "Factual answer.", ChatClassification.CourtesyPrefix.THANKS_EN));
    }

    @Test
    void courtesyLocalIntentsReturnPlainIndonesianRepliesWithEmptyQuickReplies() {
        ChatAnswerService.AnswerResult greeting =
                service.answerLocalResult(VENUE_ID, VENUE, ChatIntent.GREETING, "hi there");
        assertEquals("Halo! Ada yang bisa saya bantu seputar venue ini?", greeting.answer());
        assertTrue(greeting.quickReplies().isEmpty());

        ChatAnswerService.AnswerResult thanks =
                service.answerLocalResult(VENUE_ID, VENUE, ChatIntent.THANKS, "thanks a bunch");
        assertEquals("Sama-sama! Ada yang bisa saya bantu seputar venue ini?", thanks.answer());
        assertTrue(thanks.quickReplies().isEmpty());

        ChatAnswerService.AnswerResult farewell =
                service.answerLocalResult(VENUE_ID, VENUE, ChatIntent.FAREWELL, "see you tomorrow");
        assertEquals("Sampai jumpa! Silakan kembali kapan saja jika membutuhkan informasi tentang venue ini.",
                farewell.answer());
        assertTrue(farewell.quickReplies().isEmpty());
    }

    @Test
    void courtesyLowConfidenceReturnsNeutralIndonesianClarification() {
        assertEquals(
                "Maaf, saya belum yakin memahami pesan Anda. Bisa jelaskan apa yang ingin Anda ketahui tentang venue ini?",
                service.answerCourtesyLowConfidence());
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private static void assertNotBlank(String value) {
        assertNotNull(value);
        assertFalse(value.isBlank(), "Answer must not be blank");
    }

    private static void assertNoNullLiteral(String value) {
        assertFalse(value.contains("null"), "Answer must not contain literal 'null'");
    }
}
