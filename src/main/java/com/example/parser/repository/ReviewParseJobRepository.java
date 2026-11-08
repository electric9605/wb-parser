package com.example.parser.repository;

import com.example.parser.model.ReviewParseJob;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ReviewParseJobRepository
        extends JpaRepository<ReviewParseJob, Long> {

    List<ReviewParseJob> findByParseJobId(Long parseJobId);

    List<ReviewParseJob> findByReviewId(Long reviewId);

    boolean existsByReviewIdAndParseJobId(Long reviewId, Long parseJobId);
}