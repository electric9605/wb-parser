
package com.example.parser.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;

@JsonIgnoreProperties(ignoreUnknown = true)
public class WildberriesFeedback {

    private String id;

    private Long nmId;

    private String text;

    private String pros;

    private String cons;

    private Integer productValuation;

    private String createdDate;

    private WildberriesUserDetails wbUserDetails;

    public WildberriesFeedback() {
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public Long getNmId() {
        return nmId;
    }

    public void setNmId(Long nmId) {
        this.nmId = nmId;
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

    public Integer getProductValuation() {
        return productValuation;
    }

    public void setProductValuation(Integer productValuation) {
        this.productValuation = productValuation;
    }

    public String getCreatedDate() {
        return createdDate;
    }

    public void setCreatedDate(String createdDate) {
        this.createdDate = createdDate;
    }

    public WildberriesUserDetails getWbUserDetails() {
        return wbUserDetails;
    }

    public void setWbUserDetails(WildberriesUserDetails wbUserDetails) {
        this.wbUserDetails = wbUserDetails;
    }
}
