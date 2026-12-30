import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Writes the hybrid invoices of this directory beside this file.
 *
 *     java dist/pages/Make.java
 *
 * run from the root of the repository with a JDK of 17 or later. Each one carries the corpus
 * invoice 01.01a in CII and pages that show it, or show something else: the same six lines in
 * one kind of font per page, the lines of another invoice, text in a font that does not say
 * which characters it draws, and a page that is a picture. The files are written object by
 * object, uncompressed, so that what a font says about its codes can be read in them.
 */
public final class Make {

    /** The corpus invoice in CII. */
    private static final Path CII =
            Path.of("conformance/kosit/business-cases/standard/01.01a-INVOICE_uncefact.xml");

    /** The example hybrid invoice, whose XMP packet the PDFs here carry. */
    private static final Path HYBRID = Path.of("conformance/pdf/factur-x.pdf");

    /** Where the files go: beside this one. */
    private static final Path HERE = Path.of("dist/pages");

    /** What a page says that shows the invoice. */
    private static final List<String> LINES = List.of("Rechnung 123456XX", "Datum 04.04.2016",
            "Netto 314,86 EUR", "USt. 7 % 22,04 EUR", "Gesamt 336,90 EUR",
            "IBAN DE79 0000 0000 1234 5678 90");

    /** What a page says that shows another one: a tenth of the amounts, another account. */
    private static final List<String> OTHERS = List.of("Rechnung 123456XX", "Datum 04.04.2016",
            "Netto 31,49 EUR", "USt. 7 % 2,20 EUR", "Gesamt 33,69 EUR",
            "IBAN DE89 3704 0044 0532 0130 00");

    /** The characters of both, each once, in the order a font of this file numbers them. */
    private static final String CHARACTERS = characters();

    public static void main(String[] args) throws IOException {
        byte[] cii = Files.readAllBytes(CII);
        byte[] xmp = between(Files.readAllBytes(HYBRID), "<?xpacket begin",
                "<?xpacket end=\"w\"?>");
        List<Font> kinds = List.of(trueType(), cff(), type1(), identity(true), type3(),
                standard());
        write("fonts.pdf", pdf(cii, xmp, kinds.stream().map(font -> page(font, LINES)).toList()));
        write("differs.pdf", pdf(cii, xmp, List.of(page(standard(), OTHERS))));
        write("no-unicode.pdf", pdf(cii, xmp, List.of(page(identity(false), LINES))));
        write("scan.pdf", pdf(cii, xmp, List.of(scan())));
    }

    private static String characters() {
        StringBuilder characters = new StringBuilder();
        for (String line : LINES) {
            characters.append(line);
        }
        for (String line : OTHERS) {
            characters.append(line);
        }
        StringBuilder once = new StringBuilder();
        characters.chars().distinct().sorted().forEach(c -> once.append((char) c));
        return once.toString();
    }

    // ---------------------------------------------------------------------- the fonts

    /**
     * A font as a page refers to it: its dictionary, the objects the dictionary refers to as
     * {@code @0}, {@code @1} and so on, how many bytes a code has and the code of the first of
     * the characters where the font numbers them itself, or -1 where it writes WinAnsi.
     */
    private record Font(String dictionary, List<byte[]> objects, int bytes, int first) {

        String show(String text) {
            StringBuilder hex = new StringBuilder("<");
            for (char c : text.toCharArray()) {
                int code = first < 0 ? c : CHARACTERS.indexOf(c) + first;
                hex.append(String.format(bytes == 2 ? "%04X" : "%02X", code));
            }
            return hex.append('>').toString();
        }
    }

    /** A TrueType font that is not embedded, with the encoding of Windows and its widths. */
    private static Font trueType() {
        return new Font("<< /Type /Font /Subtype /TrueType /BaseFont /CourierNew"
                + " /Encoding /WinAnsiEncoding /FirstChar 32 /LastChar 126 /Widths ["
                + "600 ".repeat(95).trim() + "] >>", List.of(), 1, -1);
    }

    /**
     * A subset in the compact font format that numbers its characters from 1 and says in a
     * ToUnicode map which they are. What stands in for its program is none: a reader that
     * looked for the characters there would find nothing.
     */
    private static Font cff() {
        return new Font("<< /Type /Font /Subtype /Type1 /BaseFont /ABCDEF+Compact"
                + " /FirstChar 1 /LastChar " + CHARACTERS.length() + " /Widths ["
                + "600 ".repeat(CHARACTERS.length()).trim() + "] /ToUnicode @0"
                + " /FontDescriptor << /Type /FontDescriptor /FontName /ABCDEF+Compact /Flags 4"
                + " /FontBBox [0 -200 600 800] /ItalicAngle 0 /Ascent 800 /Descent -200"
                + " /CapHeight 700 /StemV 80 /FontFile3 @1 >> >>",
                List.of(stream("", ascii(unicode(1, 1))),
                        stream("/Subtype /Type1C", ascii("no font program"))), 1, 1);
    }

