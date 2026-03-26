# Implementation Plan: COBOL Account Processing Batch Migration

## Overview

Migrate the COBOL account processing batch system to Java 17 / Spring Batch 5 / Spring Boot 3. Tasks are ordered to build core domain models first, then services, then the batch pipeline, then fault tolerance and observability. Each task references specific requirements and design properties.

## Tasks

- [x] 1. Set up project structure, dependencies, and data models
  - [x] 1.1 Initialize Spring Boot 3 project with Spring Batch 5, Micrometer, and H2 dependencies
    - Create Maven/Gradle project with spring-boot-starter-batch, spring-boot-starter-actuator, micrometer-registry-prometheus, h2, and test dependencies
    - Configure application.yml with job.input.file, job.output.file, batch.account.processing.interest-rate (0.0325), batch.account.processing.min-balance (100.00), and chunk size (500)
    - _Requirements: 8.3, 9.1_

  - [x] 1.2 Create enums: AccountType, AccountStatus, ReturnCode
    - AccountType: SAVINGS, CHECKING
    - AccountStatus: ACTIVE, CLOSED
    - ReturnCode: OK, LB, SK
    - _Requirements: 5.4_

  - [x] 1.3 Create AccountRecord and AccountOutputRecord data models
    - AccountRecord: record with customerId (long), lastName (String), firstName (String), balance (BigDecimal), accountType (AccountType), status (AccountStatus)
    - AccountOutputRecord: record with customerId (long), newBalance (BigDecimal), interestAmt (BigDecimal), returnCode (ReturnCode)
    - _Requirements: 5.1, 5.2, 5.3, 6.1_

- [x] 2. Implement InterestCalculationService
  - [x] 2.1 Implement InterestCalculationServiceImpl
    - Create interface InterestCalculationService with BigDecimal calculate(AccountRecord account)
    - Implement: SAVINGS returns balance * 0.0325 rounded to scale 2 HALF_EVEN; CHECKING returns BigDecimal.ZERO with scale 2
    - Throw IllegalArgumentException on null input
    - Interest rate should be injectable via @Value
    - _Requirements: 1.1, 1.2, 1.3, 1.4, 1.5, 1.6_

  - [ ]* 2.2 Write property test for interest calculation correctness
    - **Property 1: Interest calculation correctness**
    - Generate random AccountRecords with varying balances and account types
    - Assert: SAVINGS → balance * 0.0325 at scale 2 HALF_EVEN; CHECKING → ZERO; non-negative balance → non-negative result
    - **Validates: Requirements 1.1, 1.2, 1.3**

  - [ ]* 2.3 Write unit tests for InterestCalculationService
    - Test SAVINGS account with balance 10000.00 → interest 325.00
    - Test CHECKING account → interest 0.00
    - Test null input → IllegalArgumentException
    - Test negative balance SAVINGS account → negative interest
    - Test HALF_EVEN rounding edge cases (e.g., balance that produces .xx5 midpoint)
    - _Requirements: 1.1, 1.2, 1.3, 1.5, 1.6_

- [x] 3. Implement BalanceValidationService
  - [x] 3.1 Implement BalanceValidationServiceImpl
    - Create interface BalanceValidationService with ReturnCode validate(AccountRecord account)
    - Implement: balance < 100.00 → LB; balance >= 100.00 → OK
    - Throw IllegalArgumentException on null input or null balance
    - Min balance should be configurable via @Value
    - _Requirements: 2.1, 2.2, 2.3, 2.4, 2.5_

  - [ ]* 3.2 Write property test for balance validation threshold partitioning
    - **Property 2: Balance validation threshold partitioning**
    - Generate random BigDecimal balances across the threshold boundary
    - Assert: balance < 100.00 ↔ LB; balance >= 100.00 ↔ OK; result always in {OK, LB}
    - **Validates: Requirements 2.1, 2.2, 2.3**

  - [ ]* 3.3 Write unit tests for BalanceValidationService
    - Test balance 50.00 → LB
    - Test balance 100.00 → OK (boundary)
    - Test balance 99.99 → LB (boundary)
    - Test null input → IllegalArgumentException
    - _Requirements: 2.1, 2.2, 2.5_

