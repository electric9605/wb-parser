
package com.example.parser.parser;

import com.example.parser.client.WildberriesClient;
import com.example.parser.dto.WildberriesResponse;
import com.example.parser.model.ParseJob;
import com.example.parser.model.Review;
import com.example.parser.repository.ParseJobRepository;
import com.example.parser.service.ParseJobService;
import com.example.parser.service.ReviewParseJobService;
import com.example.parser.service.ReviewService;
import org.springframework.stereotype.Service;

import com.example.parser.service.BatchWriter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.opentelemetry.api.trace.*;
import static com.example.parser.monitoring.Stages.time;
import java.util.ArrayList;
import java.util.List;

@Service
public class WildberriesReviewParser {

    private final WildberriesClient wildberriesClient;
    private final WildberriesReviewMapper reviewMapper;
    private final ReviewService reviewService;
    private final ReviewParseJobService reviewParseJobService;
    private final ParseJobService parseJobService;
    private final ParseJobRepository parseJobRepository;

    public WildberriesReviewParser(
            WildberriesClient wildberriesClient,
            WildberriesReviewMapper reviewMapper,
            ReviewService reviewService,
            ReviewParseJobService reviewParseJobService,
            ParseJobService parseJobService,
            ParseJobRepository parseJobRepository
    ) {
        this.wildberriesClient = wildberriesClient;
        this.reviewMapper = reviewMapper;
        this.reviewService = reviewService;
        this.reviewParseJobService = reviewParseJobService;
        this.parseJobService = parseJobService;
        this.parseJobRepository = parseJobRepository;
    }

    private MeterRegistry meters = new SimpleMeterRegistry();
    private BatchWriter writer;
    private boolean baseline = true;

    @org.springframework.beans.factory.annotation.Autowired
    void configure(MeterRegistry meters, BatchWriter writer,
                   @org.springframework.beans.factory.annotation.Value("${parser.baseline:false}") boolean baseline) {
        this.meters = meters;
        this.writer = writer;
        this.baseline = baseline;
    }

    public ParseJob parse(Long jobId) {
        return time("job", () -> {
            long start = System.nanoTime();
            String outcome = "FAILED";
            try {
                ParseJob result = execute(jobId);
                outcome = result.getStatus().name();
                return result;
            } finally {
                Span.current().setAttribute("parser.outcome", outcome);
                if (outcome.equals("FAILED")) Span.current().setStatus(StatusCode.ERROR);
                meters.counter("parser.jobs", "outcome", outcome).increment();
                meters.timer("parser.duration", "outcome", outcome)
                        .record(System.nanoTime() - start, java.util.concurrent.TimeUnit.NANOSECONDS);
            }
        });
    }

    private ParseJob execute(Long jobId) {
        if (jobId == null) {
            throw new IllegalArgumentException(
                    "ID задачи не может быть null"
            );
        }

        ParseJob job = parseJobRepository.findById(jobId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Задача с ID " + jobId + " не найдена"
                ));

        String imtId = job.getSourceGroupId();
        String productId = job.getProductId();

        if (imtId == null || imtId.isBlank()) {
            throw new IllegalArgumentException(
                    "У задачи отсутствует ID группы товаров Wildberries"
            );
        }

        if (productId == null || productId.isBlank()) {
            throw new IllegalArgumentException(
                    "У задачи отсутствует артикул товара Wildberries"
            );
        }

        time("start", () -> parseJobService.startJob(jobId));


        List<String> errors = new ArrayList<>();

        try {
            WildberriesResponse response =
                    time("fetch", () -> wildberriesClient.getFeedbacks(imtId));

            if (response == null || response.getFeedbacks() == null) {
                throw new IllegalStateException(
                        "Wildberries вернул пустой или некорректный ответ"
                );
            }

            var rows = time("map", () -> {
                List<Review> mapped = new ArrayList<>();
                long target = Long.parseLong(productId);
                for (var feedback : response.getFeedbacks()) {
                    if (feedback == null || feedback.getNmId() == null) continue;
                    if (baseline ? !productId.equals(String.valueOf(feedback.getNmId()))
                            : target != feedback.getNmId()) continue;
                    try {
                        Review row = reviewMapper.toReview(feedback);
                        if (row == null) throw new IllegalStateException("Не удалось преобразовать отзыв");
                        mapped.add(row);
                    } catch (Exception ex) {
                        errors.add("Отзыв " + feedback.getId() + ": " + getErrorMessage(ex));
                    }
                }
                return mapped;
            });
            int count = time("persist", () -> persist(rows, jobId, errors));
            return time("finish", () -> errors.isEmpty()
                    ? parseJobService.completeJob(jobId, count)
                    : parseJobService.partiallyCompleteJob(jobId, count, buildErrorMessage(errors)));
        } catch (Exception exception) {

            return parseJobService.failJob(
                    jobId,
                    getErrorMessage(exception)
            );
        }
    }

    private int persist(List<Review> rows, Long jobId, List<String> errors) {
        int count = 0;
        for (int i = 0; i < rows.size(); i += 128) {
            var batch = rows.subList(i, Math.min(i + 128, rows.size()));
            if (!baseline) {
                try {
                    writer.write(jobId, batch);
                    count += batch.size();
                    continue;
                } catch (RuntimeException conflict) {
                    meters.counter("parser.batch.fallback").increment();
                    org.slf4j.LoggerFactory.getLogger(getClass()).warn("Retry batch job={}", jobId, conflict);
                }
            }
            for (var row : batch) {
                try {
                    if (!baseline && row.getId() != null) row = row.retryCopy();
                    var saved = reviewService.saveOrUpdate(row);
                    reviewParseJobService.registerDiscovery(saved.getId(), jobId);
                    count++;
                } catch (Exception ex) {
                    errors.add("Отзыв " + row.getExternalId() + ": " + getErrorMessage(ex));
                }
            }
        }
        return count;
    }

    private String getErrorMessage(Exception exception) {

        String message = exception.getMessage();

        if (message == null || message.isBlank()) {
            return exception.getClass().getSimpleName();
        }

        return message;
    }

    private String buildErrorMessage(List<String> errors) {

        String message = String.join("; ", errors);

        if (message.length() > 2000) {
            return message.substring(0, 2000);
        }

        return message;
    }
}
