package com.example.accountprocessing.service;

import com.example.accountprocessing.model.AccountRecord;

import java.math.BigDecimal;

/**
 * Encapsulates COBOL paragraph 2100-CALC-INTEREST.
 * Applies the savings interest rate to account balances.
 */
public interface InterestCalculationService {

    /**
     * COBOL: COMPUTE WS-INTEREST-AMT = AI-BALANCE * WS-INTEREST-RATE
     * Rate applied only to SAVINGS accounts; CHECKING returns ZERO.
     *
     * @param account the account record to calculate interest for
     * @return the calculated interest amount at scale 2 with HALF_EVEN rounding
     * @throws IllegalArgumentException if account is null
     */
    BigDecimal calculate(AccountRecord account);
}