- [x] 4. Implement RunControlCounters with Micrometer metrics
  - [x] 4.1 Implement RunControlCounters component
    - Use AtomicLong for totalRead, totalProcessed, totalSkipped
    - Initialize all counters to zero
    - Implement incrementRead(), incrementProcessed(), incrementSkipped(), and getter methods
    - Implement printSummary() that logs all three counter values
    - Register Micrometer gauges with prefix "batch.account.processing" (totalRead, totalProcessed, totalSkipped)
    - Handle unavailable MeterRegistry gracefully: log error and continue without metrics
    - _Requirements: 4.1, 4.2, 4.3, 4.4, 9.1, 9.2, 9.3, 9.4_

  - [ ]* 4.2 Write property test for counter invariant
    - **Property 5: Counter invariant**
    - Generate random sequences of incrementProcessed() and incrementSkipped() calls, each preceded by incrementRead()
    - Assert: totalRead == totalProcessed + totalSkipped after every operation
    - **Validates: Requirements 3.1, 3.5, 4.3**

  - [ ]* 4.3 Write property test for thread-safe counter operations
    - **Property 6: Thread-safe counter operations**
    - Run concurrent increment operations from multiple threads
    - Assert: final counter values equal total number of increments with no lost updates
    - **Validates: Requirement 4.1**

- [x] 5. Checkpoint - Ensure all tests pass
  - Ensure all tests pass, ask the user if questions arise.

- [x] 6. Implement AccountItemProcessor
  - [x] 6.1 Implement AccountItemProcessorImpl
    - Inject InterestCalculationService, BalanceValidationService, RunControlCounters
    - Increment totalRead for every record
    - CLOSED accounts: increment totalSkipped, return AccountOutputRecord with original balance, ZERO interest, SK return code
    - ACTIVE accounts: call interestSvc.calculate(), call validationSvc.validate(), compute newBalance = balance + interest at scale 2 HALF_EVEN, increment totalProcessed, return AccountOutputRecord
    - Preserve customerId from input to output
    - Propagate exceptions from services without incrementing totalProcessed
    - _Requirements: 3.1, 3.2, 3.3, 3.4, 3.5, 3.6_

  - [ ]* 6.2 Write property test for closed account skip processing
    - **Property 3: Closed account skip processing**
    - Generate random AccountRecords with status CLOSED
    - Assert: output customerId == input customerId, newBalance == original balance, interestAmt == ZERO, returnCode == SK, totalSkipped incremented by 1
    - **Validates: Requirements 3.2, 3.4**

  - [ ]* 6.3 Write property test for active account processing pipeline
    - **Property 4: Active account processing pipeline**
    - Generate random AccountRecords with status ACTIVE
    - Assert: output customerId == input customerId, newBalance == balance + interest, interestAmt == calculated interest, returnCode == validation result, totalProcessed incremented by 1
    - **Validates: Requirements 3.3, 3.4**

  - [ ]* 6.4 Write unit tests for AccountItemProcessor
    - Test ACTIVE SAVINGS 10000.00 → newBalance 10325.00, interest 325.00, OK
    - Test ACTIVE CHECKING 5000.00 → newBalance 5000.00, interest 0.00, OK
    - Test CLOSED 200.00 → newBalance 200.00, interest 0.00, SK
    - Test ACTIVE SAVINGS 50.00 → newBalance 51.63, interest 1.63, LB
    - Test ACTIVE CHECKING 50.00 → newBalance 50.00, interest 0.00, LB
    - Test exception propagation from services
    - _Requirements: 3.1, 3.2, 3.3, 3.4, 3.5, 3.6, 10.2, 10.3, 10.4, 10.5, 10.6_

