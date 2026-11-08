package com.example.parser.concurrency;

import com.example.parser.model.ParseJob;
import com.example.parser.model.ParseStatus;
import com.example.parser.repository.ParseJobRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ParseJobSchedulerTest {

    @Mock
    private ParseJobRepository parseJobRepository;

    @Mock
    private ParseJobExecutor parseJobExecutor;

    @InjectMocks
    private ParseJobScheduler parseJobScheduler;

    @Test
    void shouldSubmitAllPendingJobs() {
        ParseJob firstJob = createJob(1L);
        ParseJob secondJob = createJob(2L);

        when(parseJobRepository.findByStatus(ParseStatus.PENDING))
                .thenReturn(List.of(firstJob, secondJob));

        parseJobScheduler.schedulePendingJobs();

        verify(parseJobExecutor).submit(1L);
        verify(parseJobExecutor).submit(2L);
        verify(parseJobRepository).findByStatus(ParseStatus.PENDING);
    }

    @Test
    void shouldDoNothingWhenThereAreNoPendingJobs() {
        when(parseJobRepository.findByStatus(ParseStatus.PENDING))
                .thenReturn(List.of());

        parseJobScheduler.schedulePendingJobs();

        verify(parseJobRepository).findByStatus(ParseStatus.PENDING);
        verifyNoInteractions(parseJobExecutor);
    }

    @Test
    void shouldContinueProcessingJobsAfterSubmissionError() {
        ParseJob firstJob = createJob(1L);
        ParseJob secondJob = createJob(2L);

        when(parseJobRepository.findByStatus(ParseStatus.PENDING))
                .thenReturn(List.of(firstJob, secondJob));

        doThrow(new RuntimeException("Executor error"))
                .when(parseJobExecutor).submit(1L);

        parseJobScheduler.schedulePendingJobs();

        verify(parseJobExecutor).submit(1L);
        verify(parseJobExecutor).submit(2L);
    }

    @Test
    void shouldQueryOnlyPendingJobs() {
        when(parseJobRepository.findByStatus(ParseStatus.PENDING))
                .thenReturn(List.of());

        parseJobScheduler.schedulePendingJobs();

        verify(parseJobRepository)
                .findByStatus(ParseStatus.PENDING);
        verifyNoInteractions(parseJobExecutor);
    }

    private ParseJob createJob(Long id) {
        ParseJob job = mock(ParseJob.class);
        when(job.getId()).thenReturn(id);
        return job;
    }
}