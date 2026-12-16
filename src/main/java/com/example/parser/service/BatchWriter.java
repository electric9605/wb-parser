package com.example.parser.service;

import com.example.parser.model.*;
import com.example.parser.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@Service
public class BatchWriter {
    private final ReviewRepository reviews;
    private final ReviewParseJobRepository links;
    private final ParseJobRepository jobs;

    public BatchWriter(ReviewRepository reviews, ReviewParseJobRepository links, ParseJobRepository jobs) {
        this.reviews = reviews;
        this.links = links;
        this.jobs = jobs;
    }

    // В одном пакете только один источник и артикул. Транзакция заканчивается
    // до возврата в парсер. При конфликте повторяем запись по одной строке.
    @Transactional
    public void write(Long jobId, List<Review> batch) {
        if (batch.isEmpty()) return;
        var first = batch.getFirst();
        var incoming = new LinkedHashMap<String, Review>();
        for (Review row : batch) incoming.put(row.getExternalId(), row);
        var existing = reviews.findBySourceAndProductIdAndExternalIdIn(
                first.getSource(), first.getProductId(), incoming.keySet());
        var known = new HashSet<Long>();
        if (!existing.isEmpty()) {
            known.addAll(links.linked(jobId, existing.stream().map(Review::getId).toList()));
        }
        for (var row : existing) {
            ReviewService.updateReview(row, incoming.get(row.getExternalId()));
            incoming.put(row.getExternalId(), row);
        }
        var job = jobs.getReferenceById(jobId);
        for (Review row : incoming.values()) {
            if (row.getId() == null) reviews.save(row);
            if (known.contains(row.getId())) continue;
            var link = new ReviewParseJob();
            link.setParseJob(job);
            link.setReview(row);
            links.save(link);
        }
    }
}