- [x] 7. Implement FlatFileItemReader for fixed-format input parsing
  - [x] 7.1 Configure FlatFileItemReader with FixedLengthTokenizer and field mapping
    - Map COBOL PIC 9(10) AI-CUST-ID to long customerId (validate: positive, 1–9999999999)
    - Map PIC X(20) AI-LAST-NAME and PIC X(15) AI-FIRST-NAME with trailing space trimming (validate: non-empty after trim)
    - Map PIC S9(11)V99 COMP-3 AI-BALANCE to BigDecimal with scale 2 HALF_EVEN
    - Map level-88 conditions to AccountType and AccountStatus enums
    - Throw FlatFileParseException on validation failures
    - _Requirements: 5.1, 5.2, 5.3, 5.4, 5.5_

  - [ ]* 7.2 Write unit tests for input record parsing and validation
    - Test valid record parsing with all field types
    - Test non-numeric customerId → FlatFileParseException
    - Test empty name after trim → FlatFileParseException
    - Test invalid enum values → FlatFileParseException
    - _Requirements: 5.1, 5.2, 5.3, 5.4, 5.5_

- [x] 8. Implement FlatFileItemWriter for fixed-format output
  - [x] 8.1 Configure FlatFileItemWriter with fixed-width field formatting
    - Write customerId, newBalance (scale 2), interestAmt (scale 2), returnCode in fixed-width format
    - Ensure one output record per input record
    - Match COBOL field widths, decimal formatting, record delimiters, and character encoding
    - _Requirements: 6.1, 6.2, 6.3, 6.4, 10.1_

  - [ ]* 8.2 Write property test for input/output record round-trip
    - **Property 7: Input/Output record round-trip**
    - Generate random valid AccountRecords, write to fixed-format output, read back
    - Assert: customerId preserved, names trimmed, balance at scale 2, correct enum mappings
    - **Validates: Requirements 5.1, 5.2, 5.3, 6.1**

- [x] 9. Checkpoint - Ensure all tests pass
  - Ensure all tests pass, ask the user if questions arise.

- [x] 10. Implement fault tolerance: AccountSkipListener and dead-letter handling
  - [x] 10.1 Implement AccountSkipListener
    - Implement SkipListener<AccountRecord, AccountOutputRecord>
    - On skip in read: write raw input line to dead-letter file, log raw line and exception message
    - Increment RunControlCounters totalSkipped on each skip event
    - _Requirements: 7.1, 7.4_

  - [ ]* 10.2 Write unit tests for AccountSkipListener
    - Test that skipped records are written to dead-letter file
    - Test that totalSkipped counter is incremented
    - Test logging of raw input and exception message
    - _Requirements: 7.1, 7.4_

- [x] 11. Configure Spring Batch job with chunk processing, skip policy, and restart
  - [x] 11.1 Create AccountProcessingJobConfig
    - Define processAccountsStep with chunk size 500
    - Wire accountReader, accountItemProcessor, accountWriter
    - Configure faultTolerant() with skip(FlatFileParseException.class).skipLimit(100)
    - Register AccountSkipListener on the step
    - Define accountProcessingJob with the step and RunControlCounters job listener
    - Configure JobRepository for checkpoint persistence (H2 dev / PostgreSQL prod)
    - Ensure I/O errors cause immediate failure without skipping
    - _Requirements: 7.2, 7.3, 7.5, 8.1, 8.2, 8.3, 8.4_

  - [x] 11.2 Implement job completion listener for counter logging
    - Log totalRead, totalProcessed, totalSkipped on COMPLETED status
    - Log counters on FAILED status reflecting records processed up to failure point
    - Ensure Micrometer gauges remain registered and queryable after job completion
    - _Requirements: 4.2, 4.4, 9.3_

- [x] 12. Golden-file output parity validation
  - [ ]* 12.1 Write integration test for byte-for-byte output parity
    - Create golden reference input file with at least one record for each combination of AccountType and AccountStatus
    - Create corresponding golden reference output file matching expected COBOL output
    - Run batch job against golden input and compare output byte-for-byte with golden output
    - Verify field widths, decimal formatting, record delimiters, and character encoding
    - _Requirements: 10.1, 10.2, 10.3, 10.4, 10.5, 10.6_

- [x] 13. Final checkpoint - Ensure all tests pass
  - Ensure all tests pass, ask the user if questions arise.

## Notes

- Tasks marked with `*` are optional and can be skipped for faster MVP
- Each task references specific requirements for traceability
- Checkpoints ensure incremental validation
- Property tests validate universal correctness properties from the design document
- Unit tests validate specific examples and edge cases
- The implementation language is Java 17 with Spring Batch 5 and Spring Boot 3 as specified in the design
