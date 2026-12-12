package com.facilityops.governance;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Lightweight, dependency-free PDF 1.4 document builder using standard Type1 Helvetica & Courier fonts.
 * Produces standards-compliant multi-page PDF reports with exact xref byte offsets.
 */
public class PdfReportBuilder {

    private record TextLine(String text, boolean bold, boolean mono, int fontSize, int yOffsetAfter) {}

    private static final int PAGE_WIDTH = 612;
    private static final int PAGE_HEIGHT = 792;
    private static final int MARGIN_LEFT = 42;
    private static final int TOP_Y = 748;
    private static final int BOTTOM_Y = 48;

    private final List<TextLine> lines = new ArrayList<>();

    public PdfReportBuilder addTitle(String text) {
        lines.add(new TextLine(sanitize(text), true, false, 16, 22));
        return this;
    }

    public PdfReportBuilder addSubtitle(String text) {
        lines.add(new TextLine(sanitize(text), false, false, 10, 14));
        return this;
    }

    public PdfReportBuilder addSectionHeader(String text) {
        lines.add(new TextLine("", false, false, 9, 8));
        lines.add(new TextLine(sanitize(text), true, false, 12, 16));
        return this;
    }

    public PdfReportBuilder addKeyValue(String key, String value) {
        lines.add(new TextLine(sanitize(key + ": " + value), false, false, 10, 13));
        return this;
    }

    public PdfReportBuilder addTableRow(String rowText, boolean header) {
        for (String chunk : wrap(sanitize(rowText), 95)) {
            lines.add(new TextLine(chunk, header, true, 8, 11));
        }
        return this;
    }

    public byte[] build() {
        List<List<TextLine>> pages = paginate();
        if (pages.isEmpty()) {
            pages.add(List.of(new TextLine("No records matched the selected report filters.", false, false, 10, 14)));
        }

        // Object layout:
        // 1: Catalog
        // 2: Pages
        // 3: Font Helvetica (/F1)
        // 4: Font Helvetica-Bold (/F2)
        // 5: Font Courier (/F3)
        // 6..5+2*N: alternating Page and Content Stream objects
        int pageCount = pages.size();
        List<byte[]> objects = new ArrayList<>();
        objects.add("<< /Type /Catalog /Pages 2 0 R >>".getBytes(StandardCharsets.US_ASCII));

        StringBuilder kids = new StringBuilder();
        for (int i = 0; i < pageCount; i++) {
            int pageObjNum = 6 + (i * 2);
            kids.append(pageObjNum).append(" 0 R ");
        }
        objects.add(("<< /Type /Pages /Kids [ " + kids + "] /Count " + pageCount + " >>").getBytes(StandardCharsets.US_ASCII));
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>".getBytes(StandardCharsets.US_ASCII));
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold >>".getBytes(StandardCharsets.US_ASCII));
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Courier >>".getBytes(StandardCharsets.US_ASCII));

        for (int i = 0; i < pageCount; i++) {
            int pageObjNum = 6 + (i * 2);
            int streamObjNum = pageObjNum + 1;
            String pageDict = String.format(
                    "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 %d %d] /Resources << /Font << /F1 3 0 R /F2 4 0 R /F3 5 0 R >> >> /Contents %d 0 R >>",
                    PAGE_WIDTH, PAGE_HEIGHT, streamObjNum
            );
            objects.add(pageDict.getBytes(StandardCharsets.US_ASCII));

            byte[] contentBytes = renderPageStream(pages.get(i), i + 1, pageCount).getBytes(StandardCharsets.ISO_8859_1);
            ByteArrayOutputStream streamObj = new ByteArrayOutputStream();
            streamObj.writeBytes(("<< /Length " + contentBytes.length + " >>\nstream\n").getBytes(StandardCharsets.US_ASCII));
            streamObj.writeBytes(contentBytes);
            streamObj.writeBytes("\nendstream".getBytes(StandardCharsets.US_ASCII));
            objects.add(streamObj.toByteArray());
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes("%PDF-1.4\n".getBytes(StandardCharsets.US_ASCII));
        List<Integer> offsets = new ArrayList<>();
        for (int i = 0; i < objects.size(); i++) {
            offsets.add(out.size());
            out.writeBytes(((i + 1) + " 0 obj\n").getBytes(StandardCharsets.US_ASCII));
            out.writeBytes(objects.get(i));
            out.writeBytes("\nendobj\n".getBytes(StandardCharsets.US_ASCII));
        }

        int xrefStart = out.size();
        out.writeBytes(("xref\n0 " + (objects.size() + 1) + "\n").getBytes(StandardCharsets.US_ASCII));
        out.writeBytes("0000000000 65535 f \n".getBytes(StandardCharsets.US_ASCII));
        for (int off : offsets) {
            out.writeBytes(String.format("%010d 00000 n \n", off).getBytes(StandardCharsets.US_ASCII));
        }
        out.writeBytes(("trailer\n<< /Size " + (objects.size() + 1) + " /Root 1 0 R >>\nstartxref\n" + xrefStart + "\n%%EOF\n")
                .getBytes(StandardCharsets.US_ASCII));
        return out.toByteArray();
    }

    private List<List<TextLine>> paginate() {
        List<List<TextLine>> pages = new ArrayList<>();
        List<TextLine> current = new ArrayList<>();
        int y = TOP_Y;
        for (TextLine line : lines) {
            if (y - line.yOffsetAfter < BOTTOM_Y) {
                pages.add(current);
                current = new ArrayList<>();
                y = TOP_Y;
            }
            current.add(line);
            y -= line.yOffsetAfter;
        }
        if (!current.isEmpty()) {
            pages.add(current);
        }
        return pages;
    }

    private String renderPageStream(List<TextLine> pageLines, int pageNumber, int totalPages) {
        StringBuilder sb = new StringBuilder();
        sb.append("BT\n");
        int y = TOP_Y;
        for (TextLine line : pageLines) {
            if (!line.text.isEmpty()) {
                String fontRef = line.mono ? "/F3" : (line.bold ? "/F2" : "/F1");
                sb.append(String.format("%s %d Tf 1 0 0 1 %d %d Tm (%s) Tj\n",
                        fontRef, line.fontSize, MARGIN_LEFT, y, escapePdf(line.text)));
            }
            y -= line.yOffsetAfter;
        }
        sb.append(String.format("/F1 8 Tf 1 0 0 1 %d 28 Tm (Agentic FacilityOps AI Platform - Page %d of %d) Tj\n",
                MARGIN_LEFT, pageNumber, totalPages));
        sb.append("ET");
        return sb.toString();
    }

    private static List<String> wrap(String text, int maxLen) {
        if (text.length() <= maxLen) return List.of(text);
        List<String> out = new ArrayList<>();
        int idx = 0;
        while (idx < text.length()) {
            int end = Math.min(text.length(), idx + maxLen);
            out.add(text.substring(idx, end));
            idx = end;
        }
        return out;
    }

    private static String sanitize(String input) {
        if (input == null) return "";
        StringBuilder clean = new StringBuilder(input.length());
        for (char c : input.toCharArray()) {
            if (c >= 32 && c <= 126) clean.append(c);
            else if (c == '\n' || c == '\r' || c == '\t') clean.append(' ');
            else clean.append('?');
        }
        return clean.toString();
    }

    private static String escapePdf(String text) {
        return text.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)");
    }
}
