
package com.example.parser.controller;

import com.example.parser.client.WildberriesCardClient;
import com.example.parser.concurrency.ParseJobExecutor;
import com.example.parser.dto.ReviewResponse;
import com.example.parser.model.ParseJob;
import com.example.parser.model.ParseStatus;
import com.example.parser.service.ParseJobService;
import com.example.parser.service.ReviewQueryService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ParseControllerTest {

    private MockMvc mockMvc;

    private ParseJobService parseJobService;
    private ParseJobExecutor parseJobExecutor;
    private ReviewQueryService reviewQueryService;
    private WildberriesCardClient cardClient;

    @BeforeEach
    void setUp() {

        parseJobService = mock(ParseJobService.class);
        parseJobExecutor = mock(ParseJobExecutor.class);
        reviewQueryService = mock(ReviewQueryService.class);
        cardClient = mock(WildberriesCardClient.class);

        ParseController controller = new ParseController(
                parseJobService,
                parseJobExecutor,
                reviewQueryService,
                cardClient
        );

        LocalValidatorFactoryBean validator =
                new LocalValidatorFactoryBean();

        validator.afterPropertiesSet();

        mockMvc = MockMvcBuilders
                .standaloneSetup(controller)
                .setValidator(validator)
                .build();
    }

    @Test
    void shouldAcceptJobWhenRequestIsValid() throws Exception {

        String productUrl =
                "https://www.wildberries.ru/catalog/207235866/detail.aspx";

        String productId = "207235866";
        String imtId = "26202806";

        ParseJob createdJob = mock(ParseJob.class);

        when(cardClient.getNmId(productUrl))
                .thenReturn(productId);

        when(cardClient.getImtId(productUrl))
                .thenReturn(imtId);

        when(createdJob.getId()).thenReturn(1L);
        when(createdJob.getStatus()).thenReturn(ParseStatus.PENDING);
        when(createdJob.getReviewsCount()).thenReturn(0);
        when(createdJob.getCreatedAt())
                .thenReturn(LocalDateTime.of(2026, 11, 8, 12, 0));

        when(parseJobService.createWildberriesJob(
                productId,
                imtId,
                productUrl
        )).thenReturn(createdJob);

        mockMvc.perform(post("/api/parsing/wildberries")
                        .contentType("application/json")
                        .content("""
                                {
                                    "productUrl": "https://www.wildberries.ru/catalog/207235866/detail.aspx"
                                }
                                """))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.reviewsCount").value(0));

        verify(cardClient).getNmId(productUrl);
        verify(cardClient).getImtId(productUrl);

        verify(parseJobService).createWildberriesJob(
                productId,
                imtId,
                productUrl
        );

        verify(parseJobExecutor).submit(1L);
    }

    @Test
    void shouldReturnBadRequestWhenProductUrlIsEmpty() throws Exception {

        mockMvc.perform(post("/api/parsing/wildberries")
                        .contentType("application/json")
                        .content("""
                                {
                                    "productUrl": ""
                                }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(
                parseJobService,
                parseJobExecutor,
                reviewQueryService,
                cardClient
        );
    }

    @Test
    void shouldReturnJobById() throws Exception {

        ParseJob job = mock(ParseJob.class);

        when(job.getId()).thenReturn(1L);
        when(job.getStatus()).thenReturn(ParseStatus.COMPLETED);
        when(job.getReviewsCount()).thenReturn(36);
        when(job.getCreatedAt())
                .thenReturn(LocalDateTime.of(2026, 11, 8, 12, 0));
        when(job.getCompletedAt())
                .thenReturn(LocalDateTime.of(2026, 11, 8, 12, 0, 5));

        when(parseJobService.getJobById(1L)).thenReturn(job);

        mockMvc.perform(get("/api/parsing/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.reviewsCount").value(36));

        verify(parseJobService).getJobById(1L);
    }

    @Test
    void shouldReturnReviewsByJobId() throws Exception {

        ReviewResponse review = new ReviewResponse();

        review.setId(10L);
        review.setExternalId("review-123");
        review.setProductId("1847566827");
        review.setSource("wildberries");
        review.setAuthor("Тестовый автор");
        review.setRating(5);
        review.setText("Отличный товар");
        review.setPros("Хорошее качество");
        review.setCons("");
        review.setReviewDate(
                LocalDateTime.of(2026, 11, 7, 12, 0)
        );
        review.setProductUrl(
                "https://www.wildberries.ru/catalog/1847566827/detail.aspx"
        );
        review.setCollectedAt(
                LocalDateTime.of(2026, 11, 8, 12, 0)
        );

        when(reviewQueryService.getReviewsByJobId(1L, "rating", "desc"))
                .thenReturn(List.of(review));

        mockMvc.perform(get("/api/parsing/1/reviews")
                        .param("sortBy", "rating")
                        .param("direction", "desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(10))
                .andExpect(jsonPath("$[0].externalId").value("review-123"))
                .andExpect(jsonPath("$[0].author").value("Тестовый автор"))
                .andExpect(jsonPath("$[0].rating").value(5))
                .andExpect(jsonPath("$[0].text").value("Отличный товар"));

        verify(reviewQueryService).getReviewsByJobId(
                1L,
                "rating",
                "desc"
        );
    }
}
