# Requirements Document

## Introduction

This document defines the requirements for migrating a COBOL account processing batch system to a Java-based Spring Batch architecture. The migrated system reads fixed-format account records, applies interest calculations for savings accounts, validates minimum balance thresholds, writes processed output records with return codes, and maintains run-control counters for operational reporting. The system must preserve byte-for-byte output parity with the original COBOL program while introducing modern fault tolerance, observability, and restart capabilities.

## Glossary

- **AccountItemProcessor**: The Spring Batch ItemProcessor component that orchestrates per-record processing, replacing COBOL paragraph 2000-PROCESS-ACCOUNTS.
- **InterestCalculationService**: The service component that calculates interest on account balances, replacing COBOL paragraph 2100-CALC-INTEREST.
- **BalanceValidationService**: The service component that validates account balances against a minimum threshold, replacing COBOL paragraph 2200-VALIDATE-BALANCE.
- **RunControlCounters**: The component that maintains thread-safe operational counters (totalRead, totalProcessed, totalSkipped), replacing COBOL WS-COUNTERS working storage.
- **AccountSkipListener**: The Spring Batch SkipListener that handles fault-tolerant skip events and writes skipped records to a dead-letter file.
- **AccountRecord**: The input data model representing a COBOL ACCT-IN-REC, containing customerId, lastName, firstName, balance, accountType, and status.
- **AccountOutputRecord**: The output data model representing a COBOL ACCT-OUT-REC, containing customerId, newBalance, interestAmt, and returnCode.
- **ReturnCode**: An enumeration of processing outcomes: OK (processed successfully), LB (low balance), SK (skipped/closed).
- **AccountType**: An enumeration of account types: SAVINGS, CHECKING.
- **AccountStatus**: An enumeration of account statuses: ACTIVE, CLOSED.
- **HALF_EVEN**: Banker's rounding mode where values at the midpoint are rounded to the nearest even digit, matching COBOL COMP-3 packed decimal semantics.
- **Dead_Letter_File**: A file where records that fail processing are written for audit and manual review.
- **Chunk**: A group of records (default 500) processed as a single transactional unit in Spring Batch.

## Requirements

### Requirement 1: Interest Calculation for Savings Accounts

**User Story:** As a batch operations engineer, I want the system to calculate interest on savings account balances using the defined rate, so that migrated output matches the original COBOL interest computation.

#### Acceptance Criteria

1. WHEN the InterestCalculationService receives an AccountRecord with accountType SAVINGS, THE InterestCalculationService SHALL return the product of the account balance and the interest rate 0.0325, rounded to scale 2 using HALF_EVEN rounding mode
2. WHEN the InterestCalculationService receives an AccountRecord with accountType CHECKING, THE InterestCalculationService SHALL return BigDecimal.ZERO with scale 2
3. IF the InterestCalculationService receives an AccountRecord with a non-negative balance, THEN THE InterestCalculationService SHALL return a non-negative value
4. THE InterestCalculationService SHALL produce no side effects on the input AccountRecord, leaving all fields of the AccountRecord unchanged after the call returns
5. IF the InterestCalculationService receives a null AccountRecord, THEN THE InterestCalculationService SHALL throw an IllegalArgumentException
6. WHEN the InterestCalculationService receives an AccountRecord with a negative balance and accountType SAVINGS, THE InterestCalculationService SHALL return the product of the account balance and the interest rate 0.0325, rounded to scale 2 using HALF_EVEN rounding mode, resulting in a negative interest value

### Requirement 2: Balance Validation Against Minimum Threshold

**User Story:** As a batch operations engineer, I want the system to validate account balances against a configurable minimum threshold, so that low-balance accounts are flagged consistently with the original COBOL logic.

#### Acceptance Criteria

1. WHEN the BalanceValidationService receives an AccountRecord with a balance less than the configured minimum balance threshold (default 100.00), THE BalanceValidationService SHALL return ReturnCode LB
2. WHEN the BalanceValidationService receives an AccountRecord with a balance greater than or equal to the configured minimum balance threshold (default 100.00), THE BalanceValidationService SHALL return ReturnCode OK
3. THE BalanceValidationService SHALL only return ReturnCode OK or ReturnCode LB and shall not return ReturnCode SK
4. THE BalanceValidationService SHALL produce no side effects on the input AccountRecord
5. IF the BalanceValidationService receives a null AccountRecord or an AccountRecord with a null balance, THEN THE BalanceValidationService SHALL throw an IllegalArgumentException

### Requirement 3: Account Record Processing Pipeline

**User Story:** As a batch operations engineer, I want the system to orchestrate per-record processing by routing accounts through interest calculation and balance validation based on account status, so that the processing logic matches COBOL paragraph 2000-PROCESS-ACCOUNTS.

#### Acceptance Criteria