    /** A Type 1 font that names the glyph of each of its codes, and has no other map. */
    private static Font type1() {
        StringBuilder names = new StringBuilder();
        for (char c : CHARACTERS.toCharArray()) {
            names.append(" /").append(glyph(c));
        }
        return new Font("<< /Type /Font /Subtype /Type1 /BaseFont /GHIJKL+Named"
                + " /FirstChar 1 /LastChar " + CHARACTERS.length() + " /Widths ["
                + "600 ".repeat(CHARACTERS.length()).trim() + "]"
                + " /Encoding << /Type /Encoding /Differences [1" + names + "] >>"
                + " /FontDescriptor << /Type /FontDescriptor /FontName /GHIJKL+Named /Flags 4"
                + " /FontBBox [0 -200 600 800] /ItalicAngle 0 /Ascent 800 /Descent -200"
                + " /CapHeight 700 /StemV 80 >> >>", List.of(), 1, 1);
    }

    /** A composite font with codes of two bytes that are the numbers of its glyphs. */
    private static Font identity(boolean mapped) {
        return new Font("<< /Type /Font /Subtype /Type0 /BaseFont /MNOPQR+Glyphs"
                + " /Encoding /Identity-H" + (mapped ? " /ToUnicode @0" : "")
                + " /DescendantFonts [<< /Type /Font /Subtype /CIDFontType2"
                + " /BaseFont /MNOPQR+Glyphs /CIDToGIDMap /Identity /DW 600"
                + " /CIDSystemInfo << /Registry (Adobe) /Ordering (Identity) /Supplement 0 >>"
                + " /FontDescriptor << /Type /FontDescriptor /FontName /MNOPQR+Glyphs /Flags 4"
                + " /FontBBox [0 -200 600 800] /ItalicAngle 0 /Ascent 800 /Descent -200"
                + " /CapHeight 700 /StemV 80 >> >>] >>",
                mapped ? List.of(stream("", ascii(unicode(2, 36)))) : List.of(), 2, 36);
    }

    /** A font whose glyphs are drawn by the page description itself: here, one bar each. */
    private static Font type3() {
        StringBuilder names = new StringBuilder();
        StringBuilder procedures = new StringBuilder();
        for (int i = 1; i <= CHARACTERS.length(); i++) {
            names.append(" /g").append(i);
            procedures.append(" /g").append(i).append(" @1");
        }
        return new Font("<< /Type /Font /Subtype /Type3 /FontBBox [0 0 600 700]"
                + " /FontMatrix [0.001 0 0 0.001 0 0] /FirstChar 1 /LastChar "
                + CHARACTERS.length() + " /Widths ["
                + "600 ".repeat(CHARACTERS.length()).trim() + "] /Resources << >>"
                + " /Encoding << /Type /Encoding /Differences [1" + names + "] >>"
                + " /CharProcs <<" + procedures + " >> /ToUnicode @0 >>",
                List.of(stream("", ascii(unicode(1, 1))),
                        stream("", ascii("600 0 50 0 550 700 d1 50 0 500 700 re f"))), 1, 1);
    }

    /** One of the fourteen fonts every reader has, not embedded and without its widths. */
    private static Font standard() {
        return new Font("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica"
                + " /Encoding /WinAnsiEncoding >>", List.of(), 1, -1);
    }

    /** The ToUnicode map of the characters, numbered from a code of one or two bytes. */
    private static String unicode(int bytes, int first) {
        String code = bytes == 2 ? "<%04X>" : "<%02X>";
        StringBuilder map = new StringBuilder("/CIDInit /ProcSet findresource begin\n"
                + "12 dict begin\nbegincmap\n/CMapName /Page def\n/CMapType 2 def\n"
                + "1 begincodespacerange\n" + (bytes == 2 ? "<0000> <FFFF>" : "<00> <FF>")
                + "\nendcodespacerange\n" + CHARACTERS.length() + " beginbfchar\n");
        for (int i = 0; i < CHARACTERS.length(); i++) {
            map.append(String.format(code + " <%04X>\n", first + i, (int) CHARACTERS.charAt(i)));
        }
        return map.append("endbfchar\nendcmap\nend\nend\n").toString();
    }

    /** The name of the glyph of a character. */
    private static String glyph(char c) {
        if (c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z') {
            return String.valueOf(c);
        }
        return switch (c) {
            case ' ' -> "space";
            case '%' -> "percent";
            case ',' -> "comma";
            case '.' -> "period";
            default -> List.of("zero", "one", "two", "three", "four", "five", "six", "seven",
                    "eight", "nine").get(c - '0');
        };
    }

    // ---------------------------------------------------------------------- the pages

    /** A page: its resources, the objects they refer to as {@code @0} and on, and its content. */
    private record Page(String resources, List<byte[]> objects, String content) {
    }

