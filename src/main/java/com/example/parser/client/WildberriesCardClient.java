
package com.example.parser.client;

import tools.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.time.Duration;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class WildberriesCardClient {

    private static final int FIRST_BASKET = 1;
    private static final int LAST_BASKET = 60;
    private static final int MAX_CONCURRENT_REQUESTS = 10;

    private static final Pattern PRODUCT_ID_PATTERN =
            Pattern.compile("/catalog/(\\d+)(?:/|$)");

    private final WebClient webClient;

    public WildberriesCardClient(WebClient webClient) {
        this.webClient = webClient;
    }

    public String getNmId(String productUrl) {
        return extractNmId(productUrl);
    }

    @org.springframework.beans.factory.annotation.Value("${parser.fixture:}")
    private String fixture = "";

    public String getImtId(String productUrl) {

        String nmId = extractNmId(productUrl);
        if (!fixture.isEmpty()) return nmId;

        long productId = Long.parseLong(nmId);

        long vol = productId / 100_000;
        long part = productId / 1_000;

        JsonNode card = Flux.range(
                        FIRST_BASKET,
                        LAST_BASKET - FIRST_BASKET + 1
                )
                .flatMap(
                        basket -> getCard(basket, vol, part, nmId),
                        MAX_CONCURRENT_REQUESTS
                )
                .filter(response ->
                        response.hasNonNull("nm_id")
                                && nmId.equals(response.path("nm_id").asText())
                                && response.hasNonNull("imt_id")
                )
                .next()
                .timeout(Duration.ofSeconds(25))
                .block();

        if (card == null) {
            throw new IllegalStateException(
                    "Не удалось найти карточку Wildberries для артикула "
                            + nmId
            );
        }

        String imtId = card.path("imt_id").asText();

        if (imtId.isBlank()) {
            throw new IllegalStateException(
                    "Wildberries не вернул imtId для артикула " + nmId
            );
        }

        return imtId;
    }

    private Mono<JsonNode> getCard(
            int basket,
            long vol,
            long part,
            String nmId
    ) {
        String basketNumber = String.format(
                Locale.ROOT,
                "%02d",
                basket
        );

        String url = "https://basket-" + basketNumber
                + ".wbbasket.ru/vol" + vol
                + "/part" + part
                + "/" + nmId
                + "/info/ru/card.json";

        return webClient.get()
                .uri(url)
                .exchangeToMono(response -> {
                    if (response.statusCode().is2xxSuccessful()) {
                        return response.bodyToMono(JsonNode.class);
                    }

                    return Mono.empty();
                })
                .onErrorResume(exception -> Mono.empty());
    }

    private String extractNmId(String productUrl) {

        if (productUrl == null || productUrl.isBlank()) {
            throw new IllegalArgumentException(
                    "URL товара не может быть пустым"
            );
        }

        URI uri;

        try {
            uri = URI.create(productUrl.trim());
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(
                    "Некорректная ссылка на товар Wildberries"
            );
        }

        String host = uri.getHost();

        if (host == null) {
            throw new IllegalArgumentException(
                    "В ссылке отсутствует адрес сайта"
            );
        }

        host = host.toLowerCase(Locale.ROOT);

        if (!host.equals("wildberries.ru")
                && !host.endsWith(".wildberries.ru")) {
            throw new IllegalArgumentException(
                    "Поддерживаются только ссылки Wildberries"
            );
        }

        Matcher matcher = PRODUCT_ID_PATTERN.matcher(uri.getPath());

        if (!matcher.find()) {
            throw new IllegalArgumentException(
                    "Не удалось определить артикул товара в ссылке"
            );
        }

        return matcher.group(1);
    }
}
