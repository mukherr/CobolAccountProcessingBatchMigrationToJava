package com.example.accountprocessing.batch;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobExecutionListener;

/**
 * Job completion listener that logs run-control counter summary
 * on both COMPLETED and FAILED job statuses.
 * Replaces COBOL DISPLAY statements at end of batch run.
 */
public class AccountJobCompletionListener implements JobExecutionListener {

    private static final Logger log = LoggerFactory.getLogger(AccountJobCompletionListener.class);

    private final RunControlCounters counters;

    public AccountJobCompletionListener(RunControlCounters counters) {
        this.counters = counters;
    }

    @Override
    public void beforeJob(JobExecution jobExecution) {
        log.info("Starting account processing job: {}", jobExecution.getJobInstance().getJobName());
    }

    @Override
    public void afterJob(JobExecution jobExecution) {
        BatchStatus status = jobExecution.getStatus();
        if (status == BatchStatus.COMPLETED) {
            log.info("Job completed successfully.");
        } else if (status == BatchStatus.FAILED) {
            log.warn("Job failed. Counters reflect records processed up to failure point.");
        }
        counters.printSummary();
    }
}
