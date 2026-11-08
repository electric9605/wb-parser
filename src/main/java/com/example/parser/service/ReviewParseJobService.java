package com.example.parser.service;

import com.example.parser.model.ParseJob;
import com.example.parser.model.Review;
import com.example.parser.model.ReviewParseJob;
import com.example.parser.repository.ParseJobRepository;
import com.example.parser.repository.ReviewParseJobRepository;
import com.example.parser.repository.ReviewRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReviewParseJobService {

    private final ReviewParseJobRepository reviewParseJobRepository;
    private final ReviewRepository reviewRepository;
    private final ParseJobRepository parseJobRepository;

    public ReviewParseJobService(
            ReviewParseJobRepository reviewParseJobRepository,
            ReviewRepository reviewRepository,
            ParseJobRepository parseJobRepository
    ) {
        this.reviewParseJobRepository = reviewParseJobRepository;
        this.reviewRepository = reviewRepository;
        this.parseJobRepository = parseJobRepository;
    }

    // Регистрирует факт обнаружения отзыва задачей парсинга
    @Transactional
    public boolean registerDiscovery(Long reviewId, Long parseJobId) {

        if (reviewId == null || parseJobId == null) {
            throw new IllegalArgumentException(
                    "ID отзыва и ID задачи не могут быть пустыми"
            );
        }

        // Проверяем, не зарегистрирована ли уже такая связь
        if (reviewParseJobRepository.existsByReviewIdAndParseJobId(
                reviewId,
                parseJobId
        )) {
            return false;
        }

        // Получаем ссылки на существующие записи в БД
        Review review = reviewRepository.getReferenceById(reviewId);
        ParseJob parseJob = parseJobRepository.getReferenceById(parseJobId);

        // Создаём связь между отзывом и задачей
        ReviewParseJob discovery = new ReviewParseJob();
        discovery.setReview(review);
        discovery.setParseJob(parseJob);

        reviewParseJobRepository.save(discovery);

        return true;
    }
}