package com.example.parser.repository;

import com.example.parser.model.ReviewParseJob;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ReviewParseJobRepository
        extends JpaRepository<ReviewParseJob, Long> {

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "review")
    List<ReviewParseJob> findByParseJobId(Long parseJobId);

    @org.springframework.data.jpa.repository.Query("select d from ReviewParseJob d where d.parseJob.id = :id")
    List<ReviewParseJob> lazyForBaseline(Long id);

    @org.springframework.data.jpa.repository.Query("select d.review.id from ReviewParseJob d where d.parseJob.id = :id and d.review.id in :ids")
    List<Long> linked(Long id, List<Long> ids);

    List<ReviewParseJob> findByReviewId(Long reviewId);

    boolean existsByReviewIdAndParseJobId(Long reviewId, Long parseJobId);
}