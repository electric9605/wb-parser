
package com.example.parser.concurrency;

import com.example.parser.parser.WildberriesReviewParser;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ParseJobExecutorTest {

    @Mock
    private ExecutorService executorService;

    @Mock
    private WildberriesReviewParser reviewParser;

    private ParseJobExecutor parseJobExecutor;

    @BeforeEach
    void setUp() {
        parseJobExecutor = new ParseJobExecutor(
                executorService,
                reviewParser
        );
    }

    @Test
    void shouldSubmitTaskToExecutorService() {

        parseJobExecutor.submit(1L);

        verify(executorService, times(1))
                .execute(any(ParseJobTask.class));
    }

    @Test
    void shouldNotSubmitSameJobTwice() {

        parseJobExecutor.submit(1L);
        parseJobExecutor.submit(1L);

        verify(executorService, times(1))
                .execute(any(ParseJobTask.class));
    }

    @Test
    void shouldAllowSubmittingJobAgainAfterCompletion() {

        ArgumentCaptor<Runnable> taskCaptor =
                ArgumentCaptor.forClass(Runnable.class);

        parseJobExecutor.submit(1L);

        verify(executorService)
                .execute(taskCaptor.capture());

        // Имитируем выполнение задачи.
        // После завершения callback должен удалить ID из набора.
        taskCaptor.getValue().run();

        // Повторно отправляем ту же задачу.
        parseJobExecutor.submit(1L);

        verify(executorService, times(2))
                .execute(any(ParseJobTask.class));
    }

    @Test
    void shouldThrowExceptionWhenJobIdIsNull() {

        assertThatThrownBy(() ->
                parseJobExecutor.submit(null)
        )
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("не может быть null");

        verifyNoInteractions(executorService);
    }

    @Test
    void shouldAllowResubmissionWhenExecutorRejectsTask() {

        doThrow(new RejectedExecutionException("Executor is full"))
                .when(executorService)
                .execute(any(ParseJobTask.class));

        assertThatThrownBy(() ->
                parseJobExecutor.submit(1L)
        )
                .isInstanceOf(RejectedExecutionException.class);

        // После отказа ExecutorService ID должен освободиться.
        doNothing()
                .when(executorService)
                .execute(any(ParseJobTask.class));

        parseJobExecutor.submit(1L);

        verify(executorService, times(2))
                .execute(any(ParseJobTask.class));
    }
}
