package com.example.accountprocessing.batch;

import com.example.accountprocessing.model.AccountRecord;
import com.example.accountprocessing.model.AccountStatus;
import com.example.accountprocessing.model.AccountType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.batch.item.file.FlatFileParseException;
import org.springframework.batch.item.file.transform.DefaultFieldSet;
import org.springframework.batch.item.file.transform.FieldSet;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class AccountRecordFieldSetMapperTest {

    private AccountRecordFieldSetMapper mapper;
    private static final String[] FIELD_NAMES =
            {"customerId", "lastName", "firstName", "balance", "accountType", "status"};

    @BeforeEach
    void setUp() {
        mapper = new AccountRecordFieldSetMapper();
    }

    private FieldSet fieldSet(String custId, String last, String first,
                              String balance, String type, String status) {
        return new DefaultFieldSet(
                new String[]{custId, last, first, balance, type, status}, FIELD_NAMES);
    }

    @Test
    void validSavingsActiveRecord() throws Exception {
        FieldSet fs = fieldSet("0000000001", "Smith               ", "John           ",
                "00000010000.00", "SA", "A ");
        AccountRecord rec = mapper.mapFieldSet(fs);

        assertEquals(1L, rec.customerId());
        assertEquals("Smith", rec.lastName());
        assertEquals("John", rec.firstName());
        assertEquals(new BigDecimal("10000.00"), rec.balance());
        assertEquals(AccountType.SAVINGS, rec.accountType());
        assertEquals(AccountStatus.ACTIVE, rec.status());
    }

    @Test
    void validCheckingClosedRecord() throws Exception {
        FieldSet fs = fieldSet("9999999999", "Doe                 ", "Jane           ",
                "00000005000.00", "CH", "C ");
        AccountRecord rec = mapper.mapFieldSet(fs);

        assertEquals(9999999999L, rec.customerId());
        assertEquals("Doe", rec.lastName());
        assertEquals("Jane", rec.firstName());
        assertEquals(new BigDecimal("5000.00"), rec.balance());
        assertEquals(AccountType.CHECKING, rec.accountType());
        assertEquals(AccountStatus.CLOSED, rec.status());
    }

    @Test
    void statusAC_mapsToActive() throws Exception {
        FieldSet fs = fieldSet("0000000010", "Test                ", "User           ",
                "00000000100.00", "SA", "AC");
        AccountRecord rec = mapper.mapFieldSet(fs);
        assertEquals(AccountStatus.ACTIVE, rec.status());
    }

    @Test
    void statusCL_mapsToClosed() throws Exception {
        FieldSet fs = fieldSet("0000000010", "Test                ", "User           ",
                "00000000100.00", "CH", "CL");
        AccountRecord rec = mapper.mapFieldSet(fs);
        assertEquals(AccountStatus.CLOSED, rec.status());
    }

    @Test
    void negativeBalance() throws Exception {
        FieldSet fs = fieldSet("0000000005", "Lee                 ", "Amy            ",
                "-0000000050.25", "SA", "A ");
        AccountRecord rec = mapper.mapFieldSet(fs);
        assertEquals(new BigDecimal("-50.25"), rec.balance());
    }

    @Test
    void balanceWithImpliedDecimal() throws Exception {
        FieldSet fs = fieldSet("0000000005", "Lee                 ", "Amy            ",
                "00000001000000", "SA", "A ");
        AccountRecord rec = mapper.mapFieldSet(fs);
        assertEquals(new BigDecimal("10000.00"), rec.balance());
    }

    @Test
    void nonNumericCustomerId_throwsFlatFileParseException() {
        FieldSet fs = fieldSet("ABCDEFGHIJ", "Smith               ", "John           ",
                "00000010000.00", "SA", "A ");
        assertThrows(FlatFileParseException.class, () -> mapper.mapFieldSet(fs));
    }

    @Test
    void zeroCustomerId_throwsFlatFileParseException() {
        FieldSet fs = fieldSet("0000000000", "Smith               ", "John           ",
                "00000010000.00", "SA", "A ");
        assertThrows(FlatFileParseException.class, () -> mapper.mapFieldSet(fs));
    }

    @Test
    void customerIdExceedsMax_throwsFlatFileParseException() {
        FieldSet fs = fieldSet("10000000000", "Smith               ", "John           ",
                "00000010000.00", "SA", "A ");
        assertThrows(FlatFileParseException.class, () -> mapper.mapFieldSet(fs));
    }

    @Test
    void emptyLastNameAfterTrim_throwsFlatFileParseException() {
        FieldSet fs = fieldSet("0000000001", "                    ", "John           ",
                "00000010000.00", "SA", "A ");
        assertThrows(FlatFileParseException.class, () -> mapper.mapFieldSet(fs));
    }

    @Test
    void emptyFirstNameAfterTrim_throwsFlatFileParseException() {
        FieldSet fs = fieldSet("0000000001", "Smith               ", "               ",
                "00000010000.00", "SA", "A ");
        assertThrows(FlatFileParseException.class, () -> mapper.mapFieldSet(fs));
    }

    @Test
    void invalidAccountType_throwsFlatFileParseException() {
        FieldSet fs = fieldSet("0000000001", "Smith               ", "John           ",
                "00000010000.00", "XX", "A ");
        assertThrows(FlatFileParseException.class, () -> mapper.mapFieldSet(fs));
    }

    @Test
    void invalidStatus_throwsFlatFileParseException() {
        FieldSet fs = fieldSet("0000000001", "Smith               ", "John           ",
                "00000010000.00", "SA", "XX");
        assertThrows(FlatFileParseException.class, () -> mapper.mapFieldSet(fs));
    }

    @Test
    void invalidBalance_throwsFlatFileParseException() {
        FieldSet fs = fieldSet("0000000001", "Smith               ", "John           ",
                "NOT_A_NUMBER  ", "SA", "A ");
        assertThrows(FlatFileParseException.class, () -> mapper.mapFieldSet(fs));
    }
}
