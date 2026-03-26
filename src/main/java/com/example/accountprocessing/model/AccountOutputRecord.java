package com.example.accountprocessing.model;

import java.math.BigDecimal;

/**
 * Maps COBOL ACCT-OUT-REC. Represents a processed output account record.
 */
public record AccountOutputRecord(
    long customerId,           // AO-CUST-ID
    BigDecimal newBalance,     // AO-NEW-BALANCE
    BigDecimal interestAmt,    // AO-INTEREST
    ReturnCode returnCode      // AO-RETURN-CODE
) {}
