
package com.example.parser.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@EntityListeners(com.example.parser.monitoring.ReviewInsertListener.class)
@Table(
    name = "reviews",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_review_source_product_external",
            columnNames = {"source", "product_id", "external_id"}
        )
    }
)
public class Review {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "external_id", nullable = false)
    private String externalId;

    @Column(name = "product_id", nullable = false)
    private String productId;

    @Column(nullable = false)
    private String source;

    private String author;

    private Integer rating;

    @Lob
    private String text;

    @Lob
    private String pros;

    @Lob
    private String cons;

    private LocalDateTime reviewDate;

    private String productUrl;

    @Column(nullable = false)
    private LocalDateTime collectedAt;

    // Конструктор без аргументов необходим JPA
    public Review() {
    }

    @PrePersist
    protected void onCreate() {
        if (collectedAt == null) {
            collectedAt = LocalDateTime.now();
        }
    }

    public Review retryCopy() {
        Review copy = new Review();
        copy.externalId = externalId;
        copy.source = source;
        copy.productId = productId;
        copy.author = author;
        copy.rating = rating;
        copy.text = text;
        copy.pros = pros;
        copy.cons = cons;
        copy.reviewDate = reviewDate;
        copy.productUrl = productUrl;
        return copy;
    }

    public Long getId() {
        return id;
    }

    public String getExternalId() {
        return externalId;
    }

    public void setExternalId(String externalId) {
        this.externalId = externalId;
    }

    public String getProductId() {
        return productId;
    }

    public void setProductId(String productId) {
        this.productId = productId;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public String getAuthor() {
        return author;
    }

    public void setAuthor(String author) {
        this.author = author;
    }

    public Integer getRating() {
        return rating;
    }

    public void setRating(Integer rating) {
        this.rating = rating;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public String getPros() {
        return pros;
    }

    public void setPros(String pros) {
        this.pros = pros;
    }

    public String getCons() {
        return cons;
    }

    public void setCons(String cons) {
        this.cons = cons;
    }

    public LocalDateTime getReviewDate() {
        return reviewDate;
    }

    public void setReviewDate(LocalDateTime reviewDate) {
        this.reviewDate = reviewDate;
    }

    public String getProductUrl() {
        return productUrl;
    }

    public void setProductUrl(String productUrl) {
        this.productUrl = productUrl;
    }

    public LocalDateTime getCollectedAt() {
        return collectedAt;
    }

    public void setCollectedAt(LocalDateTime collectedAt) {
        this.collectedAt = collectedAt;
    }
}
