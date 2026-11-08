
package com.example.parser.client;

import com.example.parser.dto.WildberriesResponse;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

@Component
public class WildberriesClient {

    private static final String API_URL =
            "https://feedbacks1.wb.ru/feedbacks/v1";

    private final WebClient webClient;

    public WildberriesClient(WebClient webClient) {
        this.webClient = webClient;
    }

    public WildberriesResponse getFeedbacks(String imtId) {

        if (imtId == null || imtId.isBlank()) {
            throw new IllegalArgumentException(
                    "imtId не может быть пустым"
            );
        }

        return webClient.get()
                .uri(API_URL + "/" + imtId)
                .retrieve()
                .onStatus(
                        HttpStatusCode::isError,
                        response -> response.createException()
                )
                .bodyToMono(WildberriesResponse.class)
                .block();
    }
}
