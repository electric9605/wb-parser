package com.example.parser;

import com.example.parser.model.Review;
import com.example.parser.repository.ParseJobRepository;
import com.example.parser.repository.ReviewParseJobRepository;
import com.example.parser.repository.ReviewRepository;
import com.example.parser.service.ParseJobService;
import com.example.parser.service.ReviewParseJobService;
import com.example.parser.service.ReviewService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class ReviewParseJobServiceTest {

    @Autowired
    private ReviewParseJobService reviewParseJobService;

    @Autowired
    private ReviewService reviewService;

    @Autowired
    private ParseJobService parseJobService;

    @Autowired
    private ReviewParseJobRepository reviewParseJobRepository;

    @Autowired
    private ReviewRepository reviewRepository;

    @Autowired
    private ParseJobRepository parseJobRepository;

    @BeforeEach
    void setUp() {
        reviewParseJobRepository.deleteAll();
        reviewRepository.deleteAll();
        parseJobRepository.deleteAll();
    }

    @Test
    void shouldRegisterDiscovery() {
        Review review = createTestReview();
        var job = createTestJob();

        boolean result = reviewParseJobService.registerDiscovery(
                review.getId(),
                job.getId()
        );

        assertThat(result).isTrue();
        assertThat(reviewParseJobRepository.count()).isEqualTo(1);
    }

    @Test
    void shouldNotRegisterDuplicateDiscovery() {
        Review review = createTestReview();
        var job = createTestJob();

        reviewParseJobService.registerDiscovery(
                review.getId(),
                job.getId()
        );

        boolean secondResult = reviewParseJobService.registerDiscovery(
                review.getId(),
                job.getId()
        );

        assertThat(secondResult).isFalse();
        assertThat(reviewParseJobRepository.count()).isEqualTo(1);
    }

    @Test
    void shouldRegisterSameReviewForDifferentJobs() {
        Review review = createTestReview();

        var firstJob = createTestJob();
        var secondJob = createTestJob();

        boolean firstResult = reviewParseJobService.registerDiscovery(
                review.getId(),
                firstJob.getId()
        );

        boolean secondResult = reviewParseJobService.registerDiscovery(
                review.getId(),
                secondJob.getId()
        );

        assertThat(firstResult).isTrue();
        assertThat(secondResult).isTrue();
        assertThat(reviewParseJobRepository.count()).isEqualTo(2);
    }

    private Review createTestReview() {
        Review review = new Review();

        review.setExternalId("review-001");
        review.setProductId("product-001");
        review.setSource("WILDBERRIES");
        review.setAuthor("Тестовый автор");
        review.setRating(5);
        review.setText("Тестовый отзыв");

        return reviewService.saveOrUpdate(review);
    }

    private com.example.parser.model.ParseJob createTestJob() {
        return parseJobService.createJob(
                "product-001",
                "https://www.wildberries.ru/catalog/12345/detail.aspx"
        );
    }
}