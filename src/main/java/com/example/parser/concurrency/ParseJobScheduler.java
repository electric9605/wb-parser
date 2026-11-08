
package com.example.parser.concurrency;

import com.example.parser.model.ParseJob;
import com.example.parser.model.ParseStatus;
import com.example.parser.repository.ParseJobRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class ParseJobScheduler {

    private static final Logger log =
            LoggerFactory.getLogger(ParseJobScheduler.class);

    private final ParseJobRepository parseJobRepository;
    private final ParseJobExecutor parseJobExecutor;

    public ParseJobScheduler(
            ParseJobRepository parseJobRepository,
            ParseJobExecutor parseJobExecutor
    ) {
        this.parseJobRepository = parseJobRepository;
        this.parseJobExecutor = parseJobExecutor;
    }

    // Проверяем наличие ожидающих задач каждые 10 секунд.
    @Scheduled(fixedDelay = 10000)
    public void schedulePendingJobs() {

        List<ParseJob> pendingJobs =
                parseJobRepository.findByStatus(ParseStatus.PENDING);

        for (ParseJob job : pendingJobs) {

            try {
                parseJobExecutor.submit(job.getId());

            } catch (Exception exception) {

                log.error(
                        "Не удалось передать задачу ID={} на выполнение",
                        job.getId(),
                        exception
                );
            }
        }
    }
}
