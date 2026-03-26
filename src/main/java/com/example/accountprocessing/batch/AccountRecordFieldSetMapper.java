package com.example.accountprocessing.batch;

import com.example.accountprocessing.model.AccountRecord;
import com.example.accountprocessing.model.AccountStatus;
import com.example.accountprocessing.model.AccountType;
import org.springframework.batch.item.file.mapping.FieldSetMapper;
import org.springframework.batch.item.file.transform.FieldSet;
import org.springframework.batch.item.file.FlatFileParseException;
import org.springframework.validation.BindException;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Maps fixed-width tokenized fields from COBOL ACCT-IN-REC to AccountRecord.
 * Validates each field per COBOL PIC definitions and throws FlatFileParseException
 * on any validation failure.
 */
public class AccountRecordFieldSetMapper implements FieldSetMapper<AccountRecord> {

    private static final long MAX_CUSTOMER_ID = 9_999_999_999L;

    @Override
    public AccountRecord mapFieldSet(FieldSet fieldSet) throws BindException {
        String rawLine = reconstructRawLine(fieldSet);
        int lineNumber = 0; // not available from FieldSet; FlatFileParseException wraps it

        try {
            long customerId = parseCustomerId(fieldSet.readString("customerId"));
            String lastName = parseName(fieldSet.readString("lastName"), "lastName");
            String firstName = parseName(fieldSet.readString("firstName"), "firstName");
            BigDecimal balance = parseBalance(fieldSet.readString("balance"));
            AccountType accountType = parseAccountType(fieldSet.readString("accountType"));
            AccountStatus status = parseAccountStatus(fieldSet.readString("status"));

            return new AccountRecord(customerId, lastName, firstName, balance, accountType, status);
        } catch (FlatFileParseException e) {
            throw e;
        } catch (Exception e) {
            throw new FlatFileParseException(
                    "Failed to parse account record: " + e.getMessage(), e, rawLine, lineNumber);
        }
    }

    private long parseCustomerId(String raw) {
        String trimmed = raw.trim();
        long value;
        try {
            value = Long.parseLong(trimmed);
        } catch (NumberFormatException e) {
            throw new FlatFileParseException(
                    "customerId is non-numeric: '" + trimmed + "'", trimmed, 0);
        }
        if (value < 1 || value > MAX_CUSTOMER_ID) {
            throw new FlatFileParseException(
                    "customerId out of range (1-9999999999): " + value, trimmed, 0);
        }
        return value;
    }

    private String parseName(String raw, String fieldName) {
        String trimmed = raw.stripTrailing();
        if (trimmed.isEmpty()) {
            throw new FlatFileParseException(
                    fieldName + " is empty after trimming", raw, 0);
        }
        return trimmed;
    }

    private BigDecimal parseBalance(String raw) {
        String trimmed = raw.trim();
        try {
            // The flat file stores balance as text with implied decimal.
            // Format: S9(11)V99 represented as 14 chars, e.g. "+00000010000.00" or "00000010000.00"
            // We accept both formats: with explicit decimal point or as integer with implied decimal.
            BigDecimal value;
            if (trimmed.contains(".")) {
                value = new BigDecimal(trimmed);
            } else {
                // Implied decimal: last 2 digits are cents
                value = new BigDecimal(trimmed).movePointLeft(2);
            }
            return value.setScale(2, RoundingMode.HALF_EVEN);
        } catch (NumberFormatException e) {
            throw new FlatFileParseException(
                    "balance is not a valid number: '" + trimmed + "'", trimmed, 0);
        }
    }

    private AccountType parseAccountType(String raw) {
        String trimmed = raw.trim();
        return switch (trimmed) {
            case "SA" -> AccountType.SAVINGS;
            case "CH" -> AccountType.CHECKING;
            default -> throw new FlatFileParseException(
                    "Invalid accountType: '" + trimmed + "'. Expected 'SA' or 'CH'", trimmed, 0);
        };
    }

    private AccountStatus parseAccountStatus(String raw) {
        String trimmed = raw.trim();
        return switch (trimmed) {
            case "A", "AC" -> AccountStatus.ACTIVE;
            case "C", "CL" -> AccountStatus.CLOSED;
            default -> throw new FlatFileParseException(
                    "Invalid status: '" + trimmed + "'. Expected 'A'/'AC' or 'C'/'CL'", trimmed, 0);
        };
    }

    private String reconstructRawLine(FieldSet fieldSet) {
        try {
            String[] values = fieldSet.getValues();
            return String.join("", values);
        } catch (Exception e) {
            return "<unable to reconstruct>";
        }
    }
}
