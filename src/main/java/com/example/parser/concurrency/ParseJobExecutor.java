
package com.example.parser.concurrency;

import com.example.parser.parser.WildberriesReviewParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;

@Service
public class ParseJobExecutor {

    private static final Logger log =
            LoggerFactory.getLogger(ParseJobExecutor.class);

    private final ExecutorService executorService;
    private final WildberriesReviewParser reviewParser;

    // Потокобезопасный набор ID задач, уже переданных на выполнение.
    private final Set<Long> submittedJobs =
            ConcurrentHashMap.newKeySet();

    public ParseJobExecutor(
            ExecutorService parseExecutorService,
            WildberriesReviewParser reviewParser
    ) {
        this.executorService = parseExecutorService;
        this.reviewParser = reviewParser;
    }

    public void submit(Long jobId) {

        if (jobId == null) {
            throw new IllegalArgumentException(
                    "ID задачи не может быть null"
            );
        }

        // Атомарно проверяем и регистрируем задачу.
        // Если ID уже есть в наборе, повторный запуск не выполняется.
        if (!submittedJobs.add(jobId)) {
            log.info(
                    "Задача ID={} уже передана на выполнение. Повторный запуск пропущен",
                    jobId
            );
            return;
        }

        ParseJobTask task = new ParseJobTask(
                jobId,
                reviewParser,
                () -> submittedJobs.remove(jobId)
        );

        try {
            executorService.execute(task);

            log.info(
                    "Задача ID={} добавлена в ExecutorService",
                    jobId
            );

        } catch (RuntimeException exception) {

            // Если отправить задачу не удалось,
            // удаляем ID, чтобы планировщик мог попробовать снова.
            submittedJobs.remove(jobId);

            throw exception;
        }
    }
}
