package com.example.accountprocessing.batch;

import com.example.accountprocessing.model.AccountOutputRecord;
import com.example.accountprocessing.model.AccountRecord;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.Step;
import org.springframework.batch.item.ItemProcessor;
import org.springframework.batch.item.file.FlatFileItemReader;
import org.springframework.batch.item.file.FlatFileItemWriter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class AccountProcessingJobConfigTest {

    @Autowired
    private Step processAccountsStep;

    @Autowired
    private Job accountProcessingJob;

    @Autowired
    private FlatFileItemReader<AccountRecord> accountReader;

    @Autowired
    private ItemProcessor<AccountRecord, AccountOutputRecord> accountItemProcessor;

    @Autowired
    private FlatFileItemWriter<AccountOutputRecord> accountWriter;

    @Test
    void processAccountsStepBeanExists() {
        assertNotNull(processAccountsStep);
        assertEquals("processAccountsStep", processAccountsStep.getName());
    }

    @Test
    void accountProcessingJobBeanExists() {
        assertNotNull(accountProcessingJob);
        assertEquals("accountProcessingJob", accountProcessingJob.getName());
    }

    @Test
    void readerWriterProcessorBeansExist() {
        assertNotNull(accountReader);
        assertNotNull(accountItemProcessor);
        assertNotNull(accountWriter);
    }
}
