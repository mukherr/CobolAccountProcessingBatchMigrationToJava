package com.example.accountprocessing.batch;

import com.example.accountprocessing.model.AccountOutputRecord;
import com.example.accountprocessing.model.AccountRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.SkipListener;
import org.springframework.batch.item.file.FlatFileParseException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.BufferedWriter;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;

/**
 * Handles fault-tolerant skip events during batch processing.
 * Replaces COBOL ABEND behavior with graceful degradation.
 *
 * On skip in read: writes the raw input line to a dead-letter file for audit,
 * logs the raw line and exception message, and increments the totalSkipped counter.
 */
@Component
public class AccountSkipListener implements SkipListener<AccountRecord, AccountOutputRecord> {

    private static final Logger log = LoggerFactory.getLogger(AccountSkipListener.class);

    private final RunControlCounters counters;
    private final String deadLetterFilePath;

    public AccountSkipListener(
            RunControlCounters counters,
            @Value("${job.dead-letter.file:dead-letter.dat}") String deadLetterFilePath) {
        this.counters = counters;
        this.deadLetterFilePath = deadLetterFilePath;
    }

    @Override
    public void onSkipInRead(Throwable t) {
        counters.incrementSkipped();

        String rawLine = extractRawLine(t);
        String exceptionMessage = t.getMessage();

        log.warn("Skipped record during read — raw line: [{}], reason: {}", rawLine, exceptionMessage);

        writeToDeadLetterFile(rawLine);
    }

    @Override
    public void onSkipInProcess(AccountRecord item, Throwable t) {
        counters.incrementSkipped();
        log.warn("Skipped record during processing — customerId: {}, reason: {}",
                item != null ? item.customerId() : "unknown", t.getMessage());
    }

    @Override
    public void onSkipInWrite(AccountOutputRecord item, Throwable t) {
        log.warn("Skipped record during write — customerId: {}, reason: {}",
                item != null ? item.customerId() : "unknown", t.getMessage());
    }

    private String extractRawLine(Throwable t) {
        if (t instanceof FlatFileParseException parseEx) {
            return parseEx.getInput();
        }
        return t.getMessage() != null ? t.getMessage() : "unknown";
    }

    private void writeToDeadLetterFile(String rawLine) {
        try (PrintWriter writer = new PrintWriter(new BufferedWriter(new FileWriter(deadLetterFilePath, true)))) {
            writer.println(rawLine);
        } catch (IOException e) {
            log.error("Failed to write to dead-letter file '{}': {}", deadLetterFilePath, e.getMessage());
        }
    }
}
