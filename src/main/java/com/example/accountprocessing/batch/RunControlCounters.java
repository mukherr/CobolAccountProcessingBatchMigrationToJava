package com.example.accountprocessing.batch;

import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Maps COBOL WS-COUNTERS working storage. Provides thread-safe operational counters
 * for tracking records read, processed, and skipped during batch execution.
 * Registers Micrometer gauges for Prometheus observability.
 */
@Component
public class RunControlCounters {

    private static final Logger log = LoggerFactory.getLogger(RunControlCounters.class);

    private static final String METRIC_PREFIX = "batch.account.processing.";

    private final AtomicLong totalRead = new AtomicLong(0);
    private final AtomicLong totalProcessed = new AtomicLong(0);
    private final AtomicLong totalSkipped = new AtomicLong(0);

    public RunControlCounters(MeterRegistry meterRegistry) {
        try {
            meterRegistry.gauge(METRIC_PREFIX + "totalRead", totalRead);
            meterRegistry.gauge(METRIC_PREFIX + "totalProcessed", totalProcessed);
            meterRegistry.gauge(METRIC_PREFIX + "totalSkipped", totalSkipped);
            log.info("Micrometer gauges registered with prefix '{}'", METRIC_PREFIX);
        } catch (Exception e) {
            log.error("Failed to register Micrometer gauges: {}. Continuing without metrics.", e.getMessage());
        }
    }

    public void incrementRead() {
        totalRead.incrementAndGet();
    }

    public void incrementProcessed() {
        totalProcessed.incrementAndGet();
    }

    public void incrementSkipped() {
        totalSkipped.incrementAndGet();
    }

    public long totalRead() {
        return totalRead.get();
    }

    public long totalProcessed() {
        return totalProcessed.get();
    }

    public long totalSkipped() {
        return totalSkipped.get();
    }

    public void printSummary() {
        log.info("=== Run Control Summary ===");
        log.info("Total Read:      {}", totalRead.get());
        log.info("Total Processed: {}", totalProcessed.get());
        log.info("Total Skipped:   {}", totalSkipped.get());
    }
}
