package in.pandac.ecommerce.invoice;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Lightweight zero-dependency PDF 1.4 A4 vector writer using standard Type1 fonts
 * (Helvetica, Helvetica-Bold, Courier) with WinAnsiEncoding. Works completely offline
 * without adding third-party PDF JARs or extra heap overhead.
 */
public class SimplePdfBuilder {

    public static final float PAGE_WIDTH = 595.28f;
    public static final float PAGE_HEIGHT = 841.89f;

    public static final String FONT_REGULAR = "F1";
    public static final String FONT_BOLD = "F2";
    public static final String FONT_MONO = "F3";

    private final List<StringBuilder> pages = new ArrayList<>();
    private StringBuilder current;

    public SimplePdfBuilder() {
        newPage();
    }

    public void newPage() {
        current = new StringBuilder(4096);
        pages.add(current);
    }

    public int pageCount() {
        return pages.size();
    }

    public void setFillRgb(double r, double g, double b) {
        current.append(fmt(r)).append(' ').append(fmt(g)).append(' ').append(fmt(b)).append(" rg\n");
    }

    public void setStrokeRgb(double r, double g, double b) {
        current.append(fmt(r)).append(' ').append(fmt(g)).append(' ').append(fmt(b)).append(" RG\n");
    }

    public void fillRect(double x, double y, double w, double h, double r, double g, double b) {
        setFillRgb(r, g, b);
        current.append(fmt(x)).append(' ').append(fmt(y)).append(' ')
                .append(fmt(w)).append(' ').append(fmt(h)).append(" re f\n");
    }

    public void strokeRect(double x, double y, double w, double h, double lineWidth, double r, double g, double b) {
        setStrokeRgb(r, g, b);
        current.append(fmt(lineWidth)).append(" w\n");
        current.append(fmt(x)).append(' ').append(fmt(y)).append(' ')
                .append(fmt(w)).append(' ').append(fmt(h)).append(" re S\n");
    }

    public void drawLine(double x1, double y1, double x2, double y2, double lineWidth, double r, double g, double b) {
        setStrokeRgb(r, g, b);
        current.append(fmt(lineWidth)).append(" w\n");
        current.append(fmt(x1)).append(' ').append(fmt(y1)).append(" m ")
                .append(fmt(x2)).append(' ').append(fmt(y2)).append(" l S\n");
    }

    public void drawText(String font, double size, double x, double y, String text, double r, double g, double b) {
        String safe = sanitizePdfText(text);
        if (safe.isEmpty()) {
            return;
        }
        setFillRgb(r, g, b);
        current.append("BT /").append(font).append(' ').append(fmt(size)).append(" Tf ")
                .append(fmt(x)).append(' ').append(fmt(y)).append(" Td (")
                .append(escapePdfString(safe)).append(") Tj ET\n");
    }

    public void drawRightText(String font, double size, double rightX, double y, String text, double r, double g, double b) {
        String safe = sanitizePdfText(text);
        double w = estimateTextWidth(font, size, safe);
        drawText(font, size, rightX - w, y, safe, r, g, b);
    }

    public static String truncate(String text, int maxChars) {
        String safe = sanitizePdfText(text);
        if (safe.length() <= maxChars) {
            return safe;
        }
        return safe.substring(0, Math.max(0, maxChars - 3)).trim() + "...";
    }

    public static List<String> wrapText(String text, int maxChars) {
        String safe = sanitizePdfText(text);
        List<String> lines = new ArrayList<>();
        if (safe.isEmpty()) {
            return lines;
        }
        String[] words = safe.split("\\s+");
        StringBuilder line = new StringBuilder();
        for (String w : words) {
            if (line.isEmpty()) {
                line.append(w);
            } else if (line.length() + 1 + w.length() <= maxChars) {
                line.append(' ').append(w);
            } else {
                lines.add(line.toString());
                line.setLength(0);
                line.append(w);
            }
        }
        if (!line.isEmpty()) {
            lines.add(line.toString());
        }
        return lines;
    }

    public static String sanitizePdfText(String input) {
        if (input == null) {
            return "";
        }
        String normalized = input
                .replace("₹", "INR ")
                .replace("\u20B9", "INR ")
                .replace("–", "-")
                .replace("—", "-")
                .replace("‘", "'")
                .replace("’", "'")
                .replace("“", "\"")
                .replace("”", "\"")
                .replace("•", "*")
                .replace("·", "|")
                .replace("›", ">")
                .replace("\r", " ")
                .replace("\n", " ")
                .replace("\t", " ");
        StringBuilder out = new StringBuilder(normalized.length());
        for (int i = 0; i < normalized.length(); i++) {
            char ch = normalized.charAt(i);
            if (ch >= 32 && ch <= 126) {
                out.append(ch);
            } else if (ch >= 160 && ch <= 255) {
                out.append(ch);
            } else {
                out.append(' ');
            }
        }
        return out.toString().replaceAll(" +", " ").trim();
    }

