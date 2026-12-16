
package com.example.parser.controller;

import com.example.parser.client.WildberriesCardClient;
import com.example.parser.concurrency.ParseJobExecutor;
import com.example.parser.dto.ParseJobResponse;
import com.example.parser.dto.ReviewResponse;
import com.example.parser.dto.WildberriesParseRequest;
import com.example.parser.model.ParseJob;
import com.example.parser.service.ParseJobService;
import com.example.parser.service.ReviewQueryService;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/parsing")
public class ParseController {

    private final ParseJobService parseJobService;
    private final ParseJobExecutor parseJobExecutor;
    private final ReviewQueryService reviewQueryService;
    private final WildberriesCardClient cardClient;

    public ParseController(
            ParseJobService parseJobService,
            ParseJobExecutor parseJobExecutor,
            ReviewQueryService reviewQueryService,
            WildberriesCardClient cardClient
    ) {
        this.parseJobService = parseJobService;
        this.parseJobExecutor = parseJobExecutor;
        this.reviewQueryService = reviewQueryService;
        this.cardClient = cardClient;
    }

    @PostMapping("/wildberries")
    public ResponseEntity<ParseJobResponse> parseWildberries(
            @Valid @RequestBody WildberriesParseRequest request
    ) {
        String productUrl = request.getProductUrl();

        // Артикул конкретного товара (nmId).
        String productId = cardClient.getNmId(productUrl);

        // Идентификатор группы товаров (imtId).
        String imtId = com.example.parser.monitoring.Stages.time("card", () -> cardClient.getImtId(productUrl));

        // Сохраняем оба идентификатора в задаче.
        ParseJob job = parseJobService.createWildberriesJob(
                productId,
                imtId,
                productUrl
        );

        parseJobExecutor.submit(job.getId());

        return ResponseEntity.accepted()
                .body(ParseJobResponse.from(job));
    }

    @GetMapping("/{jobId}")
    public ResponseEntity<ParseJobResponse> getJob(
            @PathVariable Long jobId
    ) {
        ParseJob job = parseJobService.getJobById(jobId);

        return ResponseEntity.ok(ParseJobResponse.from(job));
    }

    @GetMapping("/{jobId}/reviews")
    public ResponseEntity<List<ReviewResponse>> getReviews(
            @PathVariable Long jobId,
            @RequestParam(defaultValue = "date") String sortBy,
            @RequestParam(defaultValue = "desc") String direction
    ) {
        List<ReviewResponse> reviews =
                reviewQueryService.getReviewsByJobId(
                        jobId,
                        sortBy,
                        direction
                );

        return ResponseEntity.ok(reviews);
    }
}
