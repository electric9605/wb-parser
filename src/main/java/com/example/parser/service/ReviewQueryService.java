
package com.example.parser.service;

import com.example.parser.dto.ReviewResponse;
import com.example.parser.repository.ParseJobRepository;
import com.example.parser.repository.ReviewParseJobRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

@Service
public class ReviewQueryService {

    private final ReviewParseJobRepository reviewParseJobRepository;
    private final ParseJobRepository parseJobRepository;

    public ReviewQueryService(
            ReviewParseJobRepository reviewParseJobRepository,
            ParseJobRepository parseJobRepository
    ) {
        this.reviewParseJobRepository = reviewParseJobRepository;
        this.parseJobRepository = parseJobRepository;
    }

    @Transactional(readOnly = true)
    public List<ReviewResponse> getReviewsByJobId(
            Long jobId,
            String sortBy,
            String direction
    ) {

        if (jobId == null) {
            throw new IllegalArgumentException(
                    "ID задачи не может быть null"
            );
        }

        if (sortBy == null || (!sortBy.equals("rating")
                && !sortBy.equals("date"))) {
            throw new IllegalArgumentException(
                    "Допустимые параметры сортировки: rating, date"
            );
        }

        if (direction == null
                || (!direction.equalsIgnoreCase("asc")
                && !direction.equalsIgnoreCase("desc"))) {
            throw new IllegalArgumentException(
                    "Направление сортировки должно быть asc или desc"
            );
        }

        if (!parseJobRepository.existsById(jobId)) {
            throw new IllegalArgumentException(
                    "Задача с ID " + jobId + " не найдена"
            );
        }

        // Сначала загружаем JPA-сущности и преобразуем их в DTO
        // в обычном потоке, пока действует транзакция.
        List<ReviewResponse> reviews = reviewParseJobRepository
                .findByParseJobId(jobId)
                .stream()
                .map(discovery -> ReviewResponse.from(discovery.getReview()))
                .distinct()
                .toList();

        // Создаём компаратор с учётом направления сортировки.
        // null всегда остаётся в конце списка.
        Comparator<ReviewResponse> comparator;

        if ("rating".equals(sortBy)) {

            Comparator<Integer> ratingComparator =
                    "desc".equalsIgnoreCase(direction)
                            ? Comparator.reverseOrder()
                            : Comparator.naturalOrder();

            comparator = Comparator.comparing(
                    ReviewResponse::getRating,
                    Comparator.nullsLast(ratingComparator)
            );

        } else {

            Comparator<java.time.LocalDateTime> dateComparator =
                    "desc".equalsIgnoreCase(direction)
                            ? Comparator.reverseOrder()
                            : Comparator.naturalOrder();

            comparator = Comparator.comparing(
                    ReviewResponse::getReviewDate,
                    Comparator.nullsLast(dateComparator)
            );
        }

        // Параллельная сортировка DTO.
        // JPA-сущности в параллельные потоки не передаются.
        return reviews.parallelStream()
                .sorted(comparator)
                .toList();
    }
}
