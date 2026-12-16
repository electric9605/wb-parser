package com.example.parser.client;

import com.example.parser.config.WebClientConfig;
import com.sun.net.httpserver.HttpServer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.*;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.io.ByteArrayOutputStream;
import java.net.InetSocketAddress;
import java.util.zip.GZIPOutputStream;
import static org.junit.jupiter.api.Assertions.*;

class WildberriesClientTest {
    private HttpServer server;
    private String base;
    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();

    @BeforeEach void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            if (!path.equals("/ok/675419596")) {
                exchange.sendResponseHeaders(path.startsWith("/bad/") ? 400 : 503, -1);
                exchange.close();
                return;
            }
            var buf = new ByteArrayOutputStream();
            try (var gzip = new GZIPOutputStream(buf)) {
                gzip.write("{\"photos\":[],\"feedbacks\":[{\"nmId\":500443001}]}".getBytes());
            }
            exchange.getResponseHeaders().set("Content-Type","application/json");
            exchange.getResponseHeaders().set("Content-Encoding","gzip");
            exchange.sendResponseHeaders(200, buf.size());
            try (var out = exchange.getResponseBody()) { buf.writeTo(out); }
        });
        server.start();
        base = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach void stop() { server.stop(0); registry.close(); }

    private WildberriesClient client(String path, String fixture) {
        return new WildberriesClient(new WebClientConfig().webClient(), registry,
                fixture, base + path, base + "/ok");
    }

    private double switches() { return registry.counter("parser.feedbacks.fallback").count(); }

    @Test void gzip() {
        assertEquals(500443001L, client("/ok", "").getFeedbacks("675419596")
                .getFeedbacks().getFirst().getNmId());
        assertEquals(0, switches());
    }

    @Test void fallbackOn503() {
        assertEquals(1, client("/down", "").getFeedbacks("675419596").getFeedbacks().size());
        assertEquals(1, switches());
    }

    @Test void noRetryOn400() {
        assertThrows(WebClientResponseException.BadRequest.class,
                () -> client("/bad", "").getFeedbacks("675419596"));
        assertEquals(0, switches());
    }

    @Test void fixtureCannotFallBack() {
        assertThrows(WebClientResponseException.ServiceUnavailable.class,
                () -> client("/ok", base + "/down").getFeedbacks("675419596"));
        assertEquals(0, switches());
    }
}
