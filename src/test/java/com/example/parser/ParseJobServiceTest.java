
package com.example.parser;

import com.example.parser.model.ParseJob;
import com.example.parser.model.ParseStatus;
import com.example.parser.repository.ParseJobRepository;
import com.example.parser.repository.ReviewParseJobRepository;
import com.example.parser.service.ParseJobService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class ParseJobServiceTest {

    @Autowired
    private ParseJobService parseJobService;

    @Autowired
    private ParseJobRepository parseJobRepository;

    @Autowired
    private ReviewParseJobRepository reviewParseJobRepository;

    @BeforeEach
    void setUp() {
        reviewParseJobRepository.deleteAll();
        parseJobRepository.deleteAll();
    }

    @Test
    void shouldCreateJobWithPendingStatus() {

        ParseJob job = parseJobService.createJob(
                "12345",
                "https://www.wildberries.ru/catalog/12345/detail.aspx"
        );

        assertThat(job.getId()).isNotNull();
        assertThat(job.getStatus()).isEqualTo(ParseStatus.PENDING);
        assertThat(job.getCreatedAt()).isNotNull();
        assertThat(job.getReviewsCount()).isZero();
    }

    @Test
    void shouldCreateWildberriesJobWithProductIdAndSourceGroupId() {

        String productId = "1847566827";
        String imtId = "983442957";
        String productUrl =
                "https://www.wildberries.ru/catalog/1847566827/feedbacks?imtId=983442957";

        ParseJob job = parseJobService.createWildberriesJob(
                productId,
                imtId,
                productUrl
        );

        assertThat(job.getId()).isNotNull();
        assertThat(job.getStatus()).isEqualTo(ParseStatus.PENDING);
        assertThat(job.getProductId()).isEqualTo(productId);
        assertThat(job.getSourceGroupId()).isEqualTo(imtId);
        assertThat(job.getProductUrl()).isEqualTo(productUrl);
        assertThat(job.getCreatedAt()).isNotNull();

        ParseJob savedJob = parseJobRepository.findById(job.getId())
                .orElseThrow();

        assertThat(savedJob.getProductId()).isEqualTo(productId);
        assertThat(savedJob.getSourceGroupId()).isEqualTo(imtId);
        assertThat(savedJob.getProductUrl()).isEqualTo(productUrl);
    }

    @Test
    void shouldNotCreateWildberriesJobWithoutProductId() {

        assertThatThrownBy(() ->
                parseJobService.createWildberriesJob(
                        "",
                        "983442957",
                        "https://www.wildberries.ru/catalog/12345/feedbacks"
                )
        )
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Product ID");
    }

    @Test
    void shouldNotCreateWildberriesJobWithoutImtId() {

        assertThatThrownBy(() ->
                parseJobService.createWildberriesJob(
                        "12345",
                        "",
                        "https://www.wildberries.ru/catalog/12345/feedbacks"
                )
        )
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("imtId");
    }

    @Test
    void shouldNotCreateWildberriesJobWithoutProductUrl() {

        assertThatThrownBy(() ->
                parseJobService.createWildberriesJob(
                        "12345",
                        "983442957",
                        ""
                )
        )
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Product URL");
    }

    @Test
    void shouldStartAndCompleteJob() {

        ParseJob job = createTestJob();

        ParseJob startedJob = parseJobService.startJob(job.getId());

        assertThat(startedJob.getStatus()).isEqualTo(ParseStatus.RUNNING);
        assertThat(startedJob.getStartedAt()).isNotNull();

        ParseJob completedJob = parseJobService.completeJob(
                job.getId(),
                25
        );

        assertThat(completedJob.getStatus()).isEqualTo(ParseStatus.COMPLETED);
        assertThat(completedJob.getReviewsCount()).isEqualTo(25);
        assertThat(completedJob.getCompletedAt()).isNotNull();
    }

    @Test
    void shouldPartiallyCompleteJob() {

        ParseJob job = createTestJob();

        parseJobService.startJob(job.getId());

        ParseJob result = parseJobService.partiallyCompleteJob(
                job.getId(),
                10,
                "Не удалось получить часть отзывов"
        );

        assertThat(result.getStatus())
                .isEqualTo(ParseStatus.PARTIALLY_COMPLETED);
        assertThat(result.getReviewsCount()).isEqualTo(10);
        assertThat(result.getErrorMessage())
                .isEqualTo("Не удалось получить часть отзывов");
        assertThat(result.getCompletedAt()).isNotNull();
    }

    @Test
    void shouldFailJob() {

        ParseJob job = createTestJob();

        ParseJob result = parseJobService.failJob(
                job.getId(),
                "Ошибка при запуске парсера"
        );

        assertThat(result.getStatus()).isEqualTo(ParseStatus.FAILED);
        assertThat(result.getErrorMessage())
                .isEqualTo("Ошибка при запуске парсера");
        assertThat(result.getCompletedAt()).isNotNull();
    }

    @Test
    void shouldNotCompleteJobBeforeStarting() {

        ParseJob job = createTestJob();

        assertThatThrownBy(() ->
                parseJobService.completeJob(job.getId(), 10)
        )
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("RUNNING");

        ParseJob unchangedJob = parseJobRepository.findById(job.getId())
                .orElseThrow();

        assertThat(unchangedJob.getStatus()).isEqualTo(ParseStatus.PENDING);
    }

    private ParseJob createTestJob() {
        return parseJobService.createJob(
                "12345",
                "https://www.wildberries.ru/catalog/12345/detail.aspx"
        );
    }
}
