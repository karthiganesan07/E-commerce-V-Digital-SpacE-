package in.pandac.ecommerce.invoice;

import in.pandac.ecommerce.invoice.InvoiceDtos.GstBreakdown;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Pure GST math helper using HALF_UP rounding with zero-drift guarantees:
 *   taxable + cgst + sgst + igst == grandTotal
 *   cgst + sgst == totalTax (for INTRA_STATE)
 *   igst == totalTax (for INTER_STATE)
 */
public final class GstCalculator {

    public static final String INTRA_STATE = "INTRA_STATE";
    public static final String INTER_STATE = "INTER_STATE";

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal TWO = new BigDecimal("2");
    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private GstCalculator() {}

    public static String normalizeSupplyType(String raw) {
        if (raw == null) {
            return INTRA_STATE;
        }
        String trimmed = raw.trim().toUpperCase();
        if (INTER_STATE.equals(trimmed) || "INTER".equals(trimmed)) {
            return INTER_STATE;
        }
        return INTRA_STATE;
    }

    public static String resolvePlaceOfSupply(BillingProperties props) {
        String state = props.normalizedState();
        String code = props.normalizedStateCode();
        if (state != null && code != null) {
            return state + " (" + code + ")";
        }
        if (state != null) {
            return state;
        }
        return code;
    }

    public static GstBreakdown calculate(
            BigDecimal baseAmount,
            BigDecimal gstRate,
            boolean taxInclusive,
            String rawSupplyType
    ) {
        String supplyType = normalizeSupplyType(rawSupplyType);
        BigDecimal rate = safeNonNegative(gstRate).setScale(2, RoundingMode.HALF_UP);
        BigDecimal amount = scale2(baseAmount);

        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            return new GstBreakdown(ZERO, rate, ZERO, ZERO, ZERO, ZERO, ZERO, supplyType);
        }

        BigDecimal taxable;
        BigDecimal totalTax;
        BigDecimal grandTotal;

        if (rate.compareTo(BigDecimal.ZERO) == 0) {
            taxable = amount;
            totalTax = ZERO;
            grandTotal = amount;
        } else if (taxInclusive) {
            BigDecimal divisor = BigDecimal.ONE.add(rate.divide(HUNDRED, 8, RoundingMode.HALF_UP));
            taxable = amount.divide(divisor, 2, RoundingMode.HALF_UP);
            totalTax = amount.subtract(taxable);
            grandTotal = amount;
        } else {
            taxable = amount;
            totalTax = taxable.multiply(rate).divide(HUNDRED, 2, RoundingMode.HALF_UP);
            grandTotal = taxable.add(totalTax);
        }

