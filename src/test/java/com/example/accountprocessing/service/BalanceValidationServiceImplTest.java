package com.example.accountprocessing.service;

import com.example.accountprocessing.model.AccountRecord;
import com.example.accountprocessing.model.AccountStatus;
import com.example.accountprocessing.model.AccountType;
import com.example.accountprocessing.model.ReturnCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BalanceValidationServiceImplTest {

    private BalanceValidationService service;

    @BeforeEach
    void setUp() {
        service = new BalanceValidationServiceImpl(new BigDecimal("100.00"));
    }

    @Test
    void balanceBelowMinimum_returnsLB() {
        AccountRecord account = new AccountRecord(
                1L, "Smith", "John",
                new BigDecimal("50.00"), AccountType.SAVINGS, AccountStatus.ACTIVE);
        assertThat(service.validate(account)).isEqualTo(ReturnCode.LB);
    }

    @Test
    void balanceExactlyAtMinimum_returnsOK() {
        AccountRecord account = new AccountRecord(
                2L, "Doe", "Jane",
                new BigDecimal("100.00"), AccountType.CHECKING, AccountStatus.ACTIVE);
        assertThat(service.validate(account)).isEqualTo(ReturnCode.OK);
    }

    @Test
    void balanceJustBelowMinimum_returnsLB() {
        AccountRecord account = new AccountRecord(
                3L, "Brown", "Bob",
                new BigDecimal("99.99"), AccountType.SAVINGS, AccountStatus.ACTIVE);
        assertThat(service.validate(account)).isEqualTo(ReturnCode.LB);
    }

    @Test
    void balanceAboveMinimum_returnsOK() {
        AccountRecord account = new AccountRecord(
                4L, "Lee", "Amy",
                new BigDecimal("10000.00"), AccountType.SAVINGS, AccountStatus.ACTIVE);
        assertThat(service.validate(account)).isEqualTo(ReturnCode.OK);
    }

    @Test
    void nullAccount_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> service.validate(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("null");
    }

    @Test
    void nullBalance_throwsIllegalArgumentException() {
        AccountRecord account = new AccountRecord(
                5L, "Park", "Sue",
                null, AccountType.SAVINGS, AccountStatus.ACTIVE);
        assertThatThrownBy(() -> service.validate(account))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("null");
    }
}
