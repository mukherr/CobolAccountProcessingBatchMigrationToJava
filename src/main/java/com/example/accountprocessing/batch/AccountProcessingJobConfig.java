package com.example.accountprocessing.batch;

import com.example.accountprocessing.model.AccountOutputRecord;
import com.example.accountprocessing.model.AccountRecord;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.Step;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.item.ItemProcessor;
import org.springframework.batch.item.file.FlatFileItemReader;
import org.springframework.batch.item.file.FlatFileItemWriter;
import org.springframework.batch.item.file.FlatFileParseException;
import org.springframework.batch.item.file.builder.FlatFileItemReaderBuilder;
import org.springframework.batch.item.file.builder.FlatFileItemWriterBuilder;
import org.springframework.batch.item.file.transform.Range;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.core.io.WritableResource;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Spring Batch job configuration for the account processing pipeline.
 * Configures the FlatFileItemReader to parse COBOL fixed-width ACCT-IN records
 * and the FlatFileItemWriter to produce COBOL fixed-width ACCT-OUT records.
 *
 * Record layout (63 chars total):
 *   Positions  1-10: AI-CUST-ID    PIC 9(10)       -> long customerId
 *   Positions 11-30: AI-LAST-NAME  PIC X(20)       -> String lastName
 *   Positions 31-45: AI-FIRST-NAME PIC X(15)       -> String firstName
 *   Positions 46-59: AI-BALANCE    PIC S9(11)V99   -> BigDecimal balance (14 chars, text)
 *   Positions 60-61: AI-ACCT-TYPE  88 SA/CH        -> AccountType enum
 *   Positions 62-63: AI-STATUS     88 A/C          -> AccountStatus enum
 */
@Configuration
public class AccountProcessingJobConfig {

    @Bean
    public FlatFileItemReader<AccountRecord> accountReader(
            @Value("${job.input.file}") Resource resource) {
        return new FlatFileItemReaderBuilder<AccountRecord>()
                .name("accountReader")
                .resource(resource)
                .fixedLength()
                .columns(
                        new Range(1, 10),   // customerId  - PIC 9(10)
                        new Range(11, 30),  // lastName    - PIC X(20)
                        new Range(31, 45),  // firstName   - PIC X(15)
                        new Range(46, 59),  // balance     - PIC S9(11)V99 (14 chars text)
                        new Range(60, 61),  // accountType - 2 chars: SA or CH
                        new Range(62, 63)   // status      - 2 chars: A /C  or AC/CL
                )
                .names("customerId", "lastName", "firstName", "balance", "accountType", "status")
                .fieldSetMapper(new AccountRecordFieldSetMapper())
                .build();
    }

    /**
     * Configures the FlatFileItemWriter for COBOL ACCT-OUT-REC fixed-width output.
     *
     * Output record layout (40 chars total):
     *   Positions  1-10: AO-CUST-ID       PIC 9(10)       10 chars, zero-padded
     *   Positions 11-24: AO-NEW-BALANCE   PIC S9(11)V99   14 chars, explicit decimal
     *   Positions 25-38: AO-INTEREST      PIC S9(11)V99   14 chars, explicit decimal
     *   Positions 39-40: AO-RETURN-CODE   PIC XX          2 chars (OK, LB, SK)
     */
    @Bean
    public FlatFileItemWriter<AccountOutputRecord> accountWriter(
            @Value("${job.output.file}") WritableResource resource) {
        return new FlatFileItemWriterBuilder<AccountOutputRecord>()
                .name("accountWriter")
                .resource(resource)
                .lineAggregator(new AccountOutputLineAggregator())
                .encoding("UTF-8")
                .build();
    }

    /**
     * Defines the processAccountsStep with chunk-oriented processing.
     * <p>
     * Fault tolerance: only FlatFileParseException is skippable (up to 100).
     * I/O errors (IOException, etc.) are NOT skipped — they cause immediate step failure
     * so the checkpoint is persisted and the job can be restarted.
     */
    @Bean
    public Step processAccountsStep(
            JobRepository jobRepository,
            PlatformTransactionManager transactionManager,
            FlatFileItemReader<AccountRecord> accountReader,
            ItemProcessor<AccountRecord, AccountOutputRecord> accountItemProcessor,
            FlatFileItemWriter<AccountOutputRecord> accountWriter,
            AccountSkipListener accountSkipListener,
            @Value("${batch.account.processing.chunk-size:500}") int chunkSize) {

        return new StepBuilder("processAccountsStep", jobRepository)
                .<AccountRecord, AccountOutputRecord>chunk(chunkSize, transactionManager)
                .reader(accountReader)
                .processor(accountItemProcessor)
                .writer(accountWriter)
                .faultTolerant()
                .skip(FlatFileParseException.class)
                .skipLimit(100)
                .listener(accountSkipListener)
                .build();
    }

    /**
     * Defines the accountProcessingJob with the processing step
     * and a job completion listener that prints the run-control summary.
     */
    @Bean
    public Job accountProcessingJob(
            JobRepository jobRepository,
            Step processAccountsStep,
            RunControlCounters runControlCounters) {

        return new JobBuilder("accountProcessingJob", jobRepository)
                .start(processAccountsStep)
                .listener(new AccountJobCompletionListener(runControlCounters))
                .build();
    }
}
