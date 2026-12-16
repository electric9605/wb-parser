package com.example.parser.repository;

import com.example.parser.model.Review;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ReviewRepository extends JpaRepository<Review, Long> {

    java.util.List<Review> findBySourceAndProductIdAndExternalIdIn(
            String source, String productId, java.util.Collection<String> ids);

    Optional<Review> findBySourceAndProductIdAndExternalId(
            String source,
            String productId,
            String externalId
    );
}