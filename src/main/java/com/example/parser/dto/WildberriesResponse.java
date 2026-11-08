
package com.example.parser.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public class WildberriesResponse {

    private List<WildberriesFeedback> feedbacks;

    public WildberriesResponse() {
    }

    public List<WildberriesFeedback> getFeedbacks() {
        return feedbacks;
    }

    public void setFeedbacks(List<WildberriesFeedback> feedbacks) {
        this.feedbacks = feedbacks;
    }
}
