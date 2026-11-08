
package com.example.parser.parser;

import com.example.parser.client.WildberriesClient;
import com.example.parser.dto.WildberriesFeedback;
import com.example.parser.dto.WildberriesResponse;
import com.example.parser.model.ParseJob;
import com.example.parser.model.ParseStatus;
import com.example.parser.model.Review;
import com.example.parser.repository.ParseJobRepository;
import com.example.parser.service.ParseJobService;
import com.example.parser.service.ReviewParseJobService;
import com.example.parser.service.ReviewService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WildberriesReviewParserTest {

    private static final String PRODUCT_ID = "1847566827";
    private static final String OTHER_PRODUCT_ID = "1847566828";
    private static final String IMT_ID = "983442957";

    @Mock
    private WildberriesClient wildberriesClient;

    @Mock
    private WildberriesReviewMapper reviewMapper;

    @Mock
    private ReviewService reviewService;

    @Mock
    private ReviewParseJobService reviewParseJobService;

    @Mock
    private ParseJobService parseJobService;

    @Mock
    private ParseJobRepository parseJobRepository;

    @InjectMocks
    private WildberriesReviewParser parser;

    private ParseJob job;

    @BeforeEach
    void setUp() {
        job = new ParseJob();
        job.setProductId(PRODUCT_ID);
        job.setSourceGroupId(IMT_ID);
        job.setProductUrl(
                "https://www.wildberries.ru/catalog/1847566827/feedbacks"
        );

        when(parseJobRepository.findById(1L))
                .thenReturn(Optional.of(job));
    }

    // Успешная обработка отзывов.
    @Test
    void shouldCompleteJobWhenAllReviewsProcessed() {

        WildberriesFeedback feedback = createFeedback(
                "feedback-1",
                1847566827L
        );

        WildberriesResponse response = new WildberriesResponse();
        response.setFeedbacks(List.of(feedback));

        Review review = mock(Review.class);
        when(review.getId()).thenReturn(100L);

        ParseJob completedJob = new ParseJob();
        completedJob.setStatus(ParseStatus.COMPLETED);

        when(wildberriesClient.getFeedbacks(IMT_ID))
                .thenReturn(response);

        when(reviewMapper.toReview(feedback))
                .thenReturn(review);


        when(reviewService.saveOrUpdate(review))
                .thenReturn(review);

        when(parseJobService.completeJob(1L, 1))
                .thenReturn(completedJob);

        ParseJob result = parser.parse(1L);

        assertThat(result.getStatus()).isEqualTo(ParseStatus.COMPLETED);

        verify(parseJobService).startJob(1L);
        verify(reviewService).saveOrUpdate(review);
        verify(reviewParseJobService).registerDiscovery(100L, 1L);
        verify(parseJobService).completeJob(1L, 1);

        verify(parseJobService, never())
                .partiallyCompleteJob(any(), any(Integer.class), anyString());

        verify(parseJobService, never())
                .failJob(any(), anyString());
    }

    // Один отзыв обработан с ошибкой, другой успешно.
    @Test
    void shouldPartiallyCompleteJobWhenSomeReviewsFail() {

        WildberriesFeedback invalidFeedback = createFeedback(
                null,
                1847566827L
        );

        WildberriesFeedback validFeedback = createFeedback(
                "feedback-2",
                1847566827L
        );

        WildberriesResponse response = new WildberriesResponse();
        response.setFeedbacks(
                List.of(invalidFeedback, validFeedback)
        );

        Review review = mock(Review.class);
        when(review.getId()).thenReturn(200L);

        ParseJob partiallyCompletedJob = new ParseJob();
        partiallyCompletedJob.setStatus(ParseStatus.PARTIALLY_COMPLETED);

        when(wildberriesClient.getFeedbacks(IMT_ID))
                .thenReturn(response);

        when(reviewMapper.toReview(invalidFeedback))
                .thenThrow(new IllegalArgumentException(
                        "У отзыва отсутствует внешний ID"
                ));

        when(reviewMapper.toReview(validFeedback))
                .thenReturn(review);

        when(reviewService.saveOrUpdate(review))
                .thenReturn(review);

        when(parseJobService.partiallyCompleteJob(
                eq(1L),
                eq(1),
                anyString()
        )).thenReturn(partiallyCompletedJob);

        ParseJob result = parser.parse(1L);

        assertThat(result.getStatus())
                .isEqualTo(ParseStatus.PARTIALLY_COMPLETED);

        verify(reviewService, times(1))
                .saveOrUpdate(review);

        verify(reviewParseJobService)
                .registerDiscovery(200L, 1L);

        verify(parseJobService)
                .partiallyCompleteJob(eq(1L), eq(1), anyString());

        verify(parseJobService, never())
                .completeJob(any(), any(Integer.class));

        verify(parseJobService, never())
                .failJob(any(), anyString());
    }

    // Wildberries не отвечает.
    @Test
    void shouldFailJobWhenWildberriesRequestFails() {

        ParseJob failedJob = new ParseJob();
        failedJob.setStatus(ParseStatus.FAILED);

        when(wildberriesClient.getFeedbacks(IMT_ID))
                .thenThrow(new RuntimeException("WB недоступен"));

        when(parseJobService.failJob(1L, "WB недоступен"))
                .thenReturn(failedJob);

        ParseJob result = parser.parse(1L);

        assertThat(result.getStatus()).isEqualTo(ParseStatus.FAILED);

        verify(parseJobService).startJob(1L);
        verify(parseJobService).failJob(1L, "WB недоступен");

        verifyNoInteractions(reviewService);
        verifyNoInteractions(reviewParseJobService);
    }

    // Wildberries вернул пустой список отзывов.
    @Test
    void shouldCompleteJobWhenFeedbackListIsEmpty() {

        WildberriesResponse response = new WildberriesResponse();
        response.setFeedbacks(List.of());

        ParseJob completedJob = new ParseJob();
        completedJob.setStatus(ParseStatus.COMPLETED);

        when(wildberriesClient.getFeedbacks(IMT_ID))
                .thenReturn(response);

        when(parseJobService.completeJob(1L, 0))
                .thenReturn(completedJob);

        ParseJob result = parser.parse(1L);

        assertThat(result.getStatus()).isEqualTo(ParseStatus.COMPLETED);

        verify(parseJobService).completeJob(1L, 0);

        verifyNoInteractions(reviewService);
        verifyNoInteractions(reviewParseJobService);
    }

    // Отзывы соседних товаров из одной группы не должны сохраняться.
    @Test
    void shouldIgnoreReviewsOfOtherProducts() {

        WildberriesFeedback matchingFeedback = createFeedback(
                "feedback-1",
                1847566827L
        );

        WildberriesFeedback otherProductFeedback = createFeedback(
                "feedback-2",
                1847566828L
        );

        WildberriesResponse response = new WildberriesResponse();
        response.setFeedbacks(
                List.of(matchingFeedback, otherProductFeedback)
        );

        Review matchingReview = mock(Review.class);
        when(matchingReview.getId()).thenReturn(300L);

        ParseJob completedJob = new ParseJob();
        completedJob.setStatus(ParseStatus.COMPLETED);

        when(wildberriesClient.getFeedbacks(IMT_ID))
                .thenReturn(response);

        when(reviewMapper.toReview(matchingFeedback))
                .thenReturn(matchingReview);

        when(reviewService.saveOrUpdate(matchingReview))
                .thenReturn(matchingReview);

        when(parseJobService.completeJob(1L, 1))
                .thenReturn(completedJob);

        ParseJob result = parser.parse(1L);

        assertThat(result.getStatus()).isEqualTo(ParseStatus.COMPLETED);

        verify(reviewMapper).toReview(matchingFeedback);
        verify(reviewMapper, never()).toReview(otherProductFeedback);

        verify(reviewService, times(1))
                .saveOrUpdate(matchingReview);

        verify(reviewParseJobService)
                .registerDiscovery(300L, 1L);

        verify(parseJobService).completeJob(1L, 1);
    }

    private WildberriesFeedback createFeedback(
            String id,
            long productId
    ) {

        WildberriesFeedback feedback = new WildberriesFeedback();

        feedback.setId(id);
        feedback.setNmId(productId);
        feedback.setText("Тестовый отзыв");
        feedback.setPros("Плюсы");
        feedback.setCons("Минусы");
        feedback.setProductValuation(5);
        feedback.setCreatedDate("2026-11-03T13:33:44.326Z");

        return feedback;
    }
}