    private static String escapePdfString(String s) {
        return s.replace("\\", "\\\\")
                .replace("(", "\\(")
                .replace(")", "\\)");
    }

    private static double estimateTextWidth(String font, double size, String text) {
        if (FONT_MONO.equals(font)) {
            return text.length() * size * 0.60;
        }
        boolean bold = FONT_BOLD.equals(font);
        double total = 0.0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == 'i' || c == 'l' || c == 'I' || c == '.' || c == ',' || c == ':' || c == ';' || c == '!' || c == '|') {
                total += 0.27;
            } else if (c == ' ') {
                total += 0.28;
            } else if (c == 'f' || c == 'j' || c == 't' || c == 'r' || c == '(' || c == ')' || c == '-') {
                total += 0.34;
            } else if (c == 'm' || c == 'w' || c == 'M' || c == 'W' || c == '%') {
                total += 0.84;
            } else if (Character.isUpperCase(c)) {
                total += bold ? 0.72 : 0.66;
            } else if (Character.isDigit(c)) {
                total += 0.56;
            } else {
                total += bold ? 0.56 : 0.52;
            }
        }
        return total * size;
    }

    private static String fmt(double v) {
        return String.format(Locale.US, "%.2f", v);
    }

    public byte[] build() {
        List<byte[]> objects = new ArrayList<>();
        // Reserve IDs:
        // 1: Catalog
        // 2: Pages
        // 3: Font F1 (Helvetica)
        // 4: Font F2 (Helvetica-Bold)
        // 5: Font F3 (Courier)
        // For each page i: contentObjId = 6 + 2*i, pageObjId = 7 + 2*i
        objects.add(null); // index 0 unused (object numbering starts at 1)
        objects.add(null); // 1
        objects.add(null); // 2
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>".getBytes(StandardCharsets.US_ASCII));
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>".getBytes(StandardCharsets.US_ASCII));
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Courier /Encoding /WinAnsiEncoding >>".getBytes(StandardCharsets.US_ASCII));

        StringBuilder kidsRef = new StringBuilder();
        for (int i = 0; i < pages.size(); i++) {
            int contentId = 6 + (2 * i);
            int pageId = 7 + (2 * i);
            byte[] streamBytes = pages.get(i).toString().getBytes(StandardCharsets.ISO_8859_1);
            String streamHeader = "<< /Length " + streamBytes.length + " >>\nstream\n";
            String streamFooter = "\nendstream";
            ByteArrayOutputStream contentObj = new ByteArrayOutputStream();
            writeAscii(contentObj, streamHeader);
            contentObj.writeBytes(streamBytes);
            writeAscii(contentObj, streamFooter);
            objects.add(contentObj.toByteArray()); // contentId

            String pageDict = String.format(Locale.US,
                    "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 %.2f %.2f] "
                            + "/Resources << /Font << /F1 3 0 R /F2 4 0 R /F3 5 0 R >> >> "
                            + "/Contents %d 0 R >>",
                    PAGE_WIDTH, PAGE_HEIGHT, contentId);
            objects.add(pageDict.getBytes(StandardCharsets.US_ASCII)); // pageId

            if (i > 0) {
                kidsRef.append(' ');
            }
            kidsRef.append(pageId).append(" 0 R");
        }

        objects.set(1, "<< /Type /Catalog /Pages 2 0 R >>".getBytes(StandardCharsets.US_ASCII));
        objects.set(2, ("<< /Type /Pages /Kids [ " + kidsRef + " ] /Count " + pages.size() + " >>").getBytes(StandardCharsets.US_ASCII));

        ByteArrayOutputStream out = new ByteArrayOutputStream(8192);
        writeAscii(out, "%PDF-1.4\n%\u00E2\u00E3\u00CF\u00D3\n");

        int[] offsets = new int[objects.size()];
        for (int id = 1; id < objects.size(); id++) {
            offsets[id] = out.size();
            writeAscii(out, id + " 0 obj\n");
            out.writeBytes(objects.get(id));
            writeAscii(out, "\nendobj\n");
        }

        int xrefOffset = out.size();
        writeAscii(out, "xref\n0 " + objects.size() + "\n");
        writeAscii(out, "0000000000 65535 f \n");
        for (int id = 1; id < objects.size(); id++) {
            writeAscii(out, String.format(Locale.US, "%010d 00000 n \n", offsets[id]));
        }
        writeAscii(out, "trailer\n<< /Size " + objects.size() + " /Root 1 0 R >>\nstartxref\n" + xrefOffset + "\n%%EOF\n");
        return out.toByteArray();
    }

    private static void writeAscii(ByteArrayOutputStream out, String s) {
        out.writeBytes(s.getBytes(StandardCharsets.ISO_8859_1));
    }
}
