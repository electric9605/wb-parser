package com.example.parser.parser;

import com.example.parser.dto.WildberriesFeedback;
import com.example.parser.dto.WildberriesUserDetails;
import com.example.parser.model.Review;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WildberriesReviewMapperTest {

    private final WildberriesReviewMapper mapper =
            new WildberriesReviewMapper();

    @Test
    void shouldMapWildberriesFeedbackToReview() {

        WildberriesUserDetails userDetails = new WildberriesUserDetails();
        userDetails.setName("Тестовый автор");

        WildberriesFeedback feedback = new WildberriesFeedback();
        feedback.setId("feedback-123");
        feedback.setNmId(123456789L);
        feedback.setWbUserDetails(userDetails);
        feedback.setProductValuation(5);
        feedback.setText("Хороший товар");
        feedback.setPros("Качество");
        feedback.setCons("Нет");

        feedback.setCreatedDate("2026-11-03T13:33:44.326Z");

        Review review = mapper.toReview(feedback);

        assertEquals("feedback-123", review.getExternalId());
        assertEquals("123456789", review.getProductId());
        assertEquals("wildberries", review.getSource());
        assertEquals("Тестовый автор", review.getAuthor());
        assertEquals(5, review.getRating());
        assertEquals("Хороший товар", review.getText());
        assertEquals("Качество", review.getPros());
        assertEquals("Нет", review.getCons());

        assertEquals(
                "2026-11-03T13:33:44.326",
                review.getReviewDate().toString()
        );

        assertEquals(
                "https://www.wildberries.ru/catalog/123456789/detail.aspx",
                review.getProductUrl()
        );
    }

    @Test
    void shouldAllowMissingUserDetails() {

        WildberriesFeedback feedback = new WildberriesFeedback();
        feedback.setId("feedback-456");
        feedback.setNmId(987654321L);

        Review review = mapper.toReview(feedback);

        assertNull(review.getAuthor());
    }

    @Test
    void shouldRejectNullFeedback() {

        assertThrows(
                IllegalArgumentException.class,
                () -> mapper.toReview(null)
        );
    }

    @Test
    void shouldRejectFeedbackWithoutId() {

        WildberriesFeedback feedback = new WildberriesFeedback();
        feedback.setNmId(123456789L);

        assertThrows(
                IllegalArgumentException.class,
                () -> mapper.toReview(feedback)
        );
    }
}