package com.example.accountprocessing.batch;

import com.example.accountprocessing.model.AccountOutputRecord;
import com.example.accountprocessing.model.AccountRecord;
import com.example.accountprocessing.model.AccountStatus;
import com.example.accountprocessing.model.ReturnCode;
import com.example.accountprocessing.service.BalanceValidationService;
import com.example.accountprocessing.service.InterestCalculationService;
import org.springframework.batch.item.ItemProcessor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Replaces COBOL paragraph 2000-PROCESS-ACCOUNTS.
 * Orchestrates per-record processing: interest calculation, balance validation,
 * and run-control counter management.
 */
@Component
public class AccountItemProcessorImpl implements ItemProcessor<AccountRecord, AccountOutputRecord> {

    private final InterestCalculationService interestSvc;
    private final BalanceValidationService validationSvc;
    private final RunControlCounters counters;

    public AccountItemProcessorImpl(InterestCalculationService interestSvc,
                                    BalanceValidationService validationSvc,
                                    RunControlCounters counters) {
        this.interestSvc = interestSvc;
        this.validationSvc = validationSvc;
        this.counters = counters;
    }

    @Override
    public AccountOutputRecord process(AccountRecord item) throws Exception {
        counters.incrementRead();

        if (item.status() != AccountStatus.ACTIVE) {
            counters.incrementSkipped();
            return new AccountOutputRecord(
                    item.customerId(),
                    item.balance(),
                    BigDecimal.ZERO,
                    ReturnCode.SK);
        }

        BigDecimal interest = interestSvc.calculate(item);
        ReturnCode returnCode = validationSvc.validate(item);
        BigDecimal newBalance = item.balance().add(interest)
                .setScale(2, RoundingMode.HALF_EVEN);

        counters.incrementProcessed();

        return new AccountOutputRecord(
                item.customerId(),
                newBalance,
                interest,
                returnCode);
    }
}
