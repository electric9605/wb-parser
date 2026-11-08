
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

    // Выполняет парсинг отзывов для одной задачи.
    public ParseJob parse(Long jobId) {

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

        parseJobService.startJob(jobId);

        int processedCount = 0;
        List<String> errors = new ArrayList<>();

        try {
            WildberriesResponse response =
                    wildberriesClient.getFeedbacks(imtId);

            if (response == null || response.getFeedbacks() == null) {
                throw new IllegalStateException(
                        "Wildberries вернул пустой или некорректный ответ"
                );
            }

            for (var feedback : response.getFeedbacks()) {

                try {
                    // Пропускаем некорректные отзывы.
                    if (feedback == null || feedback.getNmId() == null) {
                        continue;
                    }

                    // Сначала проверяем артикул исходного отзыва.
                    // Чужие отзывы не передаём в mapper.
                    if (!productId.equals(
                            String.valueOf(feedback.getNmId()))) {
                        continue;
                    }

                    // Преобразуем только отзыв нужного товара.
                    Review review = reviewMapper.toReview(feedback);

                    if (review == null) {
                        throw new IllegalStateException(
                                "Не удалось преобразовать отзыв"
                        );
                    }

                    Review savedReview =
                            reviewService.saveOrUpdate(review);

                    reviewParseJobService.registerDiscovery(
                            savedReview.getId(),
                            jobId
                    );

                    processedCount++;

                } catch (Exception exception) {

                    String feedbackId = feedback == null
                            ? "неизвестен"
                            : feedback.getId();

                    errors.add(
                            "Отзыв " + feedbackId + ": "
                                    + getErrorMessage(exception)
                    );
                }
            }

            if (errors.isEmpty()) {
                return parseJobService.completeJob(
                        jobId,
                        processedCount
                );
            }

            return parseJobService.partiallyCompleteJob(
                    jobId,
                    processedCount,
                    buildErrorMessage(errors)
            );

        } catch (Exception exception) {

            return parseJobService.failJob(
                    jobId,
                    getErrorMessage(exception)
            );
        }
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
