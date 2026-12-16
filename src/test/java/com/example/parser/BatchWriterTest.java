package com.example.parser;

import com.example.parser.model.Review;
import com.example.parser.repository.*;
import com.example.parser.service.*;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:batchtest")
class BatchWriterTest {
    @Autowired BatchWriter writer;
    @Autowired ParseJobService jobs;
    @Autowired ReviewRepository reviews;
    @Autowired ReviewParseJobRepository links;
    @Autowired MeterRegistry meters;
    @Autowired TransactionTemplate tx;

    private Review row(String key, int rating) {
        Review r = new Review();
        r.setProductId("123");
        r.setSource("wildberries");
        r.setExternalId(key);
        r.setRating(rating);
        return r;
    }

    private Long job() {
        var j = jobs.createWildberriesJob("123", "456", "https://www.wildberries.ru/catalog/123/detail.aspx");
        jobs.startJob(j.getId());
        return j.getId();
    }

    @Test void repeatUpdatesWithoutCountingNewInserts() {
        var counter = meters.counter("parser.reviews.inserted");
        double initial = counter.count();
        var id = job();
        writer.write(id, List.of(row("same", 1), row("same", 2)));
        writer.write(id, List.of(row("same", 5)));
        writer.write(job(), List.of(row("same", 5)));
        assertThat(counter.count()).isEqualTo(initial + 1);
        assertThat(links.findByParseJobId(id)).hasSize(1);
        var saved = reviews.findBySourceAndProductIdAndExternalId("wildberries", "123", "same").orElseThrow();
        assertThat(saved.getRating()).isEqualTo(5);
        assertThat(links.findByReviewId(saved.getId())).hasSize(2);
    }

    @Test void rollbackDoesNotIncrementCounter() {
        var counter = meters.counter("parser.reviews.inserted");
        double initial = counter.count();
        var id = job();
        tx.executeWithoutResult(status -> {
            writer.write(id, List.of(row("rollback", 3)));
            status.setRollbackOnly();
        });
        assertThat(counter.count()).isEqualTo(initial);
        assertThat(links.findByParseJobId(id)).isEmpty();
        assertThat(reviews.findBySourceAndProductIdAndExternalId("wildberries", "123", "rollback")).isEmpty();
    }
}
