
package com.example.parser.dto;

import jakarta.validation.constraints.NotBlank;

public class WildberriesParseRequest {

    @NotBlank(message = "URL товара не может быть пустым")
    private String productUrl;

    public WildberriesParseRequest() {
    }

    public String getProductUrl() {
        return productUrl;
    }

    public void setProductUrl(String productUrl) {
        this.productUrl = productUrl;
    }
}
