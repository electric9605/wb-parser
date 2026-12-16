package com.example.parser.monitoring;

import io.opentelemetry.api.GlobalOpenTelemetry;
import io.opentelemetry.api.trace.*;
import io.opentelemetry.context.Scope;
import org.slf4j.LoggerFactory;
import java.util.function.Supplier;

public final class Stages {
    private Stages() {}

    public static <T> T time(String name, Supplier<T> action) {
        long start = System.nanoTime();
        Span span = GlobalOpenTelemetry.getTracer("wb-parser").spanBuilder("parser." + name).startSpan();
        try (Scope ignored = span.makeCurrent()) {
            return action.get();
        } catch (RuntimeException ex) {
            span.recordException(ex).setStatus(StatusCode.ERROR);
            throw ex;
        } finally {
            LoggerFactory.getLogger(Stages.class).info("stage={} ms={} traceId={}",
                    name, (System.nanoTime() - start) / 1e6, span.getSpanContext().getTraceId());
            span.end();
        }
    }
}
