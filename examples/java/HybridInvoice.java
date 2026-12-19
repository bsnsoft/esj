import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.bindings.CiiWriter;
import de.bsnsoft.esj.bindings.WriteResult;
import de.bsnsoft.esj.bindings.WriterOptions;
import de.bsnsoft.esj.invoice.Invoice;
import de.bsnsoft.esj.invoice.Line;
import de.bsnsoft.esj.invoice.Party;
import de.bsnsoft.esj.invoice.PaymentMeans;
import de.bsnsoft.esj.invoice.PaymentTerms;
import de.bsnsoft.esj.invoice.Vat;
import de.bsnsoft.esj.invoice.code.Country;
import de.bsnsoft.esj.invoice.code.CurrencyCode;
import de.bsnsoft.esj.invoice.code.Unit;
import de.bsnsoft.esj.json.Canonicalizer;
import de.bsnsoft.esj.json.EsjWriter;
import de.bsnsoft.esj.model.Registry;
import de.bsnsoft.esj.pdf.EmbedOptions;
import de.bsnsoft.esj.pdf.EmbeddedFile;
import de.bsnsoft.esj.pdf.FacturX;
import de.bsnsoft.esj.pdf.FacturXProfile;
import de.bsnsoft.esj.pdf.PdfContainer;
import de.bsnsoft.esj.pdf.PdfInvoiceImporter;
import de.bsnsoft.esj.render.PdfRenderer;
import de.bsnsoft.esj.render.RenderLanguage;
import de.bsnsoft.esj.render.RenderOptions;
import de.bsnsoft.esj.rules.RuleFinding;
import de.bsnsoft.esj.rules.en16931.En16931Pack;
import de.bsnsoft.esj.syntax.SyntaxReport;
import de.bsnsoft.esj.syntax.SyntaxValidator;
import de.bsnsoft.esj.typed.build.BuildException;
import de.bsnsoft.esj.typed.build.Profile;
import de.bsnsoft.esj.validate.ValidationStatus;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

/**
 * Invoice data to a hybrid PDF and back, and the three places the business rules are checked.
 *
 * <p>The program writes {@code invoice.pdf} and {@code invoice.esj.json} into the directory
 * named as its first argument, or into the working directory when it is given none.
 * {@code examples/README.md} has the command line that runs it against the built modules.
 */
public final class HybridInvoice {

    private HybridInvoice() {
    }

    /**
     * Runs the six steps and prints what each of them found.
     *
     * @param args the directory the two files are written into, optional
     * @throws IOException if one of the two files cannot be written
     */
    public static void main(String[] args) throws IOException {
        Path out = Path.of(args.length > 0 ? args[0] : ".");

        // 1. The invoice in the words of the domain. build() derives the line amounts, the
        // VAT breakdown and the totals, and refuses what EN 16931 does not accept.
        SemanticDocument invoice = Invoice.create(Profile.EN16931)
                .number("RE-2026-0042")
                .issued(LocalDate.of(2026, 5, 12))
                .currency(CurrencyCode.EUR)
                .seller(Party.named("Example GmbH").vatId("DE123456789")
                        .address("Musterweg 12", "10117", "Beispielstadt", Country.DE))
                .buyer(Party.named("Muster AG").vatId("DE987654321")
                        .address("Beispielallee 3", "20095", "Musterstadt", Country.DE))
                .payment(PaymentMeans.sepaCreditTransfer("DE89370400440532013000"),
                        PaymentTerms.days(30, "Payable within 30 days without deduction."))
                .line(Line.of("Sensor module SM-100").quantity(100, Unit.PIECE)
                        .unitPrice("12").vat(Vat.standard(19)))
                .line(Line.of("Mounting kit MK-12").quantity(20, Unit.PIECE)
                        .unitPrice("4.50").vat(Vat.standard(19)))
                .build();

        // 2. The same invoice checked as step 4 attaches it, in two more places: the rule pack
        // over the document, whatever syntax it arrived in, and the official XSD and Schematron
        // over the very bytes that are sent. The notes of the writer name every term the cross
        // industry invoice has no place for.
        WriteResult attached = CiiWriter.writeWithReport(invoice, WriterOptions.defaults());
        List<RuleFinding> findings = En16931Pack.engine(Registry.en16931()).evaluate(invoice);
        SyntaxReport official = SyntaxValidator.validate(attached.xml());
        boolean sound = attached.report().isFaithful()
                && findings.stream().noneMatch(RuleFinding::fatal)
                && official.verdict() == ValidationStatus.VALID;
        attached.report().notes().forEach(note -> System.out.println("write note: " + note));
        System.out.println("rule findings: " + findings.size());
        official.ran().forEach(run -> System.out.println("ran: " + run.component()));
        System.out.println("official verdict: " + official.verdict());

        // 3. The pages a person reads: a PDF/A-3b file, drawn from the document alone. Where the
        // check held, the first page says what the file carries: "EN 16931:2017 via ESJ".
        byte[] pages = new PdfRenderer().render(invoice,
                RenderOptions.defaults().withLanguage(RenderLanguage.ENGLISH).withHybrid(sound));

        // 4. The invoice embedded as Factur-X, the one attachment of the file. The ESJ
        // document is stored beside the PDF as a file of its own.
        byte[] hybrid = FacturX.embed(pages, invoice,
                EmbedOptions.defaults().withProfile(FacturXProfile.EN_16931));
        Files.write(out.resolve("invoice.pdf"), hybrid);
        Files.write(out.resolve("invoice.esj.json"), EsjWriter.pretty().toBytes(invoice));

        // 5. Read the file back. The container says what it carries, and the semantic digest
        // of the document that comes out of it is the digest of the document that went in.
        try (PdfContainer container = PdfContainer.open(hybrid)) {
            for (EmbeddedFile file : container.embeddedFiles()) {
                System.out.println("attachment: " + file.name()
                        + " (" + file.declaredMediaType().orElse("no media type")
                        + ", " + file.associatedRelationship().orElse("not associated") + ")");
            }
        }
        SemanticDocument read = PdfInvoiceImporter.importPdf(hybrid).document();
        System.out.println("digest written: " + Canonicalizer.semanticDigest(invoice));
        System.out.println("digest read:    " + Canonicalizer.semanticDigest(read));

        // 6. The first of the three places the business rules are checked is build() in step 1,
        // and it refuses. This seller states no VAT identifier and the line is standard rated.
        try {
            Invoice.create(Profile.EN16931)
                    .number("RE-2026-0043")
                    .issued(LocalDate.of(2026, 5, 12))
                    .currency(CurrencyCode.EUR)
                    .seller(Party.named("Example GmbH")
                            .address("Musterweg 12", "10117", "Beispielstadt", Country.DE))
                    .buyer(Party.named("Muster AG").vatId("DE987654321")
                            .address("Beispielallee 3", "20095", "Musterstadt", Country.DE))
                    .payment(PaymentMeans.sepaCreditTransfer("DE89370400440532013000"),
                            PaymentTerms.days(30, "Payable within 30 days without deduction."))
                    .line(Line.of("Sensor module SM-100").quantity(100, Unit.PIECE)
                            .unitPrice("12").vat(Vat.standard(19)))
                    .build();
        } catch (BuildException refused) {
            refused.report().lines().forEach(line -> System.out.println("refused: " + line));
        }

        // The record of all this for an audit is one command over the file just written:
        //   esj validate invoice.pdf --report proof.pdf
    }
}
