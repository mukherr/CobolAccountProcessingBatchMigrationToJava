package com.example.accountprocessing.batch;

import com.example.accountprocessing.model.AccountOutputRecord;
import org.springframework.batch.item.file.transform.LineAggregator;

import java.math.BigDecimal;

/**
 * Custom LineAggregator that formats AccountOutputRecord into a fixed-width
 * line matching the COBOL ACCT-OUT-REC layout.
 *
 * Output record layout (40 chars total):
 *   Positions  1-10: AO-CUST-ID       PIC 9(10)       10 chars, zero-padded
 *   Positions 11-24: AO-NEW-BALANCE   PIC S9(11)V99   14 chars, zero-padded with explicit decimal
 *   Positions 25-38: AO-INTEREST      PIC S9(11)V99   14 chars, zero-padded with explicit decimal
 *   Positions 39-40: AO-RETURN-CODE   PIC XX          2 chars (OK, LB, SK)
 */
public class AccountOutputLineAggregator implements LineAggregator<AccountOutputRecord> {

    @Override
    public String aggregate(AccountOutputRecord record) {
        StringBuilder sb = new StringBuilder(40);

        // customerId: 10 chars, zero-padded (PIC 9(10))
        sb.append(String.format("%010d", record.customerId()));

        // newBalance: 14 chars, S9(11)V99 with explicit decimal point
        sb.append(formatDecimal(record.newBalance()));

        // interestAmt: 14 chars, S9(11)V99 with explicit decimal point
        sb.append(formatDecimal(record.interestAmt()));

        // returnCode: 2 chars
        sb.append(String.format("%-2s", record.returnCode().name()));

        return sb.toString();
    }

    /**
     * Formats a BigDecimal into a 14-character fixed-width string matching
     * COBOL PIC S9(11)V99 with explicit decimal point.
     * Format: 11 integer digits + '.' + 2 fractional digits = 14 chars.
     * Zero-padded on the left for integer part.
     */
    static String formatDecimal(BigDecimal value) {
        BigDecimal scaled = value.setScale(2, java.math.RoundingMode.HALF_EVEN);
        BigDecimal abs = scaled.abs();

        long unscaled = abs.movePointRight(2).longValueExact();
        long integerPart = unscaled / 100;
        long fractionalPart = unscaled % 100;

        return String.format("%011d.%02d", integerPart, fractionalPart);
    }
}
