
package com.example.parser.service;

import com.example.parser.dto.ReviewResponse;
import com.example.parser.model.Review;
import com.example.parser.model.ReviewParseJob;
import com.example.parser.repository.ParseJobRepository;
import com.example.parser.repository.ReviewParseJobRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReviewQueryServiceTest {

    @Mock
    private ReviewParseJobRepository reviewParseJobRepository;

    @Mock
    private ParseJobRepository parseJobRepository;

    @InjectMocks
    private ReviewQueryService reviewQueryService;

    private final Long jobId = 1L;

    private Review review1;
    private Review review2;
    private Review review3;

    @BeforeEach
    void setUp() {

        review1 = createReview(
                1L,
                3,
                LocalDateTime.of(2026, 11, 5, 10, 0)
        );

        review2 = createReview(
                2L,
                5,
                LocalDateTime.of(2026, 11, 7, 10, 0)
        );

        review3 = createReview(
                3L,
                4,
                LocalDateTime.of(2026, 11, 6, 10, 0)
        );
    }

    @Test
    void shouldSortReviewsByRatingAscending() {

        prepareStandardReviews();

        List<ReviewResponse> result =
                reviewQueryService.getReviewsByJobId(
                        jobId,
                        "rating",
                        "asc"
                );

        assertThat(result)
                .extracting(ReviewResponse::getRating)
                .containsExactly(3, 4, 5);
    }

    @Test
    void shouldSortReviewsByRatingDescending() {

        prepareStandardReviews();

        List<ReviewResponse> result =
                reviewQueryService.getReviewsByJobId(
                        jobId,
                        "rating",
                        "desc"
                );

        assertThat(result)
                .extracting(ReviewResponse::getRating)
                .containsExactly(5, 4, 3);
    }

    @Test
    void shouldSortReviewsByDateAscending() {

        prepareStandardReviews();

        List<ReviewResponse> result =
                reviewQueryService.getReviewsByJobId(
                        jobId,
                        "date",
                        "asc"
                );

        assertThat(result)
                .extracting(ReviewResponse::getReviewDate)
                .containsExactly(
                        LocalDateTime.of(2026, 11, 5, 10, 0),
                        LocalDateTime.of(2026, 11, 6, 10, 0),
                        LocalDateTime.of(2026, 11, 7, 10, 0)
                );
    }

    @Test
    void shouldSortReviewsByDateDescending() {

        prepareStandardReviews();

        List<ReviewResponse> result =
                reviewQueryService.getReviewsByJobId(
                        jobId,
                        "date",
                        "desc"
                );

        assertThat(result)
                .extracting(ReviewResponse::getReviewDate)
                .containsExactly(
                        LocalDateTime.of(2026, 11, 7, 10, 0),
                        LocalDateTime.of(2026, 11, 6, 10, 0),
                        LocalDateTime.of(2026, 11, 5, 10, 0)
                );
    }

    @Test
    void shouldPlaceNullRatingsAtTheEnd() {

        when(parseJobRepository.existsById(jobId))
                .thenReturn(true);

        Review reviewWithoutRating = createReview(
                4L,
                null,
                LocalDateTime.of(2026, 11, 8, 10, 0)
        );

        when(reviewParseJobRepository.findByParseJobId(jobId))
                .thenReturn(List.of(
                        createDiscovery(reviewWithoutRating),
                        createDiscovery(review1),
                        createDiscovery(review2)
                ));

        List<ReviewResponse> result =
                reviewQueryService.getReviewsByJobId(
                        jobId,
                        "rating",
                        "desc"
                );

        assertThat(result)
                .extracting(ReviewResponse::getRating)
                .containsExactly(5, 3, null);
    }

    @Test
    void shouldPlaceNullDatesAtTheEnd() {

        when(parseJobRepository.existsById(jobId))
                .thenReturn(true);

        Review reviewWithoutDate = createReview(
                4L,
                4,
                null
        );

        when(reviewParseJobRepository.findByParseJobId(jobId))
                .thenReturn(List.of(
                        createDiscovery(reviewWithoutDate),
                        createDiscovery(review1),
                        createDiscovery(review2)
                ));

        List<ReviewResponse> result =
                reviewQueryService.getReviewsByJobId(
                        jobId,
                        "date",
                        "desc"
                );

        assertThat(result)
                .extracting(ReviewResponse::getReviewDate)
                .containsExactly(
                        LocalDateTime.of(2026, 11, 7, 10, 0),
                        LocalDateTime.of(2026, 11, 5, 10, 0),
                        null
                );
    }

    @Test
    void shouldThrowExceptionWhenJobDoesNotExist() {

        when(parseJobRepository.existsById(99L))
                .thenReturn(false);

        assertThatThrownBy(() ->
                reviewQueryService.getReviewsByJobId(
                        99L,
                        "rating",
                        "desc"
                )
        )
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("не найдена");
    }

    @Test
    void shouldThrowExceptionForInvalidSortParameter() {

        assertThatThrownBy(() ->
                reviewQueryService.getReviewsByJobId(
                        jobId,
                        "author",
                        "asc"
                )
        )
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("rating, date");
    }

    @Test
    void shouldThrowExceptionForInvalidSortDirection() {

        assertThatThrownBy(() ->
                reviewQueryService.getReviewsByJobId(
                        jobId,
                        "rating",
                        "random"
                )
        )
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("asc или desc");
    }

    private void prepareStandardReviews() {

        when(parseJobRepository.existsById(jobId))
                .thenReturn(true);

        when(reviewParseJobRepository.findByParseJobId(jobId))
                .thenReturn(List.of(
                        createDiscovery(review1),
                        createDiscovery(review2),
                        createDiscovery(review3)
                ));
    }

    private Review createReview(
            Long id,
            Integer rating,
            LocalDateTime reviewDate
    ) {

        Review review = new Review();

        review.setExternalId("review-" + id);
        review.setProductId("1847566827");
        review.setSource("wildberries");
        review.setAuthor("Автор " + id);
        review.setRating(rating);
        review.setText("Текст отзыва " + id);
        review.setReviewDate(reviewDate);
        review.setCollectedAt(
                LocalDateTime.of(2026, 11, 8, 12, 0)
        );

        return review;
    }

    private ReviewParseJob createDiscovery(Review review) {

        ReviewParseJob discovery = new ReviewParseJob();
        discovery.setReview(review);

        return discovery;
    }
}
