package com.slipbook.android;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class ReceiptParserTest {
    @Test
    public void readsMerchantAndExplicitTotal() {
        var result = ReceiptParser.suggest("RECEIPT\nMaple Corner\nSUBTOTAL $14.00\nTOTAL  $15.12");
        assertEquals("Maple Corner", result.merchant());
        assertEquals(Long.valueOf(1512), result.cents());
    }

    @Test
    public void prefersAmountDueOverPlainTotalAndIgnoresQualifiers() {
        var result = ReceiptParser.suggest("Grocery Store\nTOTAL $120.00\nAMOUNT DUE:\n$1,206.32"
                + "\nTOTAL TAX 6.32\nTOTAL SAVINGS 30.00\nTOTAL $7.00");
        assertEquals(Long.valueOf(120632), result.cents());
    }

    @Test
    public void leavesAmountEmptyForMissingOrNegativeTotal() {
        assertNull(ReceiptParser.suggest("THE CAFE\nSUBTOTAL 20.00\nTAX 1.40").cents());
        assertNull(ReceiptParser.suggest("THE CAFE\nTOTAL $-12.00").cents());
        assertEquals("", ReceiptParser.suggest(" ").merchant());
    }

    @Test
    public void validatesCurrencyWithoutRounding() {
        assertEquals(Long.valueOf(1050), ReceiptParser.parseCents("10.5"));
        assertEquals(Long.valueOf(99999999), ReceiptParser.parseCents("999,999.99"));
        assertNull(ReceiptParser.parseCents("1000000.00"));
        assertNull(ReceiptParser.parseCents("0.00"));
        assertNull(ReceiptParser.parseCents("1.001"));
        assertNull(ReceiptParser.parseCents("12,34"));
        assertEquals("0.10", ReceiptParser.decimal(10));
    }
}
