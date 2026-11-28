package com.nightvenue.api.chat;

import com.nightvenue.api.businessday.BusinessDateService;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Component
public final class LlmContextBuilder {

    private final ChatRepository chatRepository;
    private final ChatVenueTimeRepository venueTimeRepository;
    private final LlmProperties properties;
    private final BusinessDateService businessDateService;

    public LlmContextBuilder(ChatRepository chatRepository,
                             ChatVenueTimeRepository venueTimeRepository,
                             LlmProperties properties,
                             BusinessDateService businessDateService) {
        this.chatRepository = Objects.requireNonNull(chatRepository);
        this.venueTimeRepository = Objects.requireNonNull(venueTimeRepository);
        this.properties = Objects.requireNonNull(properties);
        this.businessDateService = Objects.requireNonNull(businessDateService);
    }

    public String build(long venueId, PublicVenueProfile venue, String userMessage) {
        Objects.requireNonNull(venue, "venue must not be null");
        Objects.requireNonNull(userMessage, "userMessage must not be null");

        List<String> items = new ArrayList<>();
        items.add("Venue: " + safe(venue.name()));
        if (venue.address() != null && !venue.address().isBlank()) {
            items.add("Address: " + venue.address());
        }
        if (venue.openingHours() != null && !venue.openingHours().isBlank()) {
            items.add("Opening hours: " + venue.openingHours());
        }
        for (PublicTableInfo table : chatRepository.findActivePublicTables(venueId)) {
            items.add("Table area=" + safe(table.area()) + ", status=" + safe(table.status())
                    + ", minimumSpend=" + table.minimumSpend());
        }
        for (PublicProductInfo product : chatRepository.findActiveProductsWithCategory(venueId)) {
            items.add("Menu " + safe(product.category()) + ": " + safe(product.name())
                    + " " + product.price());
        }
        java.util.Optional<VenueTimeContext> venueTime = venueTimeRepository.findActiveVenueTime(venueId);
        if (venueTime.isPresent()) {
            VenueTimeContext context = venueTime.orElseThrow();
            LocalDate businessDate = businessDateService.currentBusinessDate(context.zone(), context.cutoffHour());
            for (PromotionWindow promotion : chatRepository.findActivePromotions(venueId, businessDate)) {
                items.add("Promotion: " + safe(promotion.title()) + " until " + promotion.endsOn());
            }
        }

        StringBuilder context = new StringBuilder();
        int limit = properties.getMaxContextCodePoints();
        for (String item : items) {
            int separator = context.length() == 0 ? 0 : 1;
            int itemPoints = item.codePointCount(0, item.length());
            int currentPoints = context.toString().codePointCount(0, context.length());
            if (currentPoints + separator + itemPoints > limit) {
                break;
            }
            if (separator > 0) context.append('\n');
            context.append(item);
        }
        return context.toString();
    }

    public String build(long venueId, PublicVenueProfile venue) {
        return build(venueId, venue, "");
    }

    private static String safe(String value) {
        return value == null || value.isBlank() ? "unknown" : value;
    }
}
