package com.example.accountprocessing.service;

import com.example.accountprocessing.model.AccountRecord;
import com.example.accountprocessing.model.ReturnCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

/**
 * Implements COBOL paragraph 2200-VALIDATE-BALANCE.
 * Validates account balance against the configured minimum balance threshold.
 */
@Service
public class BalanceValidationServiceImpl implements BalanceValidationService {

    private final BigDecimal minBalance;

    public BalanceValidationServiceImpl(
            @Value("${batch.account.processing.min-balance}") BigDecimal minBalance) {
        this.minBalance = minBalance;
    }

    @Override
    public ReturnCode validate(AccountRecord account) {
        if (account == null) {
            throw new IllegalArgumentException("AccountRecord must not be null");
        }
        if (account.balance() == null) {
            throw new IllegalArgumentException("AccountRecord balance must not be null");
        }
        return account.balance().compareTo(minBalance) < 0
                ? ReturnCode.LB
                : ReturnCode.OK;
    }
}