1. WHEN the AccountItemProcessor receives any AccountRecord, THE AccountItemProcessor SHALL increment the RunControlCounters totalRead counter by exactly 1 before performing any status-based routing
2. WHEN the AccountItemProcessor receives an AccountRecord with status CLOSED, THE AccountItemProcessor SHALL increment the RunControlCounters totalSkipped counter by 1 and return an AccountOutputRecord with newBalance equal to the original balance, interestAmt of ZERO, and ReturnCode SK
3. WHEN the AccountItemProcessor receives an AccountRecord with status ACTIVE, THE AccountItemProcessor SHALL call InterestCalculationService.calculate with the AccountRecord to obtain interestAmt, call BalanceValidationService.validate with the same original AccountRecord to obtain the ReturnCode, compute newBalance as balance plus interestAmt rounded to scale 2 using HALF_EVEN, increment the RunControlCounters totalProcessed counter by 1, and return an AccountOutputRecord with the computed newBalance, interestAmt, and the ReturnCode from validation
4. WHEN the AccountItemProcessor produces an AccountOutputRecord, THE AccountItemProcessor SHALL set the output customerId equal to the input customerId
5. THE AccountItemProcessor SHALL maintain the invariant that totalRead equals totalProcessed plus totalSkipped after every record is processed
6. IF the InterestCalculationService or BalanceValidationService throws an exception during processing of an ACTIVE AccountRecord, THEN THE AccountItemProcessor SHALL propagate the exception without incrementing the totalProcessed counter

### Requirement 4: Run Control Counters

**User Story:** As a batch operations engineer, I want the system to maintain accurate operational counters throughout the batch run, so that I can verify processing completeness and reconcile with the original COBOL DISPLAY output.

#### Acceptance Criteria

1. THE RunControlCounters SHALL initialize totalRead, totalProcessed, and totalSkipped counters to zero and provide thread-safe increment and read operations for each counter using AtomicLong
2. WHEN the batch job completes successfully, THE RunControlCounters SHALL log the values of totalRead, totalProcessed, and totalSkipped each as a separate labeled entry in the job summary
3. THE RunControlCounters SHALL maintain the invariant that totalRead equals totalProcessed plus totalSkipped at all times after initialization
4. IF the batch job completes with FAILED status, THEN THE RunControlCounters SHALL log the values of totalRead, totalProcessed, and totalSkipped reflecting all records processed up to the point of failure

### Requirement 5: Input Data Validation and Mapping

**User Story:** As a batch operations engineer, I want the system to correctly parse and validate fixed-format COBOL input records into Java data models, so that data integrity is preserved during migration.

#### Acceptance Criteria

1. WHEN reading an input record, THE FlatFileItemReader SHALL map COBOL PIC 9(10) AI-CUST-ID to a long customerId that is a positive number between 1 and 9999999999, and reject the record with a FlatFileParseException if the field is non-numeric, zero, or outside the valid range
2. WHEN reading an input record, THE FlatFileItemReader SHALL extract COBOL PIC X(20) AI-LAST-NAME and PIC X(15) AI-FIRST-NAME fields from their fixed-width positions and remove trailing spaces, producing strings of length 1 to 20 and 1 to 15 respectively, and reject the record with a FlatFileParseException if either trimmed field is empty
3. WHEN reading an input record, THE FlatFileItemReader SHALL map COBOL PIC S9(11)V99 COMP-3 AI-BALANCE to a BigDecimal with scale 2 and HALF_EVEN rounding, accepting values in the range -99999999999.99 to 99999999999.99
4. WHEN reading an input record, THE FlatFileItemReader SHALL map COBOL level-88 condition names to AccountType enum values SAVINGS and CHECKING, and AccountStatus enum values ACTIVE and CLOSED, and reject the record with a FlatFileParseException if the field value does not match a recognized level-88 condition
5. IF the FlatFileItemReader encounters a record that fails field-level parsing or validation, THEN THE FlatFileItemReader SHALL throw a FlatFileParseException so that the record is handled by the skip and dead-letter mechanism defined in the fault tolerance policy

### Requirement 6: Output Record Generation

**User Story:** As a batch operations engineer, I want the system to produce output records in the correct format with all required fields, so that downstream systems can consume the migrated output identically to the COBOL output.

#### Acceptance Criteria

1. THE FlatFileItemWriter SHALL write each AccountOutputRecord as a fixed-width record containing the fields customerId, newBalance, interestAmt, and returnCode in that order, with all monetary values at scale 2, producing exactly one output record per input AccountRecord
2. WHEN writing an AccountOutputRecord for a CLOSED account, THE FlatFileItemWriter SHALL write the original balance as newBalance, 0.00 as interestAmt, and SK as returnCode
3. WHEN writing an AccountOutputRecord for an ACTIVE account, THE FlatFileItemWriter SHALL write the computed newBalance (balance plus interest) at scale 2, the calculated interestAmt at scale 2, and the validation ReturnCode (OK or LB)
4. WHEN writing any AccountOutputRecord, THE FlatFileItemWriter SHALL preserve the input customerId unchanged in the output record

