package com.example.parser.monitoring;

import com.example.parser.model.Review;
import io.micrometer.core.instrument.*;
import jakarta.persistence.PostPersist;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.*;

@Component
public class ReviewInsertListener {
    private final Counter inserted;

    public ReviewInsertListener(MeterRegistry registry) {
        inserted = registry.counter("parser.reviews.inserted");
    }

    @PostPersist
    public void onInsert(Review row) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() { inserted.increment(); }
        });
    }
}
