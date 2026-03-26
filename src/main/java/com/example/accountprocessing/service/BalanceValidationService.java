package com.example.accountprocessing.service;

import com.example.accountprocessing.model.AccountRecord;
import com.example.accountprocessing.model.ReturnCode;

/**
 * Encapsulates COBOL paragraph 2200-VALIDATE-BALANCE.
 * Validates account balance against minimum threshold.
 */
public interface BalanceValidationService {

    /**
     * COBOL: IF AI-BALANCE < WS-MIN-BALANCE -> 'LB' ELSE -> 'OK'
     *
     * @param account the account record to validate
     * @return ReturnCode.LB if balance is below minimum, ReturnCode.OK otherwise
     * @throws IllegalArgumentException if account is null or account balance is null
     */
    ReturnCode validate(AccountRecord account);
}
