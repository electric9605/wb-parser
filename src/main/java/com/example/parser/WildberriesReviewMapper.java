package com.example.parser.parser;

import com.example.parser.dto.WildberriesFeedback;
import com.example.parser.model.Review;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Component
public class WildberriesReviewMapper {

    private static final String SOURCE = "wildberries";

    public Review toReview(WildberriesFeedback feedback) {

        if (feedback == null) {
            throw new IllegalArgumentException(
                    "Отзыв не может быть null"
            );
        }

        if (feedback.getId() == null || feedback.getId().isBlank()) {
            throw new IllegalArgumentException(
                    "У отзыва отсутствует внешний ID"
            );
        }

        if (feedback.getNmId() == null) {
            throw new IllegalArgumentException(
                    "У отзыва отсутствует ID товара"
            );
        }

        Review review = new Review();

        review.setExternalId(feedback.getId());
        review.setProductId(String.valueOf(feedback.getNmId()));
        review.setSource(SOURCE);

        if (feedback.getWbUserDetails() != null) {
            review.setAuthor(feedback.getWbUserDetails().getName());
        }

        review.setRating(feedback.getProductValuation());
        review.setText(feedback.getText());
        review.setPros(feedback.getPros());
        review.setCons(feedback.getCons());

        if (feedback.getCreatedDate() != null
                && !feedback.getCreatedDate().isBlank()) {

            review.setReviewDate(
                    OffsetDateTime.parse(feedback.getCreatedDate())
                            .withOffsetSameInstant(ZoneOffset.UTC)
                            .toLocalDateTime()
            );
        }

        review.setProductUrl(
                "https://www.wildberries.ru/catalog/"
                        + feedback.getNmId()
                        + "/detail.aspx"
        );

        return review;
    }
}