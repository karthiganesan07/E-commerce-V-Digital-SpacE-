package in.pandac.ecommerce.invoice;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import static in.pandac.ecommerce.invoice.SimplePdfBuilder.FONT_BOLD;
import static in.pandac.ecommerce.invoice.SimplePdfBuilder.FONT_MONO;
import static in.pandac.ecommerce.invoice.SimplePdfBuilder.FONT_REGULAR;
import static in.pandac.ecommerce.invoice.SimplePdfBuilder.PAGE_HEIGHT;
import static in.pandac.ecommerce.invoice.SimplePdfBuilder.PAGE_WIDTH;

/**
 * Renders branded V DigitaL SpacE Indian GST Invoices and Credit Notes to A4 PDF bytes.
 * Never fabricates seller GSTIN/address/state/email or HSN values; optional fields are
 * strictly omitted when blank/null. Sensitive payment credentials are never rendered.
 */
@Component
public class InvoicePdfRenderer {

    private static final double MARGIN = 36.0;
    private static final double CONTENT_W = PAGE_WIDTH - (2 * MARGIN);
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.ENGLISH);

    public byte[] renderInvoicePdf(Invoice invoice) {
        SimplePdfBuilder pdf = new SimplePdfBuilder();
        double y = drawHeader(pdf, "TAX INVOICE", "GST Billing Document", invoice.getInvoiceNumber(), invoice.getInvoiceDate());

        // Document metadata strip
        y -= 14;
        pdf.fillRect(MARGIN, y - 38, CONTENT_W, 38, 0.96, 0.97, 0.99);
        pdf.strokeRect(MARGIN, y - 38, CONTENT_W, 38, 0.6, 0.85, 0.88, 0.92);

        drawMetaCell(pdf, MARGIN + 10, y - 12, "ORDER REFERENCE", invoice.getOrderReference());
        drawMetaCell(pdf, MARGIN + 165, y - 12, "ORDER ID", "#" + invoice.getOrderId());
        drawMetaCell(pdf, MARGIN + 260, y - 12, "SUPPLY TYPE", formatSupplyType(invoice.getSupplyType()));
        drawMetaCell(pdf, MARGIN + 400, y - 12, "PRICING BASIS", invoice.isTaxInclusive() ? "Tax Inclusive" : "Tax Exclusive");
        y -= 52;

        // Seller & Customer side-by-side blocks
        y = drawPartiesBlock(pdf, y, invoice);

        // Table header
        y -= 16;
        y = drawInvoiceTableHeader(pdf, y);

        List<InvoiceLine> lines = invoice.getLines() != null ? invoice.getLines() : List.of();
        int idx = 1;
        for (InvoiceLine line : lines) {
            if (y < 165) {
                drawFooter(pdf, "V DigitaL SpacE Tax Invoice | " + invoice.getInvoiceNumber(), pdf.pageCount());
                pdf.newPage();
                y = PAGE_HEIGHT - MARGIN;
                y = drawInvoiceTableHeader(pdf, y);
            }
            double rowH = 26;
            if (idx % 2 == 0) {
                pdf.fillRect(MARGIN, y - rowH, CONTENT_W, rowH, 0.975, 0.98, 0.99);
            }
            pdf.drawLine(MARGIN, y - rowH, MARGIN + CONTENT_W, y - rowH, 0.4, 0.88, 0.90, 0.93);

            BigDecimal taxAmt = safe(line.getCgstAmount()).add(safe(line.getSgstAmount())).add(safe(line.getIgstAmount()));
            BigDecimal lineNet = line.getTaxableAmount() != null ? line.getTaxableAmount().add(taxAmt) : safe(line.getLineTotal());

            pdf.drawText(FONT_REGULAR, 8, MARGIN + 6, y - 15, String.valueOf(idx), 0.30, 0.36, 0.44);
            String title = SimplePdfBuilder.truncate(line.getProductName(), 42);
            pdf.drawText(FONT_BOLD, 8, MARGIN + 26, y - 11, title, 0.09, 0.12, 0.18);
            StringBuilder subMeta = new StringBuilder();
            if (notBlank(line.getSku())) {
                subMeta.append("SKU: ").append(line.getSku());
            }
            if (notBlank(line.getHsnCode())) {
                if (!subMeta.isEmpty()) subMeta.append(" | ");
                subMeta.append("HSN: ").append(line.getHsnCode());
            }
            if (!subMeta.isEmpty()) {
                pdf.drawText(FONT_MONO, 6.8, MARGIN + 26, y - 21, SimplePdfBuilder.truncate(subMeta.toString(), 48), 0.42, 0.47, 0.55);
            }

            pdf.drawRightText(FONT_REGULAR, 8, MARGIN + 278, y - 15, formatQty(line.getQuantity()), 0.15, 0.20, 0.28);
            pdf.drawRightText(FONT_REGULAR, 8, MARGIN + 332, y - 15, fmtMoney(line.getUnitPrice()), 0.15, 0.20, 0.28);
            pdf.drawRightText(FONT_REGULAR, 8, MARGIN + 390, y - 15, fmtMoney(line.getTaxableAmount()), 0.15, 0.20, 0.28);
            pdf.drawRightText(FONT_REGULAR, 8, MARGIN + 425, y - 15, fmtRate(line.getGstRate()) + "%", 0.15, 0.20, 0.28);
            pdf.drawRightText(FONT_REGULAR, 8, MARGIN + 470, y - 15, fmtMoney(taxAmt), 0.15, 0.20, 0.28);
            pdf.drawRightText(FONT_BOLD, 8, MARGIN + CONTENT_W - 6, y - 15, fmtMoney(lineNet), 0.09, 0.12, 0.18);

            y -= rowH;
            idx++;
        }

        if (y < 180) {
            drawFooter(pdf, "V DigitaL SpacE Tax Invoice | " + invoice.getInvoiceNumber(), pdf.pageCount());
            pdf.newPage();
            y = PAGE_HEIGHT - MARGIN;
        }

        // Bottom summary: left = non-sensitive payment info, right = GST totals
        y -= 18;
        double summaryTop = y;

        // Left: Payment details (non-sensitive only)
        pdf.fillRect(MARGIN, summaryTop - 74, 240, 74, 0.96, 0.97, 0.99);
        pdf.strokeRect(MARGIN, summaryTop - 74, 240, 74, 0.6, 0.85, 0.88, 0.92);
        pdf.drawText(FONT_BOLD, 7.5, MARGIN + 10, summaryTop - 15, "PAYMENT SUMMARY (NON-SENSITIVE)", 0.28, 0.34, 0.42);
        pdf.drawLine(MARGIN + 10, summaryTop - 21, MARGIN + 230, summaryTop - 21, 0.4, 0.84, 0.87, 0.91);
        pdf.drawText(FONT_REGULAR, 8, MARGIN + 10, summaryTop - 36, "Method: " + (notBlank(invoice.getPaymentMethod()) ? invoice.getPaymentMethod() : "Standard"), 0.15, 0.20, 0.28);
        pdf.drawText(FONT_REGULAR, 8, MARGIN + 10, summaryTop - 50, "Status: " + (notBlank(invoice.getPaymentStatus()) ? invoice.getPaymentStatus() : "PAID"), 0.09, 0.45, 0.25);
        pdf.drawText(FONT_REGULAR, 8, MARGIN + 10, summaryTop - 64, "Currency: " + safeText(invoice.getCurrency(), "INR"), 0.15, 0.20, 0.28);

        // Right: Totals breakdown
        double boxX = MARGIN + 260;
        double boxW = CONTENT_W - 260;
        double ty = summaryTop - 6;

        ty = drawSummaryRow(pdf, boxX, boxW, ty, "Subtotal", "INR " + fmtMoney(invoice.getSubtotalAmount()), false);
        if (safe(invoice.getDiscountAmount()).compareTo(BigDecimal.ZERO) > 0) {
            String discLabel = notBlank(invoice.getCouponCode())
                    ? "Discount (" + invoice.getCouponCode() + ")"
                    : "Discount";
            ty = drawSummaryRow(pdf, boxX, boxW, ty, discLabel, "-INR " + fmtMoney(invoice.getDiscountAmount()), false);
        }
        ty = drawSummaryRow(pdf, boxX, boxW, ty, "Taxable Value", "INR " + fmtMoney(invoice.getTaxableAmount()), false);

        if (GstCalculator.INTER_STATE.equalsIgnoreCase(invoice.getSupplyType())) {
            ty = drawSummaryRow(pdf, boxX, boxW, ty,
                    "IGST (" + fmtRate(invoice.getGstRate()) + "%)",
                    "INR " + fmtMoney(invoice.getIgstAmount()), false);
        } else {
            BigDecimal halfRate = safe(invoice.getGstRate()).divide(new BigDecimal("2"), 2, RoundingMode.HALF_UP);
            ty = drawSummaryRow(pdf, boxX, boxW, ty,
                    "CGST (" + fmtRate(halfRate) + "%)",
                    "INR " + fmtMoney(invoice.getCgstAmount()), false);
            ty = drawSummaryRow(pdf, boxX, boxW, ty,
                    "SGST (" + fmtRate(halfRate) + "%)",
                    "INR " + fmtMoney(invoice.getSgstAmount()), false);
        }
        ty = drawSummaryRow(pdf, boxX, boxW, ty, "Total GST", "INR " + fmtMoney(invoice.getTotalTaxAmount()), true);

        // Grand total highlight bar
        pdf.fillRect(boxX, ty - 24, boxW, 24, 0.06, 0.09, 0.16);
        pdf.drawText(FONT_BOLD, 9.5, boxX + 10, ty - 15.5, "GRAND TOTAL", 1.0, 1.0, 1.0);
        pdf.drawRightText(FONT_BOLD, 10, boxX + boxW - 10, ty - 15.5, "INR " + fmtMoney(invoice.getGrandTotal()), 1.0, 1.0, 1.0);

        drawFooter(pdf, "Computer-generated GST invoice by V DigitaL SpacE. No physical signature required.", pdf.pageCount());
        return pdf.build();
    }

    public byte[] renderCreditNotePdf(CreditNote creditNote, Invoice invoice) {
        SimplePdfBuilder pdf = new SimplePdfBuilder();
        double y = drawHeader(pdf, "CREDIT NOTE", "GST Refund Adjustment Document", creditNote.getCreditNoteNumber(), creditNote.getIssuedDate());

        // Reference metadata strip
        y -= 14;
        pdf.fillRect(MARGIN, y - 42, CONTENT_W, 42, 0.99, 0.96, 0.96);
        pdf.strokeRect(MARGIN, y - 42, CONTENT_W, 42, 0.6, 0.92, 0.80, 0.80);

        drawMetaCell(pdf, MARGIN + 10, y - 13, "ORIGINAL INVOICE", creditNote.getInvoiceNumber());
        drawMetaCell(pdf, MARGIN + 150, y - 13, "ORDER REFERENCE", creditNote.getOrderReference());
        drawMetaCell(pdf, MARGIN + 295, y - 13, "REFUND REFERENCE", creditNote.getRefundReferenceId());
        drawMetaCell(pdf, MARGIN + 430, y - 13, "SUPPLY TYPE", formatSupplyType(creditNote.getSupplyType()));
        y -= 58;

        y = drawPartiesBlock(pdf, y, invoice);

        // Reason banner
        y -= 16;
        pdf.fillRect(MARGIN, y - 34, CONTENT_W, 34, 0.96, 0.97, 0.99);
        pdf.strokeRect(MARGIN, y - 34, CONTENT_W, 34, 0.6, 0.85, 0.88, 0.92);
        pdf.drawText(FONT_BOLD, 7.5, MARGIN + 10, y - 12, "REASON FOR CREDIT NOTE", 0.35, 0.41, 0.50);
        pdf.drawText(FONT_REGULAR, 8.5, MARGIN + 10, y - 25,
                SimplePdfBuilder.truncate(safeText(creditNote.getReason(), "Order cancelled and refunded"), 96),
                0.10, 0.14, 0.20);
        y -= 50;

        // Tax adjustment table
        pdf.fillRect(MARGIN, y - 24, CONTENT_W, 24, 0.06, 0.09, 0.16);
        pdf.drawText(FONT_BOLD, 8, MARGIN + 10, y - 15, "ADJUSTMENT COMPONENT", 1.0, 1.0, 1.0);
        pdf.drawRightText(FONT_BOLD, 8, MARGIN + CONTENT_W - 10, y - 15, "AMOUNT (INR)", 1.0, 1.0, 1.0);
        y -= 24;

        y = drawAdjustmentRow(pdf, y, "Taxable Value Adjustment", creditNote.getTaxableAdjustment(), false);
        if (GstCalculator.INTER_STATE.equalsIgnoreCase(creditNote.getSupplyType())) {
            y = drawAdjustmentRow(pdf, y, "IGST Reversal (" + fmtRate(creditNote.getGstRate()) + "%)", creditNote.getIgstAdjustment(), false);
        } else {
            BigDecimal halfRate = safe(creditNote.getGstRate()).divide(new BigDecimal("2"), 2, RoundingMode.HALF_UP);
            y = drawAdjustmentRow(pdf, y, "CGST Reversal (" + fmtRate(halfRate) + "%)", creditNote.getCgstAdjustment(), false);
            y = drawAdjustmentRow(pdf, y, "SGST Reversal (" + fmtRate(halfRate) + "%)", creditNote.getSgstAdjustment(), false);
        }
        y = drawAdjustmentRow(pdf, y, "Total GST Adjustment", creditNote.getTotalTaxAdjustment(), true);

        y -= 6;
        pdf.fillRect(MARGIN, y - 28, CONTENT_W, 28, 0.06, 0.09, 0.16);
        pdf.drawText(FONT_BOLD, 10, MARGIN + 10, y - 17.5, "TOTAL REFUND CREDIT AMOUNT", 1.0, 1.0, 1.0);
        pdf.drawRightText(FONT_BOLD, 10.5, MARGIN + CONTENT_W - 10, y - 17.5, "INR " + fmtMoney(creditNote.getRefundAmount()), 1.0, 1.0, 1.0);

        drawFooter(pdf, "Computer-generated GST Credit Note by V DigitaL SpacE | Ref: " + creditNote.getInvoiceNumber(), pdf.pageCount());
        return pdf.build();
    }

    private double drawHeader(SimplePdfBuilder pdf, String title, String subtitle, String docNo, LocalDateTime date) {
        double topH = 74;
        double yTop = PAGE_HEIGHT - MARGIN;
        pdf.fillRect(MARGIN, yTop - topH, CONTENT_W, topH, 0.06, 0.09, 0.16);
        pdf.fillRect(MARGIN, yTop - topH - 3.5, CONTENT_W, 3.5, 0.15, 0.39, 0.92);

        pdf.drawText(FONT_BOLD, 17, MARGIN + 16, yTop - 30, "V DigitaL SpacE", 1.0, 1.0, 1.0);
        pdf.drawText(FONT_REGULAR, 8.5, MARGIN + 16, yTop - 46, subtitle, 0.78, 0.84, 0.92);
        pdf.drawText(FONT_REGULAR, 7.5, MARGIN + 16, yTop - 60, "Enterprise Computing & Electronics", 0.58, 0.65, 0.76);

        pdf.drawRightText(FONT_BOLD, 13, MARGIN + CONTENT_W - 16, yTop - 27, title, 1.0, 1.0, 1.0);
        pdf.drawRightText(FONT_MONO, 9, MARGIN + CONTENT_W - 16, yTop - 44, docNo, 0.82, 0.89, 1.0);
        String dateText = date != null ? DATE_FMT.format(date) : "-";
        pdf.drawRightText(FONT_REGULAR, 8, MARGIN + CONTENT_W - 16, yTop - 59, "Issued: " + dateText, 0.70, 0.76, 0.85);
        return yTop - topH - 4;
    }

    private double drawPartiesBlock(SimplePdfBuilder pdf, double y, Invoice invoice) {
        double halfW = (CONTENT_W - 14) / 2.0;
        double cardH = 88;
        pdf.strokeRect(MARGIN, y - cardH, halfW, cardH, 0.6, 0.85, 0.88, 0.92);
        pdf.strokeRect(MARGIN + halfW + 14, y - cardH, halfW, cardH, 0.6, 0.85, 0.88, 0.92);

        // Seller details (strictly omit blank optional fields — never invent GSTIN/address/state!)
        double sx = MARGIN + 10;
        double sy = y - 14;
        pdf.drawText(FONT_BOLD, 7.5, sx, sy, "SOLD BY", 0.35, 0.41, 0.50);
        sy -= 13;
        pdf.drawText(FONT_BOLD, 10, sx, sy, safeText(invoice.getSellerName(), "V DigitaL SpacE"), 0.08, 0.11, 0.17);
        sy -= 12;
        if (notBlank(invoice.getSellerGstin())) {
            pdf.drawText(FONT_MONO, 8, sx, sy, "GSTIN: " + invoice.getSellerGstin(), 0.15, 0.20, 0.28);
            sy -= 11;
        }
        if (notBlank(invoice.getSellerAddress())) {
            for (String line : SimplePdfBuilder.wrapText(invoice.getSellerAddress(), 40)) {
                pdf.drawText(FONT_REGULAR, 7.8, sx, sy, line, 0.25, 0.31, 0.40);
                sy -= 10;
                if (sy < y - cardH + 22) break;
            }
        }
        if (notBlank(invoice.getSellerState())) {
            String st = notBlank(invoice.getSellerStateCode())
                    ? invoice.getSellerState() + " (" + invoice.getSellerStateCode() + ")"
                    : invoice.getSellerState();
            pdf.drawText(FONT_REGULAR, 7.8, sx, sy, "State: " + st, 0.25, 0.31, 0.40);
            sy -= 10;
        }
        if (notBlank(invoice.getSellerEmail())) {
            pdf.drawText(FONT_REGULAR, 7.8, sx, sy, "Email: " + invoice.getSellerEmail(), 0.25, 0.31, 0.40);
        }

        // Customer / Bill To
        double cx = MARGIN + halfW + 24;
        double cy = y - 14;
        pdf.drawText(FONT_BOLD, 7.5, cx, cy, "BILLED TO", 0.35, 0.41, 0.50);
        cy -= 13;
        String custName = notBlank(invoice.getCustomerName()) ? invoice.getCustomerName() : "Customer";
        pdf.drawText(FONT_BOLD, 10, cx, cy, SimplePdfBuilder.truncate(custName, 36), 0.08, 0.11, 0.17);
        cy -= 12;
        if (notBlank(invoice.getCustomerEmail())) {
            pdf.drawText(FONT_REGULAR, 8, cx, cy, SimplePdfBuilder.truncate(invoice.getCustomerEmail(), 42), 0.20, 0.26, 0.35);
            cy -= 11;
        }
        if (notBlank(invoice.getBillingAddress())) {
            for (String line : SimplePdfBuilder.wrapText(invoice.getBillingAddress(), 40)) {
                pdf.drawText(FONT_REGULAR, 7.8, cx, cy, line, 0.25, 0.31, 0.40);
                cy -= 10;
                if (cy < y - cardH + 22) break;
            }
        }
        if (notBlank(invoice.getPlaceOfSupply())) {
            pdf.drawText(FONT_REGULAR, 7.8, cx, cy, "Place of Supply: " + invoice.getPlaceOfSupply(), 0.25, 0.31, 0.40);
            cy -= 10;
        }
        pdf.drawText(FONT_MONO, 6.8, cx, y - cardH + 8, "Customer ID: " + SimplePdfBuilder.truncate(invoice.getCustomerId(), 30), 0.45, 0.50, 0.58);

        return y - cardH;
    }

    private double drawInvoiceTableHeader(SimplePdfBuilder pdf, double y) {
        double h = 22;
        pdf.fillRect(MARGIN, y - h, CONTENT_W, h, 0.10, 0.14, 0.22);
        pdf.drawText(FONT_BOLD, 7.5, MARGIN + 6, y - 14, "#", 1.0, 1.0, 1.0);
        pdf.drawText(FONT_BOLD, 7.5, MARGIN + 26, y - 14, "DESCRIPTION / SKU", 1.0, 1.0, 1.0);
        pdf.drawRightText(FONT_BOLD, 7.5, MARGIN + 278, y - 14, "QTY", 1.0, 1.0, 1.0);
        pdf.drawRightText(FONT_BOLD, 7.5, MARGIN + 332, y - 14, "UNIT PRICE", 1.0, 1.0, 1.0);
        pdf.drawRightText(FONT_BOLD, 7.5, MARGIN + 390, y - 14, "TAXABLE", 1.0, 1.0, 1.0);
        pdf.drawRightText(FONT_BOLD, 7.5, MARGIN + 425, y - 14, "GST", 1.0, 1.0, 1.0);
        pdf.drawRightText(FONT_BOLD, 7.5, MARGIN + 470, y - 14, "TAX", 1.0, 1.0, 1.0);
        pdf.drawRightText(FONT_BOLD, 7.5, MARGIN + CONTENT_W - 6, y - 14, "AMOUNT", 1.0, 1.0, 1.0);
        return y - h;
    }

    private void drawMetaCell(SimplePdfBuilder pdf, double x, double y, String label, String value) {
        pdf.drawText(FONT_BOLD, 6.5, x, y, label, 0.42, 0.47, 0.56);
        pdf.drawText(FONT_MONO, 8.2, x, y - 14, SimplePdfBuilder.truncate(safeText(value, "-"), 24), 0.08, 0.12, 0.18);
    }

    private double drawSummaryRow(SimplePdfBuilder pdf, double x, double w, double y, String label, String value, boolean bold) {
        pdf.drawText(bold ? FONT_BOLD : FONT_REGULAR, 8.5, x + 10, y - 10, label, 0.22, 0.27, 0.35);
        pdf.drawRightText(bold ? FONT_BOLD : FONT_REGULAR, 8.5, x + w - 10, y - 10, value, 0.09, 0.12, 0.18);
        pdf.drawLine(x + 8, y - 15, x + w - 8, y - 15, 0.35, 0.89, 0.91, 0.94);
        return y - 18;
    }

    private double drawAdjustmentRow(SimplePdfBuilder pdf, double y, String label, BigDecimal amount, boolean highlight) {
        double h = 23;
        if (highlight) {
            pdf.fillRect(MARGIN, y - h, CONTENT_W, h, 0.94, 0.96, 0.99);
        }
        pdf.drawLine(MARGIN, y - h, MARGIN + CONTENT_W, y - h, 0.4, 0.86, 0.89, 0.93);
        pdf.drawText(highlight ? FONT_BOLD : FONT_REGULAR, 8.5, MARGIN + 10, y - 15, label, 0.12, 0.17, 0.24);
        pdf.drawRightText(highlight ? FONT_BOLD : FONT_REGULAR, 8.5, MARGIN + CONTENT_W - 10, y - 15, "INR " + fmtMoney(amount), 0.10, 0.14, 0.20);
        return y - h;
    }

    private void drawFooter(SimplePdfBuilder pdf, String message, int pageNumber) {
        pdf.drawLine(MARGIN, 46, MARGIN + CONTENT_W, 46, 0.5, 0.82, 0.86, 0.90);
        pdf.drawText(FONT_REGULAR, 7.2, MARGIN, 34, message, 0.45, 0.50, 0.58);
        pdf.drawRightText(FONT_REGULAR, 7.2, MARGIN + CONTENT_W, 34, "Page " + pageNumber, 0.45, 0.50, 0.58);
    }

    private String formatSupplyType(String supplyType) {
        return GstCalculator.INTER_STATE.equalsIgnoreCase(supplyType)
                ? "Inter-State (IGST)"
                : "Intra-State (CGST+SGST)";
    }

    private String fmtMoney(BigDecimal v) {
        return GstCalculator.scale2(v).toPlainString();
    }

    private String fmtRate(BigDecimal v) {
        BigDecimal s = safe(v).stripTrailingZeros();
        return s.scale() < 0 ? s.setScale(0, RoundingMode.HALF_UP).toPlainString() : s.toPlainString();
    }

    private String formatQty(double q) {
        if (Math.abs(q - Math.rint(q)) < 0.0001) {
            return String.valueOf((long) Math.rint(q));
        }
        return String.format(Locale.US, "%.2f", q);
    }

    private BigDecimal safe(BigDecimal v) {
        return v != null ? v : BigDecimal.ZERO;
    }

    private boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    private String safeText(String s, String fallback) {
        return notBlank(s) ? s.trim() : fallback;
    }
}
