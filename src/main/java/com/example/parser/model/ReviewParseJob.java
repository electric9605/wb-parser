
package com.example.parser.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(
    name = "review_parse_jobs",
    indexes = @Index(name = "idx_job_review", columnList = "parse_job_id, review_id"),
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_review_parse_job",
            columnNames = {"review_id", "parse_job_id"}
        )
    }
)
public class ReviewParseJob {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "review_id", nullable = false)
    private Review review;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parse_job_id", nullable = false)
    private ParseJob parseJob;

    @Column(nullable = false)
    private LocalDateTime discoveredAt;

    public ReviewParseJob() {
    }

    @PrePersist
    protected void onCreate() {
        if (discoveredAt == null) {
            discoveredAt = LocalDateTime.now();
        }
    }

    public Long getId() {
        return id;
    }

    public Review getReview() {
        return review;
    }

    public void setReview(Review review) {
        this.review = review;
    }

    public ParseJob getParseJob() {
        return parseJob;
    }

    public void setParseJob(ParseJob parseJob) {
        this.parseJob = parseJob;
    }

    public LocalDateTime getDiscoveredAt() {
        return discoveredAt;
    }
}