### Requirement 7: Fault Tolerance and Skip Handling

**User Story:** As a batch operations engineer, I want the system to gracefully handle parse errors without aborting the entire batch run, so that valid records continue processing and failed records are captured for review.

#### Acceptance Criteria

1. WHEN a FlatFileParseException occurs during record reading, THE AccountSkipListener SHALL write the raw input line that caused the failure to the Dead_Letter_File and log the raw input line content and the exception message
2. WHILE the number of skipped parse errors is less than or equal to 100, THE batch step SHALL continue processing subsequent records without interruption
3. IF the number of skipped parse errors exceeds 100, THEN THE batch step SHALL terminate with FAILED status and persist its current checkpoint to the JobRepository
4. WHEN a record is skipped due to a parse error, THE AccountSkipListener SHALL increment the totalSkipped counter in RunControlCounters by exactly 1
5. IF an I/O error occurs during reading or writing, THEN THE batch step SHALL fail immediately without skipping and persist its current checkpoint to the JobRepository

### Requirement 8: Batch Job Restart and Checkpoint

**User Story:** As a batch operations engineer, I want the system to support restart from the last committed checkpoint after a failure, so that I do not need to reprocess the entire input file.

#### Acceptance Criteria

1. WHEN an I/O error causes the batch job to fail, THE batch step SHALL persist the current reader position and writer position as a checkpoint to the JobRepository before the job transitions to FAILED status
2. WHEN a failed batch job is restarted, THE batch step SHALL resume reading from the first record after the last committed chunk and resume writing from the corresponding output position, so that no input records are skipped or reprocessed and no output records are duplicated
3. THE batch job SHALL use a chunk size of 500 records for transactional processing units
4. WHEN a failed batch job is restarted, THE RunControlCounters SHALL be restored to reflect the cumulative counts from all prior completed chunks so that the invariant totalRead equals totalProcessed plus totalSkipped holds across the full input file

### Requirement 9: Observability and Metrics

**User Story:** As a batch operations engineer, I want the system to expose operational metrics via Micrometer and Prometheus, so that I can monitor batch processing in real time and replace COBOL DISPLAY-based reporting.

#### Acceptance Criteria

1. THE RunControlCounters SHALL register totalRead, totalProcessed, and totalSkipped as Micrometer gauge metrics with the name prefix "batch.account.processing" upon component initialization, so that the metrics are available at the Prometheus endpoint before the first record is processed
2. WHILE the batch job is executing, THE RunControlCounters gauge metrics SHALL reflect the current counter values within the same Micrometer scrape interval, so that Prometheus queries return up-to-date counts during processing
3. WHEN the batch job completes with either COMPLETED or FAILED status, THE RunControlCounters gauge metrics SHALL remain registered and queryable at the Prometheus metrics endpoint with the final counter values
4. IF the Micrometer MeterRegistry is unavailable at startup, THEN THE RunControlCounters SHALL log an error indicating that metric registration failed and SHALL continue batch processing without exposing metrics

### Requirement 10: Output Parity with COBOL Program

**User Story:** As a migration lead, I want the migrated system to produce byte-for-byte identical output to the original COBOL program for the same input, so that I can validate the migration is correct.

#### Acceptance Criteria

1. WHEN processing a golden reference input file containing at least one record for each combination of AccountType and AccountStatus, THE batch job SHALL produce an output file that is byte-for-byte identical to the corresponding golden reference output file produced by the original COBOL program, including field widths, decimal formatting, record delimiters, and character encoding
2. WHEN an ACTIVE SAVINGS account with balance 10000.00 is processed, THE AccountItemProcessor SHALL produce newBalance 10325.00, interestAmt 325.00, and ReturnCode OK
3. WHEN an ACTIVE CHECKING account with balance 5000.00 is processed, THE AccountItemProcessor SHALL produce newBalance 5000.00, interestAmt 0.00, and ReturnCode OK
4. WHEN a CLOSED account with balance 200.00 is processed, THE AccountItemProcessor SHALL produce newBalance 200.00, interestAmt 0.00, and ReturnCode SK regardless of accountType
5. WHEN an ACTIVE SAVINGS account with balance 50.00 is processed, THE AccountItemProcessor SHALL produce newBalance 51.63, interestAmt 1.63, and ReturnCode LB
6. WHEN an ACTIVE CHECKING account with balance 50.00 is processed, THE AccountItemProcessor SHALL produce newBalance 50.00, interestAmt 0.00, and ReturnCode LB
