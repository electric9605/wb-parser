package com.example.parser.concurrency;

import com.example.parser.parser.WildberriesReviewParser;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ParseJobTask implements Runnable {

    private static final Logger log =
            LoggerFactory.getLogger(ParseJobTask.class);

    private final Long jobId;
    private final WildberriesReviewParser reviewParser;
    private final Runnable onCompletion;

    public ParseJobTask(
            Long jobId,
            WildberriesReviewParser reviewParser,
            Runnable onCompletion
    ) {
        this.jobId = jobId;
        this.reviewParser = reviewParser;
        this.onCompletion = onCompletion;
    }

    @Override
    public void run() {

        log.info(
                "Запущена задача парсинга ID={}, поток={}",
                jobId,
                Thread.currentThread().getName()
        );

        try {
            reviewParser.parse(jobId);

            log.info(
                    "Задача парсинга ID={} завершена",
                    jobId
            );

        } catch (Exception exception) {

            log.error(
                    "Ошибка выполнения задачи парсинга ID={}",
                    jobId,
                    exception
            );

        } finally {
            onCompletion.run();
        }
    }
}