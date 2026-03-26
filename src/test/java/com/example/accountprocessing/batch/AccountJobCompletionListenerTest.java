package com.example.accountprocessing.batch;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobInstance;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import static org.junit.jupiter.api.Assertions.*;

class AccountJobCompletionListenerTest {

    private RunControlCounters counters;
    private AccountJobCompletionListener listener;

    @BeforeEach
    void setUp() {
        counters = new RunControlCounters(new SimpleMeterRegistry());
        listener = new AccountJobCompletionListener(counters);
    }

    @Test
    void afterJobCompletedLogsSummary() {
        counters.incrementRead();
        counters.incrementProcessed();

        JobExecution execution = createJobExecution(BatchStatus.COMPLETED);
        // Should not throw — verifies printSummary is called without error
        assertDoesNotThrow(() -> listener.afterJob(execution));
        assertEquals(1, counters.totalRead());
        assertEquals(1, counters.totalProcessed());
        assertEquals(0, counters.totalSkipped());
    }

    @Test
    void afterJobFailedLogsSummary() {
        counters.incrementRead();
        counters.incrementSkipped();

        JobExecution execution = createJobExecution(BatchStatus.FAILED);
        assertDoesNotThrow(() -> listener.afterJob(execution));
        assertEquals(1, counters.totalRead());
        assertEquals(0, counters.totalProcessed());
        assertEquals(1, counters.totalSkipped());
    }

    @Test
    void beforeJobDoesNotThrow() {
        JobExecution execution = createJobExecution(BatchStatus.STARTED);
        assertDoesNotThrow(() -> listener.beforeJob(execution));
    }

    private JobExecution createJobExecution(BatchStatus status) {
        JobInstance jobInstance = new JobInstance(1L, "accountProcessingJob");
        JobExecution execution = new JobExecution(jobInstance, null);
        execution.setStatus(status);
        return execution;
    }
}