    private static Page page(Font font, List<String> lines) {
        StringBuilder content = new StringBuilder("BT /F1 11 Tf 18 TL 60 760 Td\n");
        for (String line : lines) {
            content.append(font.show(line)).append(" Tj T*\n");
        }
        return new Page("<< /Font << /F1 " + font.dictionary() + " >> >>", font.objects(),
                content.append("ET").toString());
    }

    /** A page that is one picture: grey bars, as a scan of a text looks from far away. */
    private static Page scan() {
        byte[] rows = new byte[16];
        for (int i = 0; i < rows.length; i++) {
            rows[i] = (byte) (i % 2 == 0 ? 0xff : 0x03);
        }
        return new Page("<< /XObject << /Im1 @0 >> >>",
                List.of(stream("/Type /XObject /Subtype /Image /Width 8 /Height 16"
                        + " /ColorSpace /DeviceGray /BitsPerComponent 1", rows)),
                "q 475 0 0 300 60 480 cm /Im1 Do Q");
    }

    // ---------------------------------------------------------------------- the file

    /**
     * A hybrid invoice over some pages: the invoice attached as {@code factur-x.xml}, named in
     * the name tree and in the catalog's {@code /AF} array, and an XMP packet.
     */
    private static byte[] pdf(byte[] invoice, byte[] xmp, List<Page> pages) {
        Map<Integer, byte[]> objects = new TreeMap<>();
        objects.put(1, ascii("<< /Type /Catalog /Pages 2 0 R /Metadata 3 0 R"
                + " /Names << /EmbeddedFiles << /Names [(factur-x.xml) 4 0 R] >> >>"
                + " /AF [4 0 R] >>"));
        objects.put(3, stream("/Type /Metadata /Subtype /XML", xmp));
        objects.put(4, ascii("<< /Type /Filespec /F (factur-x.xml) /UF (factur-x.xml)"
                + " /AFRelationship /Alternative /EF << /F 5 0 R /UF 5 0 R >> >>"));
        objects.put(5, stream("/Type /EmbeddedFile /Subtype /text#2Fxml /Params << /Size "
                + invoice.length + " >>", invoice));
        List<Integer> kids = new ArrayList<>();
        int next = 6;
        for (Page page : pages) {
            int number = next++;
            int content = next++;
            String resources = page.resources();
            for (int i = 0; i < page.objects().size(); i++) {
                objects.put(next, page.objects().get(i));
                resources = resources.replace("@" + i, next++ + " 0 R");
            }
            objects.put(number, ascii("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842]"
                    + " /Resources " + resources + " /Contents " + content + " 0 R >>"));
            objects.put(content, stream("", ascii(page.content())));
            kids.add(number);
        }
        StringBuilder tree = new StringBuilder("<< /Type /Pages /Kids [");
        kids.forEach(kid -> tree.append(kid).append(" 0 R "));
        objects.put(2, ascii(tree.toString().trim() + "] /Count " + kids.size() + " >>"));

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(ascii("%PDF-1.7\n"));
        out.writeBytes(new byte[] {'%', (byte) 0xe2, (byte) 0xe3, (byte) 0xcf, (byte) 0xd3, '\n'});
        StringBuilder table = new StringBuilder("xref\n0 " + (objects.size() + 1)
                + "\n0000000000 65535 f \n");
        objects.forEach((number, object) -> {
            table.append(String.format("%010d 00000 n \n", out.size()));
            out.writeBytes(ascii(number + " 0 obj\n"));
            out.writeBytes(object);
            out.writeBytes(ascii("\nendobj\n"));
        });
        int xref = out.size();
        table.append("trailer\n<< /Size ").append(objects.size() + 1).append(" /Root 1 0 R >>\n")
                .append("startxref\n").append(xref).append("\n%%EOF\n");
        out.writeBytes(ascii(table.toString()));
        return out.toByteArray();
    }

    /** A stream object of the given dictionary entries and content. */
    private static byte[] stream(String entries, byte[] content) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(ascii("<< " + (entries.isEmpty() ? "" : entries + " ") + "/Length "
                + content.length + " >>\nstream\n"));
        out.writeBytes(content);
        out.writeBytes(ascii("\nendstream"));
        return out.toByteArray();
    }

    private static byte[] ascii(String text) {
        return text.getBytes(StandardCharsets.US_ASCII);
    }

    /** The bytes from the start of one marker to the end of another. */
    private static byte[] between(byte[] bytes, String start, String end) {
        int from = indexOf(bytes, ascii(start), 0);
        int to = indexOf(bytes, ascii(end), from) + end.length();
        return Arrays.copyOfRange(bytes, from, to);
    }

    private static int indexOf(byte[] bytes, byte[] marker, int from) {
        for (int at = from; at <= bytes.length - marker.length; at++) {
            if (Arrays.equals(bytes, at, at + marker.length, marker, 0, marker.length)) {
                return at;
            }
        }
        throw new IllegalStateException("not found: "
                + new String(marker, StandardCharsets.US_ASCII));
    }

    private static void write(String name, byte[] bytes) throws IOException {
        Files.write(HERE.resolve(name), bytes);
    }
}
