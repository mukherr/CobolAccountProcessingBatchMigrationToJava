# Design Document: COBOL Account Processing Batch Migration

## Overview

This design covers the migration of a COBOL account processing batch system to a modern Java-based architecture using Spring Batch. The original COBOL program reads fixed-format account records, applies interest calculations for savings accounts, validates minimum balance thresholds, and writes processed output records with return codes — all while maintaining run-control counters for operational reporting.

The migrated system adopts a layered, Spring Boot-based architecture that preserves the batch semantics of the original COBOL program while introducing modern patterns: dependency injection, declarative transaction management, structured observability, and fault-tolerant processing with skip/restart capabilities. The technology stack centers on Java 17 (LTS), Spring Batch 5 for chunk-oriented processing, Spring Boot 3 for auto-configuration, Micrometer + Prometheus for operational metrics (replacing COBOL DISPLAY counters), and Testcontainers for integration tests.

The testing pyramid mirrors the COBOL paragraph structure: each paragraph becomes a unit, each division becomes an integration surface. A golden-file strategy ensures byte-for-byte output parity with the original COBOL program during the migration validation phase.

## Architecture

The migrated system adopts a layered, Spring Boot-based architecture that preserves the batch semantics of the original COBOL program while introducing modern patterns.

```mermaid
graph TD
    A["Flat File Input<br/>(ACCT-IN.DAT)"] --> B["FlatFileItemReader<br/>(maps COBOL READ)"]
    B --> C["AccountItemProcessor<br/>(maps 2000-PROCESS-ACCOUNTS)"]
    C --> D["InterestCalculationService<br/>(maps 2100-CALC-INTEREST)"]
    C --> E["BalanceValidationService<br/>(maps 2200-VALIDATE-BALANCE)"]
    C --> F["RunControlCounters<br/>(maps WS-COUNTERS)"]
    C --> G["AccountOutputRecord"]
    G --> H["FlatFileItemWriter<br/>(maps COBOL WRITE)"]
    H --> I["Flat File Output<br/>(ACCT-OUT.DAT)"]
    F --> J["Micrometer / Prometheus<br/>(replaces DISPLAY counters)"]
```

### Technology Stack

| Technology | Version | Purpose |
|---|---|---|
| Java | 17 (LTS) | Runtime |
| Spring Batch | 5 | Chunk-oriented processing |
| Spring Boot | 3 | Auto-configuration, embedded job launcher |
| Micrometer + Prometheus | — | Operational metrics (replaces DISPLAY counters) |
| Testcontainers | — | Integration tests |
| H2 / PostgreSQL | — | JobRepository (dev / prod) |

## Sequence Diagrams

### Main Processing Flow

```mermaid
sequenceDiagram
    participant R as FlatFileItemReader
    participant P as AccountItemProcessor
    participant I as InterestCalculationService
    participant V as BalanceValidationService
    participant C as RunControlCounters
    participant W as FlatFileItemWriter

    loop For each chunk (500 records)
        R->>P: read(AccountRecord)
        P->>C: incrementRead()
        alt status == CLOSED
            P->>C: incrementSkipped()
            P->>W: write(SK record)
        else status == ACTIVE
            P->>I: calculate(account)
            I-->>P: interestAmt
            P->>V: validate(account)
            V-->>P: returnCode (OK|LB)
            P->>P: newBalance = balance + interest
            P->>C: incrementProcessed()
            P->>W: write(output record)
        end
    end
    C->>C: printSummary()
```

### Error Recovery Flow

```mermaid
sequenceDiagram
    participant SB as Spring Batch
    participant S as Step
    participant SL as AccountSkipListener
    participant DL as Dead Letter Writer
    participant JR as JobRepository

    S->>S: process chunk
    alt FlatFileParseException
        S->>SL: onSkipInRead(item, error)
        SL->>DL: write(item)
        SL->>SL: incrementSkipped()
        Note over S: Continue (up to skipLimit=100)
    else I/O Error
        S->>JR: persist checkpoint
        S->>SB: FAILED status
        Note over SB: Restart resumes from last committed chunk
    end
```

## Components and Interfaces

### Component 1: InterestCalculationService

**Purpose**: Encapsulates COBOL paragraph `2100-CALC-INTEREST`. Applies the savings interest rate to account balances.

**Interface**:
```java
public interface InterestCalculationService {
    /**
     * COBOL: COMPUTE WS-INTEREST-AMT = AI-BALANCE * WS-INTEREST-RATE
     * Rate applied only to SAVINGS accounts; CHECKING returns ZERO.
     */
    BigDecimal calculate(AccountRecord account);
}
```

