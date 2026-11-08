
package com.example.parser.service;

import com.example.parser.model.ParseJob;
import com.example.parser.model.ParseStatus;
import com.example.parser.repository.ParseJobRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class ParseJobService {

    private final ParseJobRepository parseJobRepository;

    public ParseJobService(ParseJobRepository parseJobRepository) {
        this.parseJobRepository = parseJobRepository;
    }

    @Transactional(readOnly = true)
    public ParseJob getJobById(Long jobId) {
        if (jobId == null) {
            throw new IllegalArgumentException(
                    "ID задачи не может быть null"
            );
        }

        return parseJobRepository.findById(jobId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Задача с ID " + jobId + " не найдена"
                ));
    }

    // Создаёт задачу парсинга одного товара.
    @Transactional
    public ParseJob createJob(String productId, String productUrl) {

        if (productId == null || productId.isBlank()) {
            throw new IllegalArgumentException(
                    "Product ID не может быть пустым"
            );
        }

        if (productUrl == null || productUrl.isBlank()) {
            throw new IllegalArgumentException(
                    "Product URL не может быть пустым"
            );
        }

        ParseJob job = new ParseJob();
        job.setProductId(productId);
        job.setProductUrl(productUrl);

        return parseJobRepository.save(job);
    }

    // Создаёт задачу парсинга конкретного товара Wildberries.
    @Transactional
    public ParseJob createWildberriesJob(
            String productId,
            String imtId,
            String productUrl
    ) {

        if (productId == null || productId.isBlank()) {
            throw new IllegalArgumentException(
                    "Product ID (nmId) не может быть пустым"
            );
        }

        if (imtId == null || imtId.isBlank()) {
            throw new IllegalArgumentException(
                    "imtId не может быть пустым"
            );
        }

        if (productUrl == null || productUrl.isBlank()) {
            throw new IllegalArgumentException(
                    "Product URL не может быть пустым"
            );
        }

        ParseJob job = new ParseJob();
        job.setProductId(productId);
        job.setSourceGroupId(imtId);
        job.setProductUrl(productUrl);

        return parseJobRepository.save(job);
    }

    // Переводит задачу в статус RUNNING.
    @Transactional
    public ParseJob startJob(Long jobId) {

        ParseJob job = getJob(jobId);

        if (job.getStatus() != ParseStatus.PENDING) {
            throw new IllegalStateException(
                    "Запустить можно только задачу со статусом PENDING"
            );
        }

        job.setStatus(ParseStatus.RUNNING);
        job.setStartedAt(LocalDateTime.now());

        return parseJobRepository.save(job);
    }

    // Завершает задачу успешно.
    @Transactional
    public ParseJob completeJob(Long jobId, int reviewsCount) {

        ParseJob job = getJob(jobId);
        checkRunningStatus(job);

        if (reviewsCount < 0) {
            throw new IllegalArgumentException(
                    "Количество отзывов не может быть отрицательным"
            );
        }

        job.setStatus(ParseStatus.COMPLETED);
        job.setReviewsCount(reviewsCount);
        job.setCompletedAt(LocalDateTime.now());

        return parseJobRepository.save(job);
    }

    // Завершает задачу с частичным результатом.
    @Transactional
    public ParseJob partiallyCompleteJob(
            Long jobId,
            int reviewsCount,
            String errorMessage
    ) {

        ParseJob job = getJob(jobId);
        checkRunningStatus(job);

        if (reviewsCount < 0) {
            throw new IllegalArgumentException(
                    "Количество отзывов не может быть отрицательным"
            );
        }

        job.setStatus(ParseStatus.PARTIALLY_COMPLETED);
        job.setReviewsCount(reviewsCount);
        job.setErrorMessage(errorMessage);
        job.setCompletedAt(LocalDateTime.now());

        return parseJobRepository.save(job);
    }

    // Завершает задачу с ошибкой.
    @Transactional
    public ParseJob failJob(Long jobId, String errorMessage) {

        ParseJob job = getJob(jobId);

        if (job.getStatus() != ParseStatus.PENDING
                && job.getStatus() != ParseStatus.RUNNING) {
            throw new IllegalStateException(
                    "Завершить с ошибкой можно только активную задачу"
            );
        }

        job.setStatus(ParseStatus.FAILED);
        job.setErrorMessage(errorMessage);
        job.setCompletedAt(LocalDateTime.now());

        return parseJobRepository.save(job);
    }

    // Получает задачу из БД.
    private ParseJob getJob(Long jobId) {
        return parseJobRepository.findById(jobId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Задача с ID " + jobId + " не найдена"
                ));
    }

    // Проверяет, что задача находится в процессе выполнения.
    private void checkRunningStatus(ParseJob job) {
        if (job.getStatus() != ParseStatus.RUNNING) {
            throw new IllegalStateException(
                    "Завершить можно только задачу со статусом RUNNING"
            );
        }
    }
}
