package de.bsnsoft.esj.cli;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.filespecification.PDComplexFileSpecification;

/**
 * Hybrid invoices whose data states what no invoice should: an account that is none, a date
 * that is none, numbers without end and characters nobody sees. Whatever the pages are asked
 * for, the verdict is about the data.
 */
public final class OddInvoices {

    private static final String EXAMPLE = "examples/standard-invoice.esj.json";

    /** The account, the number, the date, the VAT rate and the total of each invoice. */
    private static final List<List<String>> STATED = List.of(
            List.of("DE89370400440532013000", "RE-2026-0042", "20260203", "19", "2915.5"),
            List.of("1234567890", "RE\t2026", "20261340", "1E5", "1E5"),
            List.of("DE88370400440532013000", "\u202eRE-2026-0042", "x", "abc", "abc"),
            List.of("DE89-3704-0044-0532-0130-00", "\u200b", "", "-19", "1E-999999"),
            List.of("IBAN DE89370400440532013000", "\u007fRE\u0085", "00000000", "1E999999999",
                    "9".repeat(60) + ".00"),
            List.of("DE89\u200b370400440532013000", "x".repeat(300), "2026-02-03", "", ""),
            List.of("\u200b", "1E5", "20260230", "19.0000000000000000000000001", "-"),
            List.of("\u202e\u0085DE89", " ", "1E5", "NaN", "2915,50"),
            List.of("x".repeat(300), "'\"%s\\u0041{}", "99991231", "19 %", "0x1F"),
            List.of("1E5", "-", "20260203", "0.0", "1E400"));

    private static final byte[] SOUND = sound();

    private OddInvoices() {
        throw new AssertionError("no instances");
    }

    /** Returns how many there are. The first is a sound one. */
    public static int count() {
        return STATED.size();
    }

    /**
     * Returns one of them.
     *
     * @param number which one, from zero on
     * @return the bytes of the PDF
     */
    public static byte[] of(int number) {
        List<String> stated = STATED.get(number);
        List<String> before = STATED.get(0);
        try (PDDocument document = Loader.loadPDF(SOUND)) {
            PDComplexFileSpecification file = document.getDocumentCatalog().getNames()
                    .getEmbeddedFiles().getNames().values().iterator().next();
            String xml = new String(file.getEmbeddedFile().toByteArray(),
                    StandardCharsets.UTF_8);
            for (int i = 0; i < stated.size(); i++) {
                String element = List.of("IBANID>", "ram:ID>", "format=\"102\">",
                        "RateApplicablePercent>", "GrandTotalAmount>").get(i);
                String from = element + before.get(i) + "<";
                if (!xml.contains(from)) {
                    throw new IllegalStateException("the example has no " + from);
                }
                xml = xml.replace(from, element + stated.get(i).replace("&", "&amp;")
                        .replace("<", "&lt;") + "<");
            }
            try (OutputStream out = file.getEmbeddedFile().getCOSObject()
                    .createOutputStream(COSName.FLATE_DECODE)) {
                out.write(xml.getBytes(StandardCharsets.UTF_8));
            }
            ByteArrayOutputStream odd = new ByteArrayOutputStream();
            document.save(odd);
            return odd.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static byte[] sound() {
        ByteArrayOutputStream pdf = new ByteArrayOutputStream();
        ByteArrayOutputStream error = new ByteArrayOutputStream();
        int code = Main.run(new String[] {"render", "-", "--layout",
            "letter", "--embed", "cii", "--out", "-"},
                new ByteArrayInputStream(Fixtures.bytes(EXAMPLE)), pdf, error);
        if (code != ExitCode.SUCCESS) {
            throw new IllegalStateException(error.toString(StandardCharsets.UTF_8));
        }
        return pdf.toByteArray();
    }
}
