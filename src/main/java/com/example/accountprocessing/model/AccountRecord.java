package com.example.accountprocessing.model;

import java.math.BigDecimal;

/**
 * Maps COBOL ACCT-IN-REC. Represents an input account record.
 */
public record AccountRecord(
    long customerId,           // AI-CUST-ID    PIC 9(10)
    String lastName,           // AI-LAST-NAME  PIC X(20)
    String firstName,          // AI-FIRST-NAME PIC X(15)
    BigDecimal balance,        // AI-BALANCE    PIC S9(11)V99 COMP-3
    AccountType accountType,   // AI-ACCT-TYPE  88 TYPE-SAVINGS / TYPE-CHECKING
    AccountStatus status       // AI-STATUS     88 STATUS-ACTIVE / STATUS-CLOSED
) {}
