package com.example.accountprocessing.service;

import com.example.accountprocessing.model.AccountRecord;
import com.example.accountprocessing.model.AccountType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Implements COBOL paragraph 2100-CALC-INTEREST.
 * Applies the configured interest rate to SAVINGS account balances.
 * CHECKING accounts always return ZERO interest.
 */
@Service
public class InterestCalculationServiceImpl implements InterestCalculationService {

    private final BigDecimal interestRate;

    public InterestCalculationServiceImpl(
            @Value("${batch.account.processing.interest-rate}") BigDecimal interestRate) {
        this.interestRate = interestRate;
    }

    @Override
    public BigDecimal calculate(AccountRecord account) {
        if (account == null) {
            throw new IllegalArgumentException("AccountRecord must not be null");
        }
        if (account.accountType() == AccountType.SAVINGS) {
            return account.balance()
                    .multiply(interestRate)
                    .setScale(2, RoundingMode.HALF_EVEN);
        }
        return BigDecimal.ZERO.setScale(2);
    }
}
