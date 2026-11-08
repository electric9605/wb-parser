package com.example.parser;

import com.example.parser.model.Review;
import com.example.parser.repository.ReviewRepository;
import com.example.parser.service.ReviewService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import com.example.parser.repository.ReviewParseJobRepository;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class ReviewServiceTest {

    @Autowired
    private ReviewService reviewService;

    @Autowired
    private ReviewRepository reviewRepository;

    @Autowired
    private ReviewParseJobRepository reviewParseJobRepository;

    @BeforeEach
    void setUp() {
        reviewParseJobRepository.deleteAll();
        reviewRepository.deleteAll();
    }

    @Test
    void shouldSaveNewReview() {

        Review review = createReview(
                "123",
                "product-1",
                "Хороший товар"
        );

        Review savedReview = reviewService.saveOrUpdate(review);

        assertThat(savedReview.getId()).isNotNull();
        assertThat(reviewRepository.count()).isEqualTo(1);
        assertThat(savedReview.getText()).isEqualTo("Хороший товар");
    }

    @Test
    void shouldUpdateExistingReview() {

        Review firstReview = createReview(
                "123",
                "product-1",
                "Старый текст"
        );

        firstReview.setCollectedAt(
                LocalDateTime.of(2026, 1, 1, 10, 0)
        );

        Review savedReview = reviewService.saveOrUpdate(firstReview);

        Review updatedReview = createReview(
                "123",
                "product-1",
                "Новый текст"
        );

        Review result = reviewService.saveOrUpdate(updatedReview);

        assertThat(result.getId()).isEqualTo(savedReview.getId());
        assertThat(result.getText()).isEqualTo("Новый текст");
        assertThat(result.getCollectedAt())
                .isEqualTo(LocalDateTime.of(2026, 1, 1, 10, 0));

        assertThat(reviewRepository.count()).isEqualTo(1);
    }

    @Test
    void shouldSaveReviewsForDifferentProducts() {

        Review firstReview = createReview(
                "123",
                "product-1",
                "Отзыв первого товара"
        );

        Review secondReview = createReview(
                "123",
                "product-2",
                "Отзыв второго товара"
        );

        reviewService.saveOrUpdate(firstReview);
        reviewService.saveOrUpdate(secondReview);

        assertThat(reviewRepository.count()).isEqualTo(2);
    }

    private Review createReview(
            String externalId,
            String productId,
            String text
    ) {
        Review review = new Review();

        review.setExternalId(externalId);
        review.setProductId(productId);
        review.setSource("WILDBERRIES");
        review.setAuthor("Иван");
        review.setRating(5);
        review.setText(text);
        review.setReviewDate(LocalDateTime.of(2026, 10, 1, 12, 0));
        review.setProductUrl("https://www.wildberries.ru/catalog/" + productId);

        return review;
    }
}