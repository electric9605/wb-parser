
package com.example.parser.service;

import com.example.parser.model.Review;
import com.example.parser.repository.ReviewRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
public class ReviewService {

    private final ReviewRepository reviewRepository;

    public ReviewService(ReviewRepository reviewRepository) {
        this.reviewRepository = reviewRepository;
    }

    public Review saveOrUpdate(Review incomingReview) {

        return reviewRepository
                .findBySourceAndProductIdAndExternalId(
                        incomingReview.getSource(),
                        incomingReview.getProductId(),
                        incomingReview.getExternalId()
                )
                .map(existingReview ->
                        updateAndSave(existingReview, incomingReview)
                )
                .orElseGet(() -> insertOrUpdate(incomingReview));
    }

    private Review insertOrUpdate(Review incomingReview) {

        try {
            return reviewRepository.saveAndFlush(incomingReview);

        } catch (DataIntegrityViolationException exception) {

            // Другой поток мог одновременно создать этот отзыв.
            // Повторно ищем запись после отката неудачной транзакции.
            return reviewRepository
                    .findBySourceAndProductIdAndExternalId(
                            incomingReview.getSource(),
                            incomingReview.getProductId(),
                            incomingReview.getExternalId()
                    )
                    .map(existingReview ->
                            updateAndSave(existingReview, incomingReview)
                    )
                    .orElseThrow(() -> exception);
        }
    }

    private Review updateAndSave(
            Review existingReview,
            Review incomingReview
    ) {
        updateReview(existingReview, incomingReview);
        return reviewRepository.saveAndFlush(existingReview);
    }

    private void updateReview(Review existing, Review incoming) {

        existing.setAuthor(incoming.getAuthor());
        existing.setRating(incoming.getRating());
        existing.setText(incoming.getText());
        existing.setPros(incoming.getPros());
        existing.setCons(incoming.getCons());
        existing.setReviewDate(incoming.getReviewDate());
        existing.setProductUrl(incoming.getProductUrl());

        // collectedAt не обновляем:
        // это дата первого получения отзыва.
    }
}
