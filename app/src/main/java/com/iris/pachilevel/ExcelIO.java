package com.iris.pachilevel;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import javax.xml.parsers.DocumentBuilderFactory;

/**
 * Excel（.xlsx）/ CSV の書き出しと、台リストの読み込み。
 * 外部ライブラリなしで動くように自前で書いている。
 */
public class ExcelIO {

    /** 1行分（台番号・機種名と、日付ごとの X/Y。値がない所は null） */
    public static class Row {
        public String unit;
        public String name;
        public Double[] xs;
        public Double[] ys;
        public String[] gs; // 判定（記録がない日は null）
    }

    // ================= 書き出し =================

    static String col(int idx) { // 0 -> A
        StringBuilder sb = new StringBuilder();
        idx++;
        while (idx > 0) {
            int r = (idx - 1) % 26;
            sb.insert(0, (char) ('A' + r));
            idx = (idx - 1) / 26;
        }
        return sb.toString();
    }

    static String esc(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&': sb.append("&amp;"); break;
                case '<': sb.append("&lt;"); break;
                case '>': sb.append("&gt;"); break;
                case '"': sb.append("&quot;"); break;
                default:
                    if (c < 0x20 && c != '\t' && c != '\n' && c != '\r') break;
                    sb.append(c);
            }
        }
        return sb.toString();
    }

    private static void str(StringBuilder sb, String ref, String v, int style) {
        sb.append("<c r=\"").append(ref).append("\" t=\"inlineStr\" s=\"").append(style)
                .append("\"><is><t>").append(esc(v)).append("</t></is></c>");
    }

    private static void num(StringBuilder sb, String ref, double v, int style) {
        sb.append("<c r=\"").append(ref).append("\" s=\"").append(style).append("\"><v>")
                .append(v).append("</v></c>");
    }

    private static void empty(StringBuilder sb, String ref, int style) {
        sb.append("<c r=\"").append(ref).append("\" s=\"").append(style).append("\"/>");
    }

    private static boolean isInt(String s) {
        if (s == null || s.isEmpty() || s.length() > 15) return false;
        for (int i = 0; i < s.length(); i++) if (!Character.isDigit(s.charAt(i))) return false;
        return true;
    }

    private static void put(ZipOutputStream z, String name, String content) throws Exception {
        z.putNextEntry(new ZipEntry(name));
        z.write(content.getBytes(StandardCharsets.UTF_8));
        z.closeEntry();
    }

    /**
     * 回転率ファイルと同じ並び：
     * 1行目 = 台番号 / 機種名 / 日付（X・Yの2列を結合）
     * 2行目 = X / Y
     * 3行目以降 = 各台の角度
     */
    public static void writeXlsx(OutputStream out, String sheetName, List<String> dates, List<Row> rows) throws Exception {
        final int HEAD = 1, NUM = 2, TXT = 3, GRADE = 4;
        int lastCol = 2 + dates.size() * 3 - 1;
        if (lastCol < 1) lastCol = 1;

        StringBuilder sh = new StringBuilder();
        sh.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
          .append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" ")
          .append("xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">")
          .append("<dimension ref=\"A1:").append(col(lastCol)).append(rows.size() + 2).append("\"/>")
          .append("<sheetViews><sheetView workbookViewId=\"0\">")
          .append("<pane xSplit=\"2\" ySplit=\"2\" topLeftCell=\"C3\" activePane=\"bottomRight\" state=\"frozen\"/>")
          .append("<selection pane=\"bottomRight\" activeCell=\"C3\" sqref=\"C3\"/>")
          .append("</sheetView></sheetViews>")
          .append("<sheetFormatPr defaultRowHeight=\"18\"/>")
          .append("<cols><col min=\"1\" max=\"1\" width=\"9\" customWidth=\"1\"/>")
          .append("<col min=\"2\" max=\"2\" width=\"30\" customWidth=\"1\"/>");
        if (!dates.isEmpty()) {
            sh.append("<col min=\"3\" max=\"").append(lastCol + 1).append("\" width=\"7.5\" customWidth=\"1\"/>");
        }
        sh.append("</cols><sheetData>");

        // 1行目
        sh.append("<row r=\"1\">");
        str(sh, "A1", "台番号", HEAD);
        str(sh, "B1", "機種名", HEAD);
        for (int i = 0; i < dates.size(); i++) {
            str(sh, col(2 + i * 3) + "1", dates.get(i), HEAD);
            empty(sh, col(3 + i * 3) + "1", HEAD);
            empty(sh, col(4 + i * 3) + "1", HEAD);
        }
        sh.append("</row>");
        // 2行目
        sh.append("<row r=\"2\">");
        empty(sh, "A2", HEAD);
        empty(sh, "B2", HEAD);
        for (int i = 0; i < dates.size(); i++) {
            str(sh, col(2 + i * 3) + "2", "X", HEAD);
            str(sh, col(3 + i * 3) + "2", "Y", HEAD);
            str(sh, col(4 + i * 3) + "2", "判定", HEAD);
        }
        sh.append("</row>");
        // データ
        int r = 3;
        for (Row row : rows) {
            sh.append("<row r=\"").append(r).append("\">");
            if (isInt(row.unit)) {
                sh.append("<c r=\"A").append(r).append("\" s=\"").append(TXT).append("\"><v>")
                  .append(Long.parseLong(row.unit)).append("</v></c>");
            }
            else str(sh, "A" + r, row.unit, TXT);
            str(sh, "B" + r, row.name, TXT);
            for (int i = 0; i < dates.size(); i++) {
                String cx = col(2 + i * 3) + r, cy = col(3 + i * 3) + r, cg = col(4 + i * 3) + r;
                if (row.xs[i] != null) num(sh, cx, row.xs[i], NUM); else empty(sh, cx, NUM);
                if (row.ys[i] != null) num(sh, cy, row.ys[i], NUM); else empty(sh, cy, NUM);
                String g = row.gs == null ? null : row.gs[i];
                if (g != null) str(sh, cg, g, GRADE); else empty(sh, cg, GRADE);
            }
            sh.append("</row>");
            r++;
        }
        sh.append("</sheetData>");
        sh.append("<mergeCells count=\"").append(2 + dates.size()).append("\">")
          .append("<mergeCell ref=\"A1:A2\"/><mergeCell ref=\"B1:B2\"/>");
        for (int i = 0; i < dates.size(); i++) {
            sh.append("<mergeCell ref=\"").append(col(2 + i * 3)).append("1:").append(col(4 + i * 3)).append("1\"/>");
        }
        sh.append("</mergeCells>");
        sh.append("<pageMargins left=\"0.7\" right=\"0.7\" top=\"0.75\" bottom=\"0.75\" header=\"0.3\" footer=\"0.3\"/>");
        sh.append("</worksheet>");

        String styles = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
                + "<numFmts count=\"1\"><numFmt numFmtId=\"164\" formatCode=\"0.0\"/></numFmts>"
                + "<fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/><family val=\"2\"/></font>"
                + "<font><b/><sz val=\"11\"/><name val=\"Calibri\"/><family val=\"2\"/></font></fonts>"
                + "<fills count=\"3\"><fill><patternFill patternType=\"none\"/></fill>"
                + "<fill><patternFill patternType=\"gray125\"/></fill>"
                + "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FFE2EFDA\"/><bgColor indexed=\"64\"/></patternFill></fill></fills>"
                + "<borders count=\"2\"><border><left/><right/><top/><bottom/><diagonal/></border>"
                + "<border><left style=\"thin\"><color rgb=\"FFBFBFBF\"/></left><right style=\"thin\"><color rgb=\"FFBFBFBF\"/></right>"
                + "<top style=\"thin\"><color rgb=\"FFBFBFBF\"/></top><bottom style=\"thin\"><color rgb=\"FFBFBFBF\"/></bottom><diagonal/></border></borders>"
                + "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>"
                + "<cellXfs count=\"5\">"
                + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>"
                + "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"2\" borderId=\"1\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\" vertical=\"center\"/></xf>"
                + "<xf numFmtId=\"164\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyNumberFormat=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\"/></xf>"
                + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyBorder=\"1\"/>"
                + "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyFont=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\"/></xf>"
                + "</cellXfs>"
                + "<cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles>"
                + "</styleSheet>";

        String safeSheet = sheetName.replaceAll("[\\\\/?*\\[\\]:]", " ");
        if (safeSheet.length() > 31) safeSheet = safeSheet.substring(0, 31);

        ZipOutputStream z = new ZipOutputStream(out);
        put(z, "[Content_Types].xml",
                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
                + "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
                + "<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>"
                + "</Types>");
        put(z, "_rels/.rels",
                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>"
                + "</Relationships>");
        put(z, "xl/workbook.xml",
                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" "
                + "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
                + "<sheets><sheet name=\"" + esc(safeSheet) + "\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>");
        put(z, "xl/_rels/workbook.xml.rels",
                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>"
                + "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>"
                + "</Relationships>");
        put(z, "xl/styles.xml", styles);
        put(z, "xl/worksheets/sheet1.xml", sh.toString());
        z.finish();
        z.flush();
    }

    private static String csvCell(String s) {
        if (s == null) return "";
        if (s.contains(",") || s.contains("\"") || s.contains("\n")) {
            return "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }

    public static void writeCsv(OutputStream out, List<String> dates, List<Row> rows) throws Exception {
        StringBuilder sb = new StringBuilder();
        sb.append('﻿'); // Excelで文字化けしないように
        sb.append("台番号,機種名");
        for (String d : dates) sb.append(',').append(d).append(",,");
        sb.append("\r\n,");
        for (int i = 0; i < dates.size(); i++) sb.append(",X,Y,判定");
        sb.append("\r\n");
        for (Row r : rows) {
            sb.append(csvCell(r.unit)).append(',').append(csvCell(r.name));
            for (int i = 0; i < dates.size(); i++) {
                sb.append(',').append(r.xs[i] == null ? "" : DataStore.fmt(r.xs[i]));
                sb.append(',').append(r.ys[i] == null ? "" : DataStore.fmt(r.ys[i]));
                sb.append(',').append(r.gs == null || r.gs[i] == null ? "" : r.gs[i]);
            }
            sb.append("\r\n");
        }
        out.write(sb.toString().getBytes(StandardCharsets.UTF_8));
        out.flush();
    }

    // ================= 台リストの読み込み =================

    private static final String[] UNIT_KEYS = {"unit", "台番号", "台番", "台no", "台no."};
    private static final String[] NAME_KEYS = {"machine_name", "機種名", "機種", "台名", "machine"};

    private static boolean matches(String v, String[] keys) {
        if (v == null) return false;
        String s = v.trim().toLowerCase();
        for (String k : keys) if (s.equals(k)) return true;
        return false;
    }

    private static String normUnit(String v) {
        if (v == null) return "";
        String s = v.trim();
        if (s.endsWith(".0")) s = s.substring(0, s.length() - 2);
        return s;
    }

    /** 表（行のリスト）から 台番号・機種名 を取り出す */
    public static List<DataStore.Machine> machinesFromTable(List<List<String>> table) {
        List<DataStore.Machine> out = new ArrayList<>();
        int hr = -1, uc = -1, nc = -1;
        for (int i = 0; i < Math.min(table.size(), 30) && hr < 0; i++) {
            List<String> row = table.get(i);
            int u = -1, n = -1;
            for (int j = 0; j < row.size(); j++) {
                if (u < 0 && matches(row.get(j), UNIT_KEYS)) u = j;
                else if (n < 0 && matches(row.get(j), NAME_KEYS)) n = j;
            }
            if (u >= 0 && n >= 0) {
                hr = i;
                uc = u;
                nc = n;
            }
        }
        if (hr < 0) { // 見出しがなければ 1列目=台番号, 2列目=機種名 とみなす
            hr = -1;
            uc = 0;
            nc = 1;
        }
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        for (int i = hr + 1; i < table.size(); i++) {
            List<String> row = table.get(i);
            if (row.size() <= Math.max(uc, nc)) continue;
            String u = normUnit(row.get(uc));
            String n = row.get(nc) == null ? "" : row.get(nc).trim();
            if (u.isEmpty() || n.isEmpty() || seen.contains(u)) continue;
            if (hr < 0 && !isInt(u)) continue;
            seen.add(u);
            out.add(new DataStore.Machine(u, n));
        }
        return out;
    }

    public static List<List<String>> readCsv(byte[] data) {
        String text = new String(data, StandardCharsets.UTF_8);
        if (text.indexOf('�') >= 0) {
            try {
                text = new String(data, Charset.forName("Shift_JIS"));
            } catch (Exception ignored) {
            }
        }
        if (text.startsWith("﻿")) text = text.substring(1);
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean q = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (q) {
                if (c == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                        cell.append('"');
                        i++;
                    } else q = false;
                } else cell.append(c);
            } else if (c == '"') {
                q = true;
            } else if (c == ',') {
                row.add(cell.toString());
                cell.setLength(0);
            } else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') i++;
                row.add(cell.toString());
                cell.setLength(0);
                rows.add(row);
                row = new ArrayList<>();
            } else cell.append(c);
        }
        if (cell.length() > 0 || !row.isEmpty()) {
            row.add(cell.toString());
            rows.add(row);
        }
        return rows;
    }

    private static Document parse(byte[] xml) throws Exception {
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(true);
        int off = 0;
        if (xml.length >= 3 && (xml[0] & 0xFF) == 0xEF && (xml[1] & 0xFF) == 0xBB && (xml[2] & 0xFF) == 0xBF) off = 3; // BOM除去
        return f.newDocumentBuilder().parse(new ByteArrayInputStream(xml, off, xml.length - off));
    }

    private static NodeList tags(Document d, String local) {
        return d.getElementsByTagNameNS("*", local);
    }

    private static NodeList tags(Element e, String local) {
        return e.getElementsByTagNameNS("*", local);
    }

    private static final String R_NS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";

    private static String textOf(Element e) {
        // <si> / <is> の中の <t> をつなげる（ふりがな <rPh> は除く）
        StringBuilder sb = new StringBuilder();
        NodeList ts = tags(e, "t");
        for (int i = 0; i < ts.getLength(); i++) {
            Node t = ts.item(i);
            Node p = t.getParentNode();
            if (p != null && "rPh".equals(p.getLocalName())) continue;
            sb.append(t.getTextContent());
        }
        return sb.toString();
    }

    private static int colIndex(String ref) {
        int n = 0;
        for (int i = 0; i < ref.length(); i++) {
            char c = ref.charAt(i);
            if (c >= 'A' && c <= 'Z') n = n * 26 + (c - 'A' + 1);
            else break;
        }
        return n - 1;
    }

    /** xlsxを読み込む。「回転率」シートがあればそれを、なければ最初のシートを読む。 */
    public static List<List<String>> readXlsx(InputStream in) throws Exception {
        Map<String, byte[]> files = new HashMap<>();
        ZipInputStream z = new ZipInputStream(in);
        ZipEntry e;
        while ((e = z.getNextEntry()) != null) {
            String n = e.getName();
            if (n.startsWith("xl/") && n.endsWith(".xml") || n.endsWith(".rels")) {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] buf = new byte[16384];
                int k;
                while ((k = z.read(buf)) > 0) bo.write(buf, 0, k);
                files.put(n, bo.toByteArray());
            }
        }
        z.close();

        // 共有文字列
        List<String> shared = new ArrayList<>();
        if (files.containsKey("xl/sharedStrings.xml")) {
            NodeList sis = tags(parse(files.get("xl/sharedStrings.xml")), "si");
            for (int i = 0; i < sis.getLength(); i++) shared.add(textOf((Element) sis.item(i)));
        }

        // シートを選ぶ
        String sheetPath = null;
        try {
            Document wb = parse(files.get("xl/workbook.xml"));
            Map<String, String> rel = new HashMap<>();
            Document rels = parse(files.get("xl/_rels/workbook.xml.rels"));
            NodeList rl = tags(rels, "Relationship");
            for (int i = 0; i < rl.getLength(); i++) {
                Element r = (Element) rl.item(i);
                String t = r.getAttribute("Target");
                if (t.startsWith("/")) t = t.substring(1);
                else if (!t.startsWith("xl/")) t = "xl/" + t;
                rel.put(r.getAttribute("Id"), t);
            }
            NodeList sheets = tags(wb, "sheet");
            String first = null;
            for (int i = 0; i < sheets.getLength(); i++) {
                Element s = (Element) sheets.item(i);
                String rid = s.getAttributeNS(R_NS, "id");
                if (rid == null || rid.isEmpty()) rid = s.getAttribute("r:id");
                String target = rel.get(rid);
                if (first == null) first = target;
                if ("回転率".equals(s.getAttribute("name"))) sheetPath = target;
            }
            if (sheetPath == null) sheetPath = first;
        } catch (Exception ignored) {
        }
        if (sheetPath == null || !files.containsKey(sheetPath)) sheetPath = "xl/worksheets/sheet1.xml";
        byte[] sheet = files.get(sheetPath);
        List<List<String>> table = new ArrayList<>();
        if (sheet == null) return table;

        NodeList rows = tags(parse(sheet), "row");
        for (int i = 0; i < rows.getLength(); i++) {
            Element row = (Element) rows.item(i);
            List<String> vals = new ArrayList<>();
            NodeList cells = tags(row, "c");
            for (int j = 0; j < cells.getLength(); j++) {
                Element c = (Element) cells.item(j);
                int ci = colIndex(c.getAttribute("r"));
                if (ci < 0) ci = vals.size();
                while (vals.size() < ci) vals.add("");
                String t = c.getAttribute("t");
                String v = "";
                if ("inlineStr".equals(t)) {
                    NodeList is = tags(c, "is");
                    if (is.getLength() > 0) v = textOf((Element) is.item(0));
                } else {
                    NodeList vn = tags(c, "v");
                    if (vn.getLength() > 0) v = vn.item(0).getTextContent();
                    if ("s".equals(t)) {
                        try {
                            v = shared.get(Integer.parseInt(v.trim()));
                        } catch (Exception ex) {
                            v = "";
                        }
                    }
                }
                if (ci < vals.size()) vals.set(ci, v); else vals.add(v);
            }
            table.add(vals);
        }
        return table;
    }
}
