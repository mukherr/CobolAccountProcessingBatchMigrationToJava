package com.example.accountprocessing.batch;

import com.example.accountprocessing.model.AccountOutputRecord;
import com.example.accountprocessing.model.ReturnCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class AccountOutputLineAggregatorTest {

    private AccountOutputLineAggregator aggregator;

    @BeforeEach
    void setUp() {
        aggregator = new AccountOutputLineAggregator();
    }

    @Test
    void activeSavingsAccount_formatsCorrectly() {
        // Req 10.2: ACTIVE SAVINGS 10000.00 → newBalance 10325.00, interest 325.00, OK
        AccountOutputRecord record = new AccountOutputRecord(
                1L, new BigDecimal("10325.00"), new BigDecimal("325.00"), ReturnCode.OK);

        String line = aggregator.aggregate(record);

        assertEquals(40, line.length());
        assertEquals("0000000001", line.substring(0, 10));   // customerId
        assertEquals("00000010325.00", line.substring(10, 24)); // newBalance
        assertEquals("00000000325.00", line.substring(24, 38)); // interestAmt
        assertEquals("OK", line.substring(38, 40));             // returnCode
    }

    @Test
    void activeCheckingAccount_formatsCorrectly() {
        // Req 10.3: ACTIVE CHECKING 5000.00 → newBalance 5000.00, interest 0.00, OK
        AccountOutputRecord record = new AccountOutputRecord(
                2L, new BigDecimal("5000.00"), new BigDecimal("0.00"), ReturnCode.OK);

        String line = aggregator.aggregate(record);

        assertEquals(40, line.length());
        assertEquals("0000000002", line.substring(0, 10));
        assertEquals("00000005000.00", line.substring(10, 24));
        assertEquals("00000000000.00", line.substring(24, 38));
        assertEquals("OK", line.substring(38, 40));
    }

    @Test
    void closedAccount_formatsCorrectly() {
        // Req 10.4: CLOSED 200.00 → newBalance 200.00, interest 0.00, SK
        AccountOutputRecord record = new AccountOutputRecord(
                3L, new BigDecimal("200.00"), new BigDecimal("0.00"), ReturnCode.SK);

        String line = aggregator.aggregate(record);

        assertEquals(40, line.length());
        assertEquals("0000000003", line.substring(0, 10));
        assertEquals("00000000200.00", line.substring(10, 24));
        assertEquals("00000000000.00", line.substring(24, 38));
        assertEquals("SK", line.substring(38, 40));
    }

    @Test
    void lowBalanceSavingsAccount_formatsCorrectly() {
        // Req 10.5: ACTIVE SAVINGS 50.00 → newBalance 51.63, interest 1.63, LB
        AccountOutputRecord record = new AccountOutputRecord(
                4L, new BigDecimal("51.63"), new BigDecimal("1.63"), ReturnCode.LB);

        String line = aggregator.aggregate(record);

        assertEquals(40, line.length());
        assertEquals("0000000004", line.substring(0, 10));
        assertEquals("00000000051.63", line.substring(10, 24));
        assertEquals("00000000001.63", line.substring(24, 38));
        assertEquals("LB", line.substring(38, 40));
    }

    @Test
    void largeCustomerId_formatsCorrectly() {
        AccountOutputRecord record = new AccountOutputRecord(
                9999999999L, new BigDecimal("0.00"), new BigDecimal("0.00"), ReturnCode.OK);

        String line = aggregator.aggregate(record);

        assertEquals("9999999999", line.substring(0, 10));
    }

    @Test
    void largeBalance_formatsCorrectly() {
        AccountOutputRecord record = new AccountOutputRecord(
                1L, new BigDecimal("99999999999.99"), new BigDecimal("0.00"), ReturnCode.OK);

        String line = aggregator.aggregate(record);

        assertEquals(40, line.length());
        assertEquals("99999999999.99", line.substring(10, 24));
    }

    @Test
    void recordLength_alwaysForty() {
        AccountOutputRecord record = new AccountOutputRecord(
                1L, new BigDecimal("0.00"), new BigDecimal("0.00"), ReturnCode.SK);

        assertEquals(40, aggregator.aggregate(record).length());
    }

    @Test
    void formatDecimal_zeroPadsCorrectly() {
        assertEquals("00000000000.00", AccountOutputLineAggregator.formatDecimal(BigDecimal.ZERO));
        assertEquals("00000000001.00", AccountOutputLineAggregator.formatDecimal(new BigDecimal("1")));
        assertEquals("00000000100.00", AccountOutputLineAggregator.formatDecimal(new BigDecimal("100.00")));
    }
}