        BigDecimal[] split = splitTax(totalTax, supplyType);
        return new GstBreakdown(taxable, rate, split[0], split[1], split[2], totalTax, grandTotal, supplyType);
    }

    /**
     * Computes exact tax reversal for a full or partial refund against an existing invoice.
     * Full refunds mirror the original invoice tax split verbatim to avoid rounding drift.
     */
    public static GstBreakdown calculateCreditNote(Invoice invoice, BigDecimal requestedRefundAmount) {
        BigDecimal invoiceGrand = scale2(invoice.getGrandTotal());
        BigDecimal refund = (requestedRefundAmount != null && requestedRefundAmount.compareTo(BigDecimal.ZERO) > 0)
                ? scale2(requestedRefundAmount)
                : invoiceGrand;
        String supplyType = normalizeSupplyType(invoice.getSupplyType());
        BigDecimal rate = safeNonNegative(invoice.getGstRate()).setScale(2, RoundingMode.HALF_UP);

        if (invoiceGrand.compareTo(BigDecimal.ZERO) <= 0 || refund.compareTo(BigDecimal.ZERO) <= 0) {
            return new GstBreakdown(ZERO, rate, ZERO, ZERO, ZERO, ZERO, ZERO, supplyType);
        }

        if (refund.compareTo(invoiceGrand) >= 0) {
            return new GstBreakdown(
                    scale2(invoice.getTaxableAmount()),
                    rate,
                    scale2(invoice.getCgstAmount()),
                    scale2(invoice.getSgstAmount()),
                    scale2(invoice.getIgstAmount()),
                    scale2(invoice.getTotalTaxAmount()),
                    invoiceGrand,
                    supplyType
            );
        }

        BigDecimal ratio = refund.divide(invoiceGrand, 10, RoundingMode.HALF_UP);
        BigDecimal taxableAdj = scale2(invoice.getTaxableAmount()).multiply(ratio).setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalTaxAdj = refund.subtract(taxableAdj);
        if (totalTaxAdj.compareTo(BigDecimal.ZERO) < 0) {
            taxableAdj = refund;
            totalTaxAdj = ZERO;
        }
        BigDecimal[] split = splitTax(totalTaxAdj, supplyType);
        return new GstBreakdown(taxableAdj, rate, split[0], split[1], split[2], totalTaxAdj, refund, supplyType);
    }

    /**
     * Allocates header taxable/CGST/SGST/IGST across line items proportionally, placing
     * any 1-paisa rounding residual on the final line so line sums equal invoice headers.
     */
    public static List<LineTaxAllocation> allocateLines(List<BigDecimal> rawLineTotals, GstBreakdown header) {
        int n = rawLineTotals.size();
        List<LineTaxAllocation> result = new ArrayList<>(n);
        if (n == 0) {
            return result;
        }

        BigDecimal weightSum = rawLineTotals.stream()
                .map(GstCalculator::safeNonNegative)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal remTaxable = header.taxableAmount();
        BigDecimal remCgst = header.cgstAmount();
        BigDecimal remSgst = header.sgstAmount();
        BigDecimal remIgst = header.igstAmount();

        for (int i = 0; i < n; i++) {
            if (i == n - 1) {
                result.add(new LineTaxAllocation(remTaxable, remCgst, remSgst, remIgst));
            } else {
                BigDecimal ratio = (weightSum.compareTo(BigDecimal.ZERO) > 0)
                        ? safeNonNegative(rawLineTotals.get(i)).divide(weightSum, 10, RoundingMode.HALF_UP)
                        : BigDecimal.ONE.divide(BigDecimal.valueOf(n), 10, RoundingMode.HALF_UP);
                BigDecimal t = header.taxableAmount().multiply(ratio).setScale(2, RoundingMode.HALF_UP);
                BigDecimal c = header.cgstAmount().multiply(ratio).setScale(2, RoundingMode.HALF_UP);
                BigDecimal s = header.sgstAmount().multiply(ratio).setScale(2, RoundingMode.HALF_UP);
                BigDecimal g = header.igstAmount().multiply(ratio).setScale(2, RoundingMode.HALF_UP);
                result.add(new LineTaxAllocation(t, c, s, g));
                remTaxable = remTaxable.subtract(t);
                remCgst = remCgst.subtract(c);
                remSgst = remSgst.subtract(s);
                remIgst = remIgst.subtract(g);
            }
        }
        return result;
    }

    private static BigDecimal[] splitTax(BigDecimal totalTax, String supplyType) {
        if (INTER_STATE.equals(supplyType)) {
            return new BigDecimal[]{ZERO, ZERO, scale2(totalTax)};
        }
        BigDecimal cgst = totalTax.divide(TWO, 2, RoundingMode.HALF_UP);
        BigDecimal sgst = totalTax.subtract(cgst);
        return new BigDecimal[]{cgst, sgst, ZERO};
    }

    public static BigDecimal scale2(BigDecimal value) {
        if (value == null) {
            return ZERO;
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal safeNonNegative(BigDecimal value) {
        if (value == null || value.compareTo(BigDecimal.ZERO) < 0) {
            return BigDecimal.ZERO;
        }
        return value;
    }

    public record LineTaxAllocation(
            BigDecimal taxableAmount,
            BigDecimal cgstAmount,
            BigDecimal sgstAmount,
            BigDecimal igstAmount
    ) {}
}
