package com.example.accountprocessing.batch;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class RunControlCountersTest {

    private MeterRegistry meterRegistry;
    private RunControlCounters counters;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        counters = new RunControlCounters(meterRegistry);
    }

    @Test
    void countersInitializeToZero() {
        assertEquals(0, counters.totalRead());
        assertEquals(0, counters.totalProcessed());
        assertEquals(0, counters.totalSkipped());
    }

    @Test
    void incrementReadIncrementsByOne() {
        counters.incrementRead();
        assertEquals(1, counters.totalRead());

        counters.incrementRead();
        assertEquals(2, counters.totalRead());
    }

    @Test
    void incrementProcessedIncrementsByOne() {
        counters.incrementProcessed();
        assertEquals(1, counters.totalProcessed());

        counters.incrementProcessed();
        assertEquals(2, counters.totalProcessed());
    }

    @Test
    void incrementSkippedIncrementsByOne() {
        counters.incrementSkipped();
        assertEquals(1, counters.totalSkipped());

        counters.incrementSkipped();
        assertEquals(2, counters.totalSkipped());
    }

    @Test
    void countersAreIndependent() {
        counters.incrementRead();
        counters.incrementRead();
        counters.incrementProcessed();
        counters.incrementSkipped();

        assertEquals(2, counters.totalRead());
        assertEquals(1, counters.totalProcessed());
        assertEquals(1, counters.totalSkipped());
    }

    @Test
    void printSummaryDoesNotThrow() {
        counters.incrementRead();
        counters.incrementProcessed();
        assertDoesNotThrow(() -> counters.printSummary());
    }

    @Test
    void micrometerGaugesAreRegistered() {
        assertNotNull(meterRegistry.find("batch.account.processing.totalRead").gauge());
        assertNotNull(meterRegistry.find("batch.account.processing.totalProcessed").gauge());
        assertNotNull(meterRegistry.find("batch.account.processing.totalSkipped").gauge());
    }

    @Test
    void micrometerGaugesReflectCurrentValues() {
        counters.incrementRead();
        counters.incrementRead();
        counters.incrementProcessed();
        counters.incrementSkipped();

        assertEquals(2.0, meterRegistry.find("batch.account.processing.totalRead").gauge().value());
        assertEquals(1.0, meterRegistry.find("batch.account.processing.totalProcessed").gauge().value());
        assertEquals(1.0, meterRegistry.find("batch.account.processing.totalSkipped").gauge().value());
    }

    @Test
    void handlesUnavailableMeterRegistryGracefully() {
        MeterRegistry brokenRegistry = mock(MeterRegistry.class);
        when(brokenRegistry.gauge(anyString(), any(java.util.concurrent.atomic.AtomicLong.class)))
                .thenThrow(new RuntimeException("Registry unavailable"));

        // Should not throw — logs error and continues
        RunControlCounters fallbackCounters = new RunControlCounters(brokenRegistry);
        assertDoesNotThrow(() -> fallbackCounters.incrementRead());
        assertEquals(1, fallbackCounters.totalRead());
    }
}
