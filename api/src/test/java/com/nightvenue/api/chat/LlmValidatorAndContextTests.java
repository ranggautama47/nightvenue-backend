package com.nightvenue.api.chat;

import com.nightvenue.api.businessday.BusinessDateService;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LlmValidatorAndContextTests {

    @Test
    void nullAnswerRejected() {
        LlmProperties defaultProps = new LlmProperties();
        LlmOutputValidator validator = new LlmOutputValidator(defaultProps);
        assertFalse(validator.isValid(null));
    }

    @Test
    void blankAndWhitespaceOnlyAnswersRejected() {
        LlmOutputValidator validator = new LlmOutputValidator(new LlmProperties());
        assertFalse(validator.isValid(""));
        assertFalse(validator.isValid("   \n\t  "));
    }

    @Test
    void fencedCodeBlocksRejected() {
        LlmOutputValidator validator = new LlmOutputValidator(new LlmProperties());
        assertFalse(validator.isValid("Here is code:\n```java\nSystem.out.println(1);\n```"));
        assertFalse(validator.isValid("~~~\ncode\n~~~"));
    }

    @Test
    void answerAtEffectiveLimitAccepted() {
        LlmProperties defaultProps = new LlmProperties();
        LlmOutputValidator validator = new LlmOutputValidator(defaultProps);
        String atLimit = "a".repeat(1500);
        assertTrue(validator.isValid(atLimit));
        assertDoesNotThrow(() -> validator.validate(atLimit));
    }

    @Test
    void answerAtEffectiveLimitPlusOneRejected() {
        LlmProperties defaultProps = new LlmProperties();
        LlmOutputValidator validator = new LlmOutputValidator(defaultProps);
        assertFalse(validator.isValid("a".repeat(1501)));
        LlmProviderException ex = assertThrows(LlmProviderException.class,
                () -> validator.validate("a".repeat(1501)));
        assertEquals(LlmFailureKind.TRUNCATED_OUTPUT, ex.kind());
    }

    @Test
    void supplementaryPlaneCharactersCountAsOneCodePointAtBoundaries() {
        LlmOutputValidator validator = new LlmOutputValidator(new LlmProperties());
        String emojiAtLimit = "\uD83D\uDE00".repeat(1500);
        assertEquals(3000, emojiAtLimit.length());
        assertEquals(1500, emojiAtLimit.codePointCount(0, emojiAtLimit.length()));
        assertTrue(validator.isValid(emojiAtLimit));
        assertFalse(validator.isValid("\uD83D\uDE00".repeat(1501)));
    }

    @Test
    void strictestChatResponseAndConfiguredOutputLimitsAreEnforced() {
        LlmProperties stricterProps = new LlmProperties();
        stricterProps.setMaxOutputCodePoints(200);
        LlmOutputValidator stricter = new LlmOutputValidator(stricterProps);
        assertTrue(stricter.isValid("b".repeat(200)));
        assertFalse(stricter.isValid("b".repeat(201)));

        LlmProperties looserProps = new LlmProperties();
        looserProps.setMaxOutputCodePoints(3000);
        LlmOutputValidator cappedByChatResponse = new LlmOutputValidator(looserProps);
        assertTrue(cappedByChatResponse.isValid("c".repeat(1500)));
        assertFalse(cappedByChatResponse.isValid("c".repeat(1501)));
    }

    @Test
    void contextNeverExceedsConfiguredCodePointLimit() {
        LlmProperties props = new LlmProperties();
        assertEquals(4000, props.getMaxContextCodePoints());
        ContextFixture fixture = contextFixture(props);
        String context = fixture.builder().build(42L, fixture.venue(), "What is on the menu?");
        assertTrue(context.codePointCount(0, context.length()) <= props.getMaxContextCodePoints());
    }

    @Test
    void truncationHappensOnlyAtWholeItemBoundaries() {
        LlmProperties props = new LlmProperties();
        ContextFixture fixture = contextFixture(props);
        String context = fixture.builder().build(42L, fixture.venue(), "What is on the menu?");
        assertTrue(context.contains("Venue: Moon Harbor"));
        assertTrue(context.contains("Table area=VIP, status=AVAILABLE, minimumSpend=5000000"));
        String[] lines = context.split("\n");
        String lastLine = lines[lines.length - 1];
        assertTrue(lastLine.endsWith("250000"), "Last item must not be truncated mid-line: " + lastLine);
    }

    @Test
    void contextIsDeterministicAcrossRepeatedBuilds() {
        LlmProperties props = new LlmProperties();
        ContextFixture fixture = contextFixture(props);
        String first = fixture.builder().build(42L, fixture.venue(), "What is on the menu?");
        String second = fixture.builder().build(42L, fixture.venue(), "What is on the menu?");
        assertEquals(first, second);
    }

    @Test
    void contextContainsNoCustomerPaymentBookingStaffAuthOrCredentialData() {
        LlmProperties props = new LlmProperties();
        ContextFixture fixture = contextFixture(props);
        String context = fixture.builder().build(42L, fixture.venue(), "What is on the menu?");
        String lower = context.toLowerCase();
        assertFalse(lower.contains("customer"));
        assertFalse(lower.contains("booking"));
        assertFalse(lower.contains("payment"));
        assertFalse(lower.contains("password"));
        assertFalse(lower.contains("token"));
        assertFalse(lower.contains("reserved-customer@example.test"));
        assertFalse(lower.contains("+628111234567"));
        assertFalse(lower.contains("staff-jane"));
        assertFalse(lower.contains("passwordhash"));
        assertFalse(lower.contains("bookingid"));
        assertFalse(lower.contains("auth-token"));
    }

    private static ContextFixture contextFixture(LlmProperties props) {
        ChatRepository chatRepo = mock(ChatRepository.class);
        ChatVenueTimeRepository timeRepo = mock(ChatVenueTimeRepository.class);
        BusinessDateService dateService = mock(BusinessDateService.class);
        when(chatRepo.findActiveAnswerTemplate(42L, "CUSTOMER_DATA_MARKER"))
                .thenReturn(Optional.of("reserved-customer@example.test +628111234567 "
                        + "staff-jane passwordhash bookingid auth-token"));
        PublicVenueProfile venue = new PublicVenueProfile("Moon Harbor", "North District", "{\"mon\":[\"18:00\",\"02:00\"]}");
        when(chatRepo.findActivePublicTables(42L)).thenReturn(List.of(
                new PublicTableInfo("VIP", 5000000L, "AVAILABLE")
        ));
        List<PublicProductInfo> manyProducts = new ArrayList<>();
        for (int i = 0; i < 120; i++) {
            manyProducts.add(new PublicProductInfo(
                    "Cocktail-" + i + "-\uD83C\uDF78-" + "x".repeat(40),
                    "Cocktails",
                    250000L));
        }
        when(chatRepo.findActiveProductsWithCategory(42L)).thenReturn(manyProducts);
        when(timeRepo.findActiveVenueTime(42L))
                .thenReturn(Optional.of(new VenueTimeContext(ZoneId.of("Asia/Jakarta"), 6)));
        LocalDate bizDate = LocalDate.of(2026, 6, 1);
        when(dateService.currentBusinessDate(ZoneId.of("Asia/Jakarta"), 6)).thenReturn(bizDate);
        when(chatRepo.findActivePromotions(42L, bizDate))
                .thenReturn(List.of(new PromotionWindow(1L, "Ladies Night", bizDate, bizDate.plusDays(7))));
        LlmContextBuilder builder = new LlmContextBuilder(chatRepo, timeRepo, props, dateService);
        return new ContextFixture(builder, venue);
    }

    private record ContextFixture(LlmContextBuilder builder, PublicVenueProfile venue) {
    }
}
