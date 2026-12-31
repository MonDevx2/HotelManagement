package com.bfhotel.hotel.util;

import com.bfhotel.hotel.domain.StayGuest;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * The Excel file that Immigration's website takes for many guests at once (TM30). The sheet name, the headings
 * and the order of the columns are the template's own: the website refuses a file where they differ.
 */
public final class Tm30Workbook {
    private Tm30Workbook() {}

    static final String SHEET = "แบบแจ้งที่พัก Inform Accom";
    static final List<String> HEADINGS = List.of(
            "ชื่อ\nFirst Name *",
            "ชื่อกลาง\nMiddle Name",
            "นามสกุล\nLast Name",
            "เพศ\nGender *",
            "เลขหนังสือเดินทาง\nPassport No. *",
            "สัญชาติ\nNationality *",
            "วัน เดือน ปี เกิด\nBirth Date\nDD/MM/YYYY(ค.ศ. / A.D.) \nเช่น 17/06/1985 หรือ 10/00/1985 หรือ 00/00/1985",
            "วันที่แจ้งออกจากที่พัก\nCheck-out Date\nDD/MM/YYYY(ค.ศ. / A.D.) \nเช่น 14/06/2023",
            "เบอร์โทรศัพท์\nPhone No.");

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/uuuu", Locale.ROOT);
    private static final String XML = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n";
    private static final String MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    private static final String RELS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
    private static final String PACKAGE = "http://schemas.openxmlformats.org/package/2006/";
    private static final String TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.";

    public static byte[] of(List<StayGuest> guests) {
        StringBuilder strings = new StringBuilder();
        StringBuilder rows = new StringBuilder();
        int next = appendRow(rows, strings, 1, 1, 0, HEADINGS);
        for (int i = 0; i < guests.size(); i++) {
            StayGuest g = guests.get(i);
            next = appendRow(rows, strings, i + 2, 2, next, List.of(
                    g.getFirstName(), text(g.getMiddleName()), text(g.getLastName()), g.getGender(), g.getIdNumber(),
                    g.getNationality(), date(g.getBirthDate()), date(g.getReservation().getCheckOutDate()),
                    PhoneUtil.normalize(g.getPhone())));
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            add(zip, "[Content_Types].xml", "<Types xmlns=\"" + PACKAGE + "content-types\">"
                    + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                    + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                    + part("workbook.xml", "sheet.main") + part("worksheets/sheet1.xml", "worksheet")
                    + part("styles.xml", "styles") + part("sharedStrings.xml", "sharedStrings") + "</Types>");
            add(zip, "_rels/.rels", "<Relationships xmlns=\"" + PACKAGE + "relationships\">"
                    + relation(1, "officeDocument", "xl/workbook.xml") + "</Relationships>");
            add(zip, "xl/workbook.xml", "<workbook xmlns=\"" + MAIN + "\" xmlns:r=\"" + RELS + "\"><sheets>"
                    + "<sheet name=\"" + escape(SHEET) + "\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>");
            add(zip, "xl/_rels/workbook.xml.rels", "<Relationships xmlns=\"" + PACKAGE + "relationships\">"
                    + relation(1, "worksheet", "worksheets/sheet1.xml") + relation(2, "styles", "styles.xml")
                    + relation(3, "sharedStrings", "sharedStrings.xml") + "</Relationships>");
            add(zip, "xl/styles.xml", styles());
            add(zip, "xl/sharedStrings.xml", "<sst xmlns=\"" + MAIN + "\" count=\"" + next + "\" uniqueCount=\"" + next + "\">"
                    + strings + "</sst>");
            add(zip, "xl/worksheets/sheet1.xml", "<worksheet xmlns=\"" + MAIN + "\">"
                    + "<cols><col min=\"1\" max=\"9\" width=\"24\" customWidth=\"1\"/></cols>"
                    + "<sheetData>" + rows + "</sheetData></worksheet>");
        } catch (IOException e) {
            throw new UncheckedIOException(e); // only memory is written, so this does not happen
        }
        return out.toByteArray();
    }

    private static int appendRow(StringBuilder rows, StringBuilder strings, int row, int style, int next, List<String> cells) {
        rows.append("<row r=\"").append(row).append("\">");
        for (int c = 0; c < cells.size(); c++) {
            if (cells.get(c).isEmpty()) continue;
            rows.append("<c r=\"").append((char) ('A' + c)).append(row).append("\" s=\"").append(style)
                    .append("\" t=\"s\"><v>").append(next++).append("</v></c>");
            strings.append("<si><t xml:space=\"preserve\">").append(escape(cells.get(c))).append("</t></si>");
        }
        rows.append("</row>");
        return next;
    }

    /** Style 1 wraps the headings. Style 2 is text, so Excel does not turn a date or a phone number into a number. */
    private static String styles() {
        return "<styleSheet xmlns=\"" + MAIN + "\"><fonts count=\"1\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts>"
                + "<fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill></fills>"
                + "<borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders>"
                + "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>"
                + "<cellXfs count=\"3\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>"
                + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyAlignment=\"1\"><alignment vertical=\"top\" wrapText=\"1\"/></xf>"
                + "<xf numFmtId=\"49\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyNumberFormat=\"1\"/></cellXfs>"
                + "<cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles></styleSheet>";
    }

    private static String part(String name, String type) {
        return "<Override PartName=\"/xl/" + name + "\" ContentType=\"" + TYPE + type + "+xml\"/>";
    }

    private static String relation(int id, String type, String target) {
        return "<Relationship Id=\"rId" + id + "\" Type=\"" + RELS + "/" + type + "\" Target=\"" + target + "\"/>";
    }

    private static void add(ZipOutputStream zip, String name, String xml) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write((XML + xml).getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }

    private static String date(LocalDate date) {
        return date == null ? "" : DATE.format(date);
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