**Responsibilities**:
- Apply 3.25% interest rate to SAVINGS accounts
- Return ZERO for CHECKING accounts
- Use HALF_EVEN rounding with scale 2 (banker's rounding, matching COBOL COMP-3 semantics)

### Component 2: BalanceValidationService

**Purpose**: Encapsulates COBOL paragraph `2200-VALIDATE-BALANCE`. Validates account balance against minimum threshold.

**Interface**:
```java
public interface BalanceValidationService {
    /**
     * COBOL: IF AI-BALANCE < WS-MIN-BALANCE -> 'LB' ELSE -> 'OK'
     */
    ReturnCode validate(AccountRecord account);
}
```

**Responsibilities**:
- Compare account balance against configurable minimum balance (default 100.00)
- Return `LB` (low-balance) if below threshold, `OK` otherwise

### Component 3: AccountItemProcessor

**Purpose**: Replaces COBOL paragraph `2000-PROCESS-ACCOUNTS`. Orchestrates the per-record processing pipeline.

**Interface**:
```java
public interface AccountItemProcessor
        extends ItemProcessor<AccountRecord, AccountOutputRecord> {
    @Override
    AccountOutputRecord process(AccountRecord item) throws Exception;
}
```

**Responsibilities**:
- Increment read counter for every record
- Skip closed accounts (return SK code, increment skipped counter)
- Delegate to InterestCalculationService and BalanceValidationService for active accounts
- Compute new balance (balance + interest)
- Increment processed counter for active accounts

### Component 4: RunControlCounters

**Purpose**: Maps COBOL `WS-COUNTERS` working storage. Provides thread-safe operational counters.

**Interface**:
```java
@Component
public class RunControlCounters {
    public void incrementRead();
    public void incrementProcessed();
    public void incrementSkipped();
    public long totalRead();
    public long totalProcessed();
    public long totalSkipped();
    public void printSummary();
}
```

**Responsibilities**:
- Thread-safe counting via AtomicLong
- Summary logging at job completion (replaces COBOL DISPLAY statements)

### Component 5: AccountSkipListener

**Purpose**: Handles fault-tolerant skip events. Replaces COBOL ABEND behavior with graceful degradation.

**Interface**:
```java
@Component
public class AccountSkipListener
        implements SkipListener<AccountRecord, AccountOutputRecord> {
    void onSkipInProcess(AccountRecord item, Throwable t);
}
```

**Responsibilities**:
- Log skipped records with customer ID and reason
- Write skipped records to dead-letter file for audit
- Increment skipped counter


## Data Models

### AccountRecord (maps COBOL ACCT-IN-REC)

```java
public record AccountRecord(
    long   customerId,       // AI-CUST-ID    PIC 9(10)
    String lastName,         // AI-LAST-NAME  PIC X(20)
    String firstName,        // AI-FIRST-NAME PIC X(15)
    BigDecimal balance,      // AI-BALANCE    PIC S9(11)V99 COMP-3
    AccountType accountType, // AI-ACCT-TYPE  88 TYPE-SAVINGS / TYPE-CHECKING
    AccountStatus status     // AI-STATUS     88 STATUS-ACTIVE / STATUS-CLOSED
) {}

public enum AccountType  { SAVINGS, CHECKING }
public enum AccountStatus { ACTIVE, CLOSED }
```

### AccountOutputRecord (maps COBOL ACCT-OUT-REC)

```java
public record AccountOutputRecord(
    long       customerId,   // AO-CUST-ID
    BigDecimal newBalance,   // AO-NEW-BALANCE
    BigDecimal interestAmt,  // AO-INTEREST
    ReturnCode returnCode    // AO-RETURN-CODE
) {}

public enum ReturnCode { OK, LB, SK }  // OK=ok, LB=low-balance, SK=skipped
```

### COBOL-to-Java Data Mapping

| COBOL Item | COBOL Picture | Java Type | Notes |
|---|---|---|---|
| AI-CUST-ID | PIC 9(10) | `long` | 10-digit unsigned integer |
| AI-LAST-NAME | PIC X(20) | `String` | Trimmed on read |
| AI-FIRST-NAME | PIC X(15) | `String` | Trimmed on read |
| AI-BALANCE | PIC S9(11)V99 COMP-3 | `BigDecimal(2)` | HALF_EVEN rounding; COMP-3 packed decimal |
| AI-ACCT-TYPE | 88 SA/CH | `AccountType` enum | SAVINGS \| CHECKING |
| AI-STATUS | 88 A/C | `AccountStatus` enum | ACTIVE \| CLOSED |
| WS-INTEREST-RATE | PIC V9(4) VALUE .0325 | `BigDecimal("0.0325")` | Constant; injectable via @Value |
| WS-MIN-BALANCE | PIC 9(9)V99 VALUE 100.00 | `BigDecimal("100.00")` | Configurable via application.yml |
| WS-TOTAL-READ | PIC 9(7) | `AtomicLong` | Thread-safe counter |
| WS-TOTAL-PROC | PIC 9(7) | `AtomicLong` | Thread-safe counter |
| WS-TOTAL-ERR | PIC 9(7) | `AtomicLong` | Thread-safe counter |
| AO-RETURN-CODE | PIC XX OK/LB/SK | `ReturnCode` enum | OK \| LB \| SK |

**Validation Rules**:
- `customerId` must be a positive 10-digit number (1–9999999999)
- `balance` uses scale 2 with HALF_EVEN rounding to match COBOL COMP-3 semantics
- `lastName` and `firstName` are trimmed from fixed-width COBOL fields on read
- `accountType` and `status` map from COBOL level-88 condition names

## Key Functions with Formal Specifications

### Function 1: InterestCalculationServiceImpl.calculate()

```java
@Service
public class InterestCalculationServiceImpl implements InterestCalculationService {

    private static final BigDecimal SAVINGS_RATE =
        new BigDecimal("0.0325");  // WS-INTEREST-RATE PIC V9(4) VALUE .0325

    @Override
    public BigDecimal calculate(AccountRecord account) {
        if (account.accountType() == AccountType.SAVINGS) {
            return account.balance()
                .multiply(SAVINGS_RATE)
                .setScale(2, RoundingMode.HALF_EVEN);
        }
        return BigDecimal.ZERO;
    }
}
```

**Preconditions:**
- `account` is non-null
- `account.balance()` is a valid BigDecimal with scale ≤ 2
- `account.accountType()` is either SAVINGS or CHECKING

**Postconditions:**
- If `accountType == SAVINGS`: returns `balance * 0.0325` rounded to scale 2 with HALF_EVEN
- If `accountType == CHECKING`: returns `BigDecimal.ZERO`
- Return value is always non-negative when input balance is non-negative
- No side effects on input record

**Loop Invariants:** N/A

### Function 2: BalanceValidationServiceImpl.validate()

```java
@Service
public class BalanceValidationServiceImpl implements BalanceValidationService {

    private static final BigDecimal MIN_BALANCE =
        new BigDecimal("100.00");  // WS-MIN-BALANCE PIC 9(9)V99 VALUE 100.00

    @Override
    public ReturnCode validate(AccountRecord account) {
        return account.balance().compareTo(MIN_BALANCE) < 0
            ? ReturnCode.LB
            : ReturnCode.OK;
    }
}
```

**Preconditions:**
- `account` is non-null
- `account.balance()` is a valid BigDecimal

**Postconditions:**
- Returns `ReturnCode.LB` if and only if `balance < 100.00`
- Returns `ReturnCode.OK` if and only if `balance >= 100.00`
- Never returns `ReturnCode.SK` (that code is only assigned by the processor)
- No side effects on input record

**Loop Invariants:** N/A

### Function 3: AccountItemProcessorImpl.process()

```java
@Component
public class AccountItemProcessorImpl implements AccountItemProcessor {

    private final InterestCalculationService interestSvc;
    private final BalanceValidationService   validationSvc;
    private final RunControlCounters         counters;

    @Override
    public AccountOutputRecord process(AccountRecord item) {
        counters.incrementRead();
        if (item.status() != AccountStatus.ACTIVE) {
            counters.incrementSkipped();
            return new AccountOutputRecord(
                item.customerId(), item.balance(),
                BigDecimal.ZERO, ReturnCode.SK);
        }
        BigDecimal interest   = interestSvc.calculate(item);
        ReturnCode returnCode = validationSvc.validate(item);
        BigDecimal newBalance = item.balance().add(interest);
        counters.incrementProcessed();
        return new AccountOutputRecord(
            item.customerId(), newBalance, interest, returnCode);
    }
}
```

**Preconditions:**
- `item` is non-null and well-formed (valid customerId, balance, accountType, status)
- `interestSvc`, `validationSvc`, and `counters` are injected and non-null

**Postconditions:**
- `counters.totalRead()` is incremented by exactly 1
- If `item.status() != ACTIVE`: `counters.totalSkipped()` incremented by 1, returns record with `ReturnCode.SK`, `interestAmt = ZERO`, `newBalance = original balance`
- If `item.status() == ACTIVE`: `counters.totalProcessed()` incremented by 1, returns record with computed interest, newBalance = balance + interest, and returnCode from validation
- `counters.totalRead() == counters.totalProcessed() + counters.totalSkipped()` (invariant across all calls)
- Output `customerId` always equals input `customerId`

**Loop Invariants:**
- Across the chunk processing loop: `totalRead == totalProcessed + totalSkipped` holds after every record


## Algorithmic Pseudocode

### Main Processing Algorithm (maps COBOL 2000-PROCESS-ACCOUNTS)

```pascal
ALGORITHM processAccountRecord(item)
INPUT: item of type AccountRecord
OUTPUT: result of type AccountOutputRecord

BEGIN
  counters.incrementRead()

  IF item.status ≠ ACTIVE THEN
    counters.incrementSkipped()
    RETURN AccountOutputRecord(
      customerId  = item.customerId,
      newBalance  = item.balance,
      interestAmt = ZERO,
      returnCode  = SK
    )
  END IF

  interest   ← interestSvc.calculate(item)
  returnCode ← validationSvc.validate(item)
  newBalance ← item.balance + interest

  counters.incrementProcessed()

  RETURN AccountOutputRecord(
    customerId  = item.customerId,
    newBalance  = newBalance,
    interestAmt = interest,
    returnCode  = returnCode
  )
END
```

**Preconditions:**
- item is non-null and well-formed
- All service dependencies are initialized

**Postconditions:**
- totalRead incremented by exactly 1
- Either totalProcessed or totalSkipped incremented by exactly 1
- totalRead == totalProcessed + totalSkipped (invariant)

### Interest Calculation Algorithm (maps COBOL 2100-CALC-INTEREST)

```pascal
ALGORITHM calculateInterest(account)
INPUT: account of type AccountRecord
OUTPUT: interestAmt of type BigDecimal

BEGIN
  IF account.accountType = SAVINGS THEN
    interestAmt ← account.balance × SAVINGS_RATE
    interestAmt ← ROUND(interestAmt, scale=2, mode=HALF_EVEN)
    RETURN interestAmt
  ELSE
    RETURN ZERO
  END IF
END
```

**Preconditions:**
- account.balance is a valid decimal with scale ≤ 2
- SAVINGS_RATE = 0.0325

**Postconditions:**
- Result scale is exactly 2
- Result ≥ 0 when balance ≥ 0

### Balance Validation Algorithm (maps COBOL 2200-VALIDATE-BALANCE)

```pascal
ALGORITHM validateBalance(account)
INPUT: account of type AccountRecord
OUTPUT: returnCode of type ReturnCode

BEGIN
  IF account.balance < MIN_BALANCE THEN
    RETURN LB
  ELSE
    RETURN OK
  END IF
END
```

**Preconditions:**
- MIN_BALANCE = 100.00

**Postconditions:**
- Returns LB if and only if balance < 100.00
- Returns OK if and only if balance ≥ 100.00

### Batch Job Orchestration Algorithm

```pascal
ALGORITHM runAccountProcessingJob(inputFile, outputFile)
INPUT: inputFile path, outputFile path
OUTPUT: JobExecution with status

BEGIN
  reader ← FlatFileItemReader(inputFile, AccountRecord mapping)
  writer ← FlatFileItemWriter(outputFile, AccountOutputRecord format)

  step ← Step("processAccountsStep")
    .chunk(500)
    .reader(reader)
    .processor(accountItemProcessor)
    .writer(writer)
    .faultTolerant()
    .skip(FlatFileParseException, limit=100)

  job ← Job("accountProcessingJob")
    .start(step)
    .listener(runControlListener)

  execution ← jobLauncher.run(job)

  ASSERT execution.status ∈ {COMPLETED, FAILED}
  IF execution.status = COMPLETED THEN
    counters.printSummary()
  END IF

  RETURN execution
END
```

**Preconditions:**
- inputFile exists and is readable
- outputFile path is writable
- JobRepository is available (H2 for dev, PostgreSQL for prod)

**Postconditions:**
- If COMPLETED: all records processed, output file written, counters printed
- If FAILED: checkpoint persisted, job restartable from last committed chunk

## Batch Job Configuration

```java
@Configuration
public class AccountProcessingJobConfig {

    @Bean
    public FlatFileItemReader<AccountRecord> accountReader(
            @Value("${job.input.file}") Resource resource) { ... }

    @Bean
    public FlatFileItemWriter<AccountOutputRecord> accountWriter(
            @Value("${job.output.file}") Resource resource) { ... }

    @Bean
    public Step processAccountsStep(...) {
        return stepBuilderFactory
            .get("processAccountsStep")
            .<AccountRecord, AccountOutputRecord>chunk(500)
            .reader(accountReader(null))
            .processor(processor)
            .writer(accountWriter(null))
            .faultTolerant()
            .skip(FlatFileParseException.class).skipLimit(100)
            .build();
    }

    @Bean
    public Job accountProcessingJob(Step processAccountsStep) {
        return jobBuilderFactory
            .get("accountProcessingJob")
            .start(processAccountsStep)
            .listener(runControlListener)
            .build();
    }
}
```

## Example Usage

```java
// Example 1: Processing a savings account with interest
AccountRecord savings = new AccountRecord(
    1L, "Smith", "John",
    new BigDecimal("10000.00"), AccountType.SAVINGS, AccountStatus.ACTIVE);
AccountOutputRecord result = processor.process(savings);
// result: customerId=1, newBalance=10325.00, interestAmt=325.00, returnCode=OK

// Example 2: Processing a checking account (no interest)
AccountRecord checking = new AccountRecord(
    2L, "Doe", "Jane",
    new BigDecimal("5000.00"), AccountType.CHECKING, AccountStatus.ACTIVE);
AccountOutputRecord result2 = processor.process(checking);
// result2: customerId=2, newBalance=5000.00, interestAmt=0.00, returnCode=OK

// Example 3: Skipping a closed account
AccountRecord closed = new AccountRecord(
    3L, "Brown", "Bob",
    new BigDecimal("200.00"), AccountType.SAVINGS, AccountStatus.CLOSED);
AccountOutputRecord result3 = processor.process(closed);
// result3: customerId=3, newBalance=200.00, interestAmt=0.00, returnCode=SK

// Example 4: Low-balance flagging
AccountRecord lowBal = new AccountRecord(
    4L, "Lee", "Amy",
    new BigDecimal("50.00"), AccountType.SAVINGS, AccountStatus.ACTIVE);
AccountOutputRecord result4 = processor.process(lowBal);
// result4: customerId=4, newBalance=51.63, interestAmt=1.63, returnCode=LB
```



## Correctness Properties

*A property is a characteristic or behavior that should hold true across all valid executions of a system — essentially, a formal statement about what the system should do. Properties serve as the bridge between human-readable specifications and machine-verifiable correctness guarantees.*

### Property 1: Interest calculation correctness

*For any* AccountRecord, if the accountType is SAVINGS then the InterestCalculationService shall return `balance * 0.0325` rounded to scale 2 with HALF_EVEN, and if the accountType is CHECKING then it shall return BigDecimal.ZERO. In both cases the result shall be non-negative when the input balance is non-negative.

**Validates: Requirements 1.1, 1.2, 1.3**

### Property 2: Balance validation threshold partitioning

*For any* AccountRecord, the BalanceValidationService shall return ReturnCode LB if and only if the balance is less than 100.00, and ReturnCode OK if and only if the balance is greater than or equal to 100.00. The return value shall always be in the set {OK, LB}.

**Validates: Requirements 2.1, 2.2, 2.3**

### Property 3: Closed account skip processing

*For any* AccountRecord with status CLOSED, the AccountItemProcessor shall return an AccountOutputRecord where customerId equals the input customerId, newBalance equals the original balance, interestAmt is ZERO, and returnCode is SK, and shall increment the totalSkipped counter by 1.

**Validates: Requirements 3.2, 3.4**

### Property 4: Active account processing pipeline

*For any* AccountRecord with status ACTIVE, the AccountItemProcessor shall return an AccountOutputRecord where customerId equals the input customerId, newBalance equals balance plus the interest computed by InterestCalculationService, interestAmt equals the computed interest, and returnCode equals the result of BalanceValidationService, and shall increment the totalProcessed counter by 1.

**Validates: Requirements 3.3, 3.4**

### Property 5: Counter invariant

*For any* sequence of AccountRecords processed by the AccountItemProcessor, after each record is processed the invariant `totalRead == totalProcessed + totalSkipped` shall hold, and totalRead shall have increased by exactly 1.

**Validates: Requirements 3.1, 3.5, 4.3**

### Property 6: Thread-safe counter operations

*For any* set of concurrent increment operations on RunControlCounters, the final counter values shall equal the total number of increments performed, with no lost updates.

**Validates: Requirement 4.1**

### Property 7: Input/Output record round-trip

*For any* valid AccountRecord, writing it to fixed-format output and reading it back shall produce an equivalent AccountRecord with customerId preserved, names trimmed, balance at scale 2, and correct enum mappings.

**Validates: Requirements 5.1, 5.2, 5.3, 6.1**
