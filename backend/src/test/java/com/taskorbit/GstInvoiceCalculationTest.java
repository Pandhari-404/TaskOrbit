package com.taskorbit;

import com.taskorbit.modules.invoice.InvoiceService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class GstInvoiceCalculationTest {

    @Test
    void intraStateTaxExclusiveSplitsCgstAndSgst() {
        var line = InvoiceService.calculateLine(
                new BigDecimal("2"), new BigDecimal("500.00"), new BigDecimal("100.00"),
                "TAX_EXCLUSIVE", new BigDecimal("18.00"), false
        );
        assertEquals(new BigDecimal("1000.00"), line.gross());
        assertEquals(new BigDecimal("900.00"), line.taxable());
        assertEquals(new BigDecimal("81.00"), line.cgst());
        assertEquals(new BigDecimal("81.00"), line.sgst());
        assertEquals(new BigDecimal("0.00"), line.igst());
        assertEquals(new BigDecimal("1062.00"), line.lineTotal());
    }

    @Test
    void interStateTaxExclusiveAppliesIgst() {
        var line = InvoiceService.calculateLine(
                BigDecimal.ONE, new BigDecimal("1000.00"), BigDecimal.ZERO,
                "TAX_EXCLUSIVE", new BigDecimal("18.00"), true
        );
        assertEquals(new BigDecimal("0.00"), line.cgst());
        assertEquals(new BigDecimal("0.00"), line.sgst());
        assertEquals(new BigDecimal("180.00"), line.igst());
        assertEquals(new BigDecimal("1180.00"), line.lineTotal());
    }

    @Test
    void taxInclusiveExtractsTaxableBaseAccurately() {
        var line = InvoiceService.calculateLine(
                BigDecimal.ONE, new BigDecimal("1180.00"), BigDecimal.ZERO,
                "TAX_INCLUSIVE", new BigDecimal("18.00"), false
        );
        assertEquals(new BigDecimal("1000.00"), line.taxable());
        assertEquals(new BigDecimal("180.00"), line.totalTax());
        assertEquals(new BigDecimal("1180.00"), line.lineTotal());
    }

    @Test
    void exemptItemAppliesZeroTax() {
        var line = InvoiceService.calculateLine(
                BigDecimal.ONE, new BigDecimal("750.00"), BigDecimal.ZERO,
                "EXEMPT", new BigDecimal("18.00"), false
        );
        assertEquals(new BigDecimal("0.00"), line.gstRate());
        assertEquals(new BigDecimal("0.00"), line.totalTax());
        assertEquals(new BigDecimal("750.00"), line.lineTotal());
    }
}
