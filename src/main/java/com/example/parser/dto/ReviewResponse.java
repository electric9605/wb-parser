package com.example.parser.dto;

import com.example.parser.model.Review;

import java.time.LocalDateTime;

public class ReviewResponse {

    private Long id;
    private String externalId;
    private String productId;
    private String source;
    private String author;
    private Integer rating;
    private String text;
    private String pros;
    private String cons;
    private LocalDateTime reviewDate;
    private String productUrl;
    private LocalDateTime collectedAt;

    public ReviewResponse() {
    }

    public static ReviewResponse from(Review review) {

        ReviewResponse response = new ReviewResponse();

        response.setId(review.getId());
        response.setExternalId(review.getExternalId());
        response.setProductId(review.getProductId());
        response.setSource(review.getSource());
        response.setAuthor(review.getAuthor());
        response.setRating(review.getRating());
        response.setText(review.getText());
        response.setPros(review.getPros());
        response.setCons(review.getCons());
        response.setReviewDate(review.getReviewDate());
        response.setProductUrl(review.getProductUrl());
        response.setCollectedAt(review.getCollectedAt());

        return response;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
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