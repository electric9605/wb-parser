package com.example.parser.client;

import com.example.parser.dto.WildberriesResponse;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.netty.channel.ChannelOption;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.*;
import reactor.core.publisher.Mono;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;
import java.util.concurrent.TimeoutException;

@Component
public class WildberriesClient {
    private final WebClient client;
    private final String fixture;
    private final String primary;
    private final String backup;
    private final Counter fallbacks;

    public WildberriesClient(WebClient webClient, MeterRegistry registry,
            @Value("${parser.fixture:}") String fixture,
            @Value("${parser.feedbacks.primary:https://feedbacks2.wb.ru/feedbacks/v1}") String primary,
            @Value("${parser.feedbacks.backup:https://feedbacks1.wb.ru/feedbacks/v1}") String backup) {
        this.fixture = fixture;
        this.primary = primary;
        this.backup = backup;
        this.fallbacks = registry.counter("parser.feedbacks.fallback");
        var http = HttpClient.create().compress(true)
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 5000)
                .responseTimeout(Duration.ofSeconds(15));
        this.client = webClient.mutate()
                .clientConnector(new ReactorClientHttpConnector(http)).build();
    }

    public WildberriesResponse getFeedbacks(String imtId) {
        if (imtId == null || imtId.isBlank()) {
            throw new IllegalArgumentException("imtId не может быть пустым");
        }
        // Нагрузочный стенд никогда не переключается на внешний API.
        if (!fixture.isBlank()) return fetch(fixture, imtId).block();

        return fetch(primary, imtId)
                .onErrorResume(this::retryable, error -> {
                    fallbacks.increment();
                    return fetch(backup, imtId);
                }).block();
    }

    private boolean retryable(Throwable error) {
        return error instanceof WebClientRequestException
                || error instanceof TimeoutException
                || (error instanceof WebClientResponseException response
                    && response.getStatusCode().is5xxServerError());
    }

    private Mono<WildberriesResponse> fetch(String base, String id) {
        return client.get().uri(base + "/{id}", id).retrieve()
                .bodyToMono(WildberriesResponse.class)
                .filter(body -> body.getFeedbacks() != null)
                .switchIfEmpty(Mono.error(new IllegalStateException("В ответе WB нет массива feedbacks")))
                .timeout(Duration.ofSeconds(25));
    }
}
