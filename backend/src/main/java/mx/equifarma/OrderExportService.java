package mx.equifarma;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class OrderExportService {
    private static final ZoneId LOCAL_ZONE = ZoneId.of("America/Mexico_City");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MMM/uuuu HH:mm 'H'", new Locale("es", "MX"));
    private static final NumberFormat MONEY = NumberFormat.getCurrencyInstance(new Locale("es", "MX"));

    private final JdbcTemplate jdbc;

    public OrderExportService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public byte[] xlsx(String id) {
        ExportOrder order = loadConfirmedOrder(id);
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            XSSFSheet sheet = workbook.createSheet("Pedido");
            sheet.setDisplayGridlines(false);
            createSpreadsheet(workbook, sheet, order);
            workbook.write(output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("No se pudo generar el Excel del pedido.", exception);
        }
    }

    public byte[] pdf(String id) {
        ExportOrder order = loadConfirmedOrder(id);
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            int pageCount = Math.max(1, (order.lines().size() + 9) / 10);
            for (int pageIndex = 0; pageIndex < pageCount; pageIndex++) {
                PDPage page = new PDPage(new PDRectangle(PDRectangle.LEGAL.getHeight(), PDRectangle.LEGAL.getWidth()));
                document.addPage(page);
                try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                    drawPage(content, page, order, pageIndex, pageCount);
                }
            }
            document.save(output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("No se pudo generar el PDF del pedido.", exception);
        }
    }

    private ExportOrder loadConfirmedOrder(String id) {
        Map<String, Object> header;
        try {
            header = jdbc.queryForMap("""
                    SELECT id, folio, client_id, client_name_snapshot, agent_name_snapshot,
                           payment_condition, payment_method_code, shipping_mode, observations,
                           status, created_at, subtotal, tax_total, total, amount_pending
                    FROM orders WHERE id=?
                    """, id);
        } catch (org.springframework.dao.EmptyResultDataAccessException exception) {
            throw new DomainException(HttpStatus.NOT_FOUND, "No se encontró el pedido.");
        }
        if (!"CONFIRMED".equals(text(header, "status"))) {
            throw new DomainException(HttpStatus.CONFLICT, "Solo se pueden exportar pedidos confirmados.");
        }
        List<Map<String, Object>> lines = jdbc.queryForList("""
                SELECT line_number, barcode, description, brand, quantity, unit_price, line_total
                FROM order_lines WHERE order_id=? ORDER BY line_number
                """, id);
        return new ExportOrder(header, lines);
    }

    private void createSpreadsheet(XSSFWorkbook workbook, XSSFSheet sheet, ExportOrder order) {
        CellStyle title = style(workbook, true, 15, IndexedColors.WHITE, IndexedColors.DARK_BLUE, HorizontalAlignment.LEFT);
        CellStyle heading = style(workbook, true, 10, IndexedColors.WHITE, IndexedColors.DARK_BLUE, HorizontalAlignment.LEFT);
        CellStyle label = style(workbook, true, 9, IndexedColors.BLACK, IndexedColors.GREY_25_PERCENT, HorizontalAlignment.LEFT);
        CellStyle value = style(workbook, false, 10, IndexedColors.BLACK, IndexedColors.WHITE, HorizontalAlignment.LEFT);
        CellStyle tableHead = style(workbook, true, 9, IndexedColors.BLACK, IndexedColors.GREY_25_PERCENT, HorizontalAlignment.CENTER);
        CellStyle tableText = style(workbook, false, 9, IndexedColors.BLACK, IndexedColors.WHITE, HorizontalAlignment.LEFT);
        CellStyle number = style(workbook, false, 9, IndexedColors.BLACK, IndexedColors.WHITE, HorizontalAlignment.RIGHT);
        number.setDataFormat(workbook.createDataFormat().getFormat("#,##0"));
        CellStyle money = style(workbook, false, 9, IndexedColors.BLACK, IndexedColors.WHITE, HorizontalAlignment.RIGHT);
        money.setDataFormat(workbook.createDataFormat().getFormat("\"$\"#,##0.00"));
        CellStyle summaryLabel = style(workbook, true, 10, IndexedColors.BLACK, IndexedColors.GREY_25_PERCENT, HorizontalAlignment.LEFT);
        CellStyle summaryValue = style(workbook, false, 10, IndexedColors.BLACK, IndexedColors.WHITE, HorizontalAlignment.RIGHT);
        summaryValue.setDataFormat(workbook.createDataFormat().getFormat("\"$\"#,##0.00"));
        CellStyle totalLabel = style(workbook, true, 10, IndexedColors.BLACK, IndexedColors.YELLOW, HorizontalAlignment.LEFT);
        CellStyle totalValue = style(workbook, true, 10, IndexedColors.BLACK, IndexedColors.YELLOW, HorizontalAlignment.RIGHT);
        totalValue.setDataFormat(workbook.createDataFormat().getFormat("\"$\"#,##0.00"));
        CellStyle observationsLabel = style(workbook, true, 9, IndexedColors.BLACK, IndexedColors.GREY_25_PERCENT, HorizontalAlignment.LEFT);
        CellStyle observationsValue = style(workbook, false, 9, IndexedColors.BLACK, IndexedColors.WHITE, HorizontalAlignment.LEFT);

        merge(sheet, 0, 0, 2, "FORMATO DE PEDIDO", title);
        merge(sheet, 0, 3, 5, formatDate(order.header().get("created_at")), heading);
        merge(sheet, 0, 6, 8, "FOLIO: " + text(order.header(), "folio"), heading);
        merge(sheet, 0, 9, 11, "AUTORIZÓ: __________________", heading);
        merge(sheet, 1, 0, 1, "CLIENTE", label);
        merge(sheet, 1, 2, 8, clientDisplay(order.header()), value);
        merge(sheet, 1, 9, 10, "SUBTOTAL", summaryLabel);
        setAmountCell(sheet, 1, 11, order.header().get("subtotal"), isAmountPending(order.header()), summaryValue);
        merge(sheet, 2, 0, 1, "VENDEDOR", label);
        merge(sheet, 2, 2, 8, text(order.header(), "agent_name_snapshot"), value);
        merge(sheet, 2, 9, 10, "IVA", summaryLabel);
        setAmountCell(sheet, 2, 11, order.header().get("tax_total"), isAmountPending(order.header()), summaryValue);
        merge(sheet, 3, 0, 1, "MODO DE ENVÍO", label);
        merge(sheet, 3, 2, 4, text(order.header(), "shipping_mode"), value);
        merge(sheet, 3, 5, 6, "CONDICIONES", label);
        merge(sheet, 3, 7, 8, conditionLabel(text(order.header(), "payment_condition")), value);
        merge(sheet, 3, 9, 10, "TOTAL", totalLabel);
        setAmountCell(sheet, 3, 11, order.header().get("total"), isAmountPending(order.header()), totalValue);

        String[] headers = {"CAN", "CÓDIGO", "DESCRIPCIÓN", "MARCA", "LOTE", "CAD", "P. LISTA", "CANT. SOL.", "TOTAL"};
        Row headerRow = row(sheet, 4, 24);
        for (int column = 0; column < headers.length; column++) setCell(headerRow, column, headers[column], tableHead);
        int firstDetailRow = 5;
        for (int index = 0; index < order.lines().size(); index++) {
            Map<String, Object> line = order.lines().get(index);
            Row detail = row(sheet, firstDetailRow + index, 28);
            setCell(detail, 0, "", tableText);
            setCell(detail, 1, text(line, "barcode"), tableText);
            setCell(detail, 2, text(line, "description"), tableText);
            setCell(detail, 3, text(line, "brand"), tableText);
            setCell(detail, 4, "", tableText);
            setCell(detail, 5, "", tableText);
            setDecimalCell(detail, 6, line.get("unit_price"), money);
            setNumberCell(detail, 7, line.get("quantity"), number);
            setAmountCell(detail, 8, line.get("line_total"), line.get("line_total") == null, money);
        }

        int detailsEnd = firstDetailRow + order.lines().size();
        Row obsRow = row(sheet, detailsEnd + 1, 26);
        merge(sheet, detailsEnd + 1, 0, 1, "OBSERVACIONES", observationsLabel);
        merge(sheet, detailsEnd + 1, 2, 8, text(order.header(), "observations"), observationsValue);
        merge(sheet, detailsEnd + 1, 9, 10, "SUBTOTAL", summaryLabel);
        setAmountCell(sheet, detailsEnd + 1, 11, order.header().get("subtotal"), isAmountPending(order.header()), summaryValue);
        merge(sheet, detailsEnd + 2, 9, 10, "IVA", summaryLabel);
        setAmountCell(sheet, detailsEnd + 2, 11, order.header().get("tax_total"), isAmountPending(order.header()), summaryValue);
        merge(sheet, detailsEnd + 3, 0, 3, "SURTIÓ: __________________", label);
        merge(sheet, detailsEnd + 3, 4, 7, "GUARDÓ: __________________", label);
        merge(sheet, detailsEnd + 3, 9, 10, "TOTAL", totalLabel);
        setAmountCell(sheet, detailsEnd + 3, 11, order.header().get("total"), isAmountPending(order.header()), totalValue);
        row(sheet, detailsEnd + 2, 22);
        row(sheet, detailsEnd + 3, 24);

        int[] widths = {7, 18, 58, 21, 16, 13, 17, 15, 19, 3, 16, 19};
        for (int column = 0; column < widths.length; column++) sheet.setColumnWidth(column, widths[column] * 256);
        sheet.createFreezePane(0, 5);
        sheet.setRepeatingRows(new CellRangeAddress(0, 4, -1, -1));
        sheet.setAutobreaks(true);
        sheet.setFitToPage(true);
        sheet.getPrintSetup().setLandscape(true);
        sheet.getPrintSetup().setPaperSize(org.apache.poi.ss.usermodel.PrintSetup.LEGAL_PAPERSIZE);
        sheet.getPrintSetup().setFitWidth((short) 1);
        sheet.getPrintSetup().setFitHeight((short) 0);
        sheet.setMargin(Sheet.LeftMargin, 0.25);
        sheet.setMargin(Sheet.RightMargin, 0.25);
        sheet.setMargin(Sheet.TopMargin, 0.35);
        sheet.setMargin(Sheet.BottomMargin, 0.35);
        workbook.setPrintArea(workbook.getSheetIndex(sheet), 0, 11, 0, detailsEnd + 3);
    }

    private void drawPage(PDPageContentStream content, PDPage page, ExportOrder order, int pageIndex, int pageCount) throws IOException {
        float pageWidth = page.getMediaBox().getWidth();
        float left = 24;
        float top = page.getMediaBox().getHeight() - 22;
        float[] widths = {35, 78, 270, 85, 65, 55, 72, 58, 80};
        float tableWidth = 0;
        for (float width : widths) tableWidth += width;
        float summaryX = left + tableWidth + 12;
        float summaryWidth = pageWidth - summaryX - 24;
        PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);

        drawText(content, bold, 16, left, top, "FORMATO DE PEDIDO");
        drawText(content, regular, 9, left + 245, top, formatDate(order.header().get("created_at")));
        drawText(content, bold, 10, left + 410, top, "FOLIO: " + text(order.header(), "folio"));
        drawText(content, regular, 9, left + 600, top, "AUTORIZÓ: __________________");

        float metaTop = top - 21;
        drawText(content, bold, 8, left, metaTop, "CLIENTE");
        drawText(content, regular, 9, left + 60, metaTop, clientDisplay(order.header()));
        drawText(content, bold, 8, left, metaTop - 20, "VENDEDOR");
        drawText(content, regular, 9, left + 60, metaTop - 20, text(order.header(), "agent_name_snapshot"));
        drawText(content, bold, 8, left, metaTop - 40, "MODO DE ENVÍO");
        drawText(content, regular, 9, left + 76, metaTop - 40, text(order.header(), "shipping_mode"));
        drawText(content, bold, 8, left + 330, metaTop - 40, "CONDICIONES");
        drawText(content, regular, 9, left + 405, metaTop - 40, conditionLabel(text(order.header(), "payment_condition")));
        drawSummary(content, regular, bold, summaryX, metaTop + 3, summaryWidth, order.header());

        float tableTop = metaTop - 65;
        String[] headings = {"CAN", "CÓDIGO", "DESCRIPCIÓN", "MARCA", "LOTE", "CAD", "P. LISTA", "CANT. SOL.", "TOTAL"};
        float x = left;
        for (int column = 0; column < headings.length; column++) {
            drawCell(content, x, tableTop, widths[column], 23, headings[column], bold, 7, Color.WHITE, true, false);
            x += widths[column];
        }

        int start = pageIndex * 10;
        int end = Math.min(start + 10, order.lines().size());
        float y = tableTop - 23;
        for (int index = start; index < end; index++) {
            Map<String, Object> line = order.lines().get(index);
            String[] values = {"", text(line, "barcode"), text(line, "description"), text(line, "brand"), "", "",
                    moneyText(line.get("unit_price")), text(line, "quantity"), line.get("line_total") == null ? "Pendiente" : moneyText(line.get("line_total"))};
            x = left;
            for (int column = 0; column < values.length; column++) {
                drawCell(content, x, y, widths[column], 26, values[column], regular, 7,
                        index % 2 == 0 ? Color.WHITE : new Color(248, 249, 251), false, column >= 6);
                x += widths[column];
            }
            y -= 26;
        }

        if (pageIndex == pageCount - 1) {
            float footerTop = y - 12;
            drawCell(content, left, footerTop, 68, 26, "OBSERVACIONES", bold, 7, new Color(242, 244, 247), false, false);
            drawCell(content, left + 68, footerTop, tableWidth - 68, 26, text(order.header(), "observations"), regular, 8, Color.WHITE, false, false);
            drawText(content, regular, 8, left, footerTop - 46, "SURTIÓ: ____________________________");
            drawText(content, regular, 8, left + 210, footerTop - 46, "GUARDÓ: ____________________________");
            drawSummary(content, regular, bold, summaryX, footerTop, summaryWidth, order.header());
        } else {
            drawText(content, bold, 8, left, 78, "CONTINÚA EN LA SIGUIENTE PÁGINA");
        }
        drawText(content, regular, 7, pageWidth - 105, 22, "Página " + (pageIndex + 1) + " de " + pageCount);
    }

    private void drawSummary(PDPageContentStream content, PDType1Font regular, PDType1Font bold,
                             float x, float top, float width, Map<String, Object> order) throws IOException {
        String[] labels = {"SUBTOTAL", "IVA", "TOTAL"};
        String[] keys = {"subtotal", "tax_total", "total"};
        for (int index = 0; index < labels.length; index++) {
            float y = top - index * 19;
            boolean total = index == 2;
            float height = 18;
            content.setNonStrokingColor(total ? new Color(255, 240, 119) : new Color(242, 244, 247));
            content.setStrokingColor(Color.BLACK);
            content.addRect(x, y - height + 3, width, height);
            content.fillAndStroke();
            drawText(content, bold, 8, x + 6, y - 8, labels[index]);
            Object amount = order.get(keys[index]);
            String text = isAmountPending(order) ? "Pendiente" : moneyText(amount);
            drawText(content, total ? bold : regular, 8, x + width - 72, y - 8, text);
        }
    }

    private void drawCell(PDPageContentStream content, float x, float top, float width, float height, String value,
                          PDType1Font font, float fontSize, Color fill, boolean centered, boolean rightAligned) throws IOException {
        content.setNonStrokingColor(fill);
        content.setStrokingColor(Color.BLACK);
        content.setLineWidth(0.45f);
        content.addRect(x, top - height, width, height);
        content.fillAndStroke();
        String safe = safePdfText(value);
        float textWidth = font.getStringWidth(safe) / 1000 * fontSize;
        float textX = centered ? x + (width - textWidth) / 2 : rightAligned ? x + width - textWidth - 3 : x + 3;
        drawText(content, font, fontSize, Math.max(x + 2, textX), top - 10, safe);
    }

    private void drawText(PDPageContentStream content, PDType1Font font, float size, float x, float y, String value) throws IOException {
        String safe = safePdfText(value);
        if (safe.isBlank()) return;
        content.beginText();
        content.setNonStrokingColor(Color.BLACK);
        content.setFont(font, size);
        content.newLineAtOffset(x, y);
        content.showText(safe);
        content.endText();
    }

    private CellStyle style(XSSFWorkbook workbook, boolean bold, int size, IndexedColors fontColor,
                            IndexedColors fill, HorizontalAlignment alignment) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(bold);
        font.setFontHeightInPoints((short) size);
        font.setColor(fontColor.getIndex());
        style.setFont(font);
        style.setFillForegroundColor(fill.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setAlignment(alignment);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setWrapText(true);
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
        return style;
    }

    private void merge(Sheet sheet, int rowIndex, int firstColumn, int lastColumn, String text, CellStyle style) {
        Row row = row(sheet, rowIndex, 22);
        for (int column = firstColumn; column <= lastColumn; column++) {
            Cell cell = row.createCell(column);
            cell.setCellStyle(style);
            if (column == firstColumn) cell.setCellValue(text == null ? "" : text);
        }
        if (firstColumn < lastColumn) sheet.addMergedRegion(new CellRangeAddress(rowIndex, rowIndex, firstColumn, lastColumn));
    }

    private void setAmountCell(Sheet sheet, int rowIndex, int column, Object amount, boolean pending, CellStyle style) {
        Row row = row(sheet, rowIndex, 22);
        Cell cell = row.createCell(column);
        cell.setCellStyle(style);
        if (pending || amount == null) cell.setCellValue("Pendiente");
        else cell.setCellValue(((BigDecimal) amount).doubleValue());
    }

    private void setAmountCell(Row row, int column, Object amount, boolean pending, CellStyle style) {
        Cell cell = row.createCell(column);
        cell.setCellStyle(style);
        if (pending || amount == null) cell.setCellValue("Pendiente");
        else cell.setCellValue(((BigDecimal) amount).doubleValue());
    }

    private void setDecimalCell(Row row, int column, Object amount, CellStyle style) {
        Cell cell = row.createCell(column);
        cell.setCellStyle(style);
        if (amount == null) cell.setCellValue("Pendiente");
        else cell.setCellValue(((BigDecimal) amount).doubleValue());
    }

    private void setNumberCell(Row row, int column, Object number, CellStyle style) {
        Cell cell = row.createCell(column);
        cell.setCellStyle(style);
        if (number instanceof Number value) cell.setCellValue(value.doubleValue());
        else cell.setCellValue("");
    }

    private void setCell(Row row, int column, String value, CellStyle style) {
        Cell cell = row.createCell(column);
        cell.setCellStyle(style);
        cell.setCellValue(value == null ? "" : value);
    }

    private Row row(Sheet sheet, int index, float height) {
        Row row = sheet.getRow(index);
        if (row == null) row = sheet.createRow(index);
        row.setHeightInPoints(height);
        return row;
    }

    private String clientDisplay(Map<String, Object> header) {
        String clientId = text(header, "client_id");
        String name = text(header, "client_name_snapshot");
        return clientId.isBlank() ? name : "(" + clientId + ") " + name;
    }

    private boolean isAmountPending(Map<String, Object> header) {
        return Boolean.TRUE.equals(header.get("amount_pending")) || header.get("total") == null
                || header.get("subtotal") == null || header.get("tax_total") == null;
    }

    private String conditionLabel(String condition) {
        return "CREDITO".equals(condition) ? "CRÉDITO" : "CONTADO".equals(condition) ? "CONTADO" : "";
    }

    private String formatDate(Object value) {
        if (value instanceof OffsetDateTime date) return date.atZoneSameInstant(LOCAL_ZONE).format(DATE_FORMAT);
        if (value instanceof java.sql.Timestamp date) return date.toInstant().atZone(LOCAL_ZONE).format(DATE_FORMAT);
        if (value instanceof Instant date) return date.atZone(LOCAL_ZONE).format(DATE_FORMAT);
        return value == null ? "" : value.toString();
    }

    private String moneyText(Object value) {
        if (value instanceof BigDecimal decimal) return MONEY.format(decimal);
        if (value instanceof Number number) return MONEY.format(number.doubleValue());
        return "Pendiente";
    }

    private String text(Map<String, Object> values, String key) {
        Object value = values.get(key);
        return value == null ? "" : String.valueOf(value);
    }

    private String safePdfText(String value) {
        if (value == null) return "";
        return value.replace('\n', ' ').replace('\r', ' ').replace('\t', ' ')
                .replace('\u2011', '-').replace('\u2013', '-').replace('\u2014', '-')
                .replace('\u2018', '\'').replace('\u2019', '\'').replace('\u201c', '"').replace('\u201d', '"')
                .replaceAll("[^\\u0020-\\u00FF]", "?");
    }

    private record ExportOrder(Map<String, Object> header, List<Map<String, Object>> lines) {}
}
