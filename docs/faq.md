# FAQ

*Part of [EN16931 Semantic JSON](../README.md).* German: [`faq-de.md`](faq-de.md).

Each question is answered by one command or one snippet. Put your own file where a line says
`invoice.xml` (UBL or CII), `invoice.pdf` (Factur-X or ZUGFeRD), `invoice.esj.json` (an ESJ
document), `letterhead.json` (a render template) or `pages.pdf` (a PDF/A-3 file without an
invoice).

A test runs every `esj` line over files of the repository, except the one that needs an installed
veraPDF and the one that fetches over the network. Every other block is copied as it stands from
the page it links to, where a test runs it.

## Reading

**How do I read an e-invoice, whichever syntax it came in?**
```sh
esj convert invoice.xml                     # UBL, CII or invoice.pdf in; the ESJ document out
```

**How do I get one value, such as the invoice number or the total?**
```sh
esj get invoice.xml /BT-1                   # the invoice number
esj get invoice.pdf /BG-22/BT-112           # the total with VAT, straight from the hybrid PDF
```

**How do I get one invoice line?**
```sh
esj get invoice.xml /BG-25/0/BT-131         # the net amount of the first line
```

**How do I see every value at once?**
```sh
esj list invoice.xml                        # one line per term: path, type, value
```

**How do I see at a glance what a file is?**
```sh
esj inspect invoice.pdf                     # syntax, profile, parties, totals, digests; exit 9, never a verdict
```

**How do I get the XML out of a ZUGFeRD PDF?**
```sh
esj extract invoice.pdf --list
esj extract invoice.pdf --out factur-x.xml
```

**How do I make an e-invoice readable?**
```sh
esj render invoice.xml --html --out invoice.html   # one self-contained page
esj render invoice.xml --out invoice.pdf           # a PDF/A-3b file
```

**Can I read an invoice in the terminal?**
```sh
esj render invoice.xml --text --out -              # plain text, as wide as the terminal
esj view invoice.pdf --text --report               # the same, and the result of the check under it
```

## Checking

**How do I validate an e-invoice?**
```sh
esj validate invoice.xml                    # XML Schema, Schematron and business rules; VALID, exit 0
```

**How do I check an XRechnung against the KoSIT rules?**
```sh
esj validate invoice.xml                    # the pack follows BT-24: xrechnung/3.0.2/2026-10-12
esj validate --extension xrechnung invoice.xml   # with the extension terms of XRechnung checked too
```

**How do I check a Peppol BIS Billing 3.0 invoice?** Fetch the Peppol rules once, then validate
with them. The Peppol artefacts may not be redistributed, so esj carries a recipe and builds the
pack on your machine ([`validation.md`](validation.md#packs-made-on-this-machine)).
```sh
esj packs fetch peppol-bis-billing --into esj-packs   # once, over the network: release 3.0.22, SHA-256 checked, compiled here
esj validate --packs esj-packs invoice.xml  # or ESJ_PACKS=esj-packs; the pack follows BT-24
```

**How do I check a Factur-X or ZUGFeRD PDF, the container and the invoice?** Validate the PDF:
ESJ checks the file and the invoice inside it. Files of BASIC and EXTENDED are judged by the rules of their profile, those of ZUGFeRD 2.6
([`validation.md`](validation.md#zugferd-and-factur-x)).
```sh
esj validate invoice.pdf                    # Container: OK / Invoice: VALID
```

**How do I check that the page shows what the XML says?** The checks look for the IBAN, the number,
the dates, the totals and the VAT of the XML in the text of the pages, and warn
([`page-checks.md`](page-checks.md)). A due date may stand there as days: `Zahlbar innerhalb von
30 Tagen`. If the XML names the last day of the cash discount and the page grants longer, that is a
warning too. The delivery date may stand there as its month, `Leistung im Dezember 2026`, and where
the page names no other date, it is not compared. The verdict stays.
```sh
esj validate invoice.pdf                    # esj checks: each value with its page, or "not on the page"
esj validate invoice.pdf --marked marked.pdf   # the pages with a green box around each value found
```

**How do I prove compliance in one file?**
```sh
esj validate invoice.pdf --report proof.pdf # or proof.html: digests, packs, findings, the invoice
```

**What should I do with an invoice I received?** Beside the verdict, ESJ gives one of six answers,
such as *No issues found* or *Ask for a correction*, with its points in German and English. A
preview ([`answer.md`](answer.md)).
```sh
esj validate invoice.xml                    # Answer: No issues found, on the line before the verdict
esj validate invoice.xml --badge answer.svg   # the answer as a small SVG picture; --badge-lang en for English
```

**The page names another account. What now?** Do not pay yet. Where the account on the page is in
another country than the one in the data, or the other way round, the answer is *Do not pay: check
the account*: call the supplier on a number you already know. Another account in the same country
is a point to review ([`answer.md`](answer.md#how-much-a-difference-between-page-and-data-weighs)).
```sh
esj validate invoice.pdf                    # the rows of esj checks, and the answer before the verdict
```

**How do I show that an invoice comes from me, and check one I received?** Sign it with a key of
your own whose public half stands in the DNS of your domain. The recipient sees which domain signed and
whether the file was changed. A preview ([`signature.md`](signature.md)).
```sh
esj keys new --out 2027a.pem --domain example.de --selector 2027a   # once; prints the record for the DNS
esj sign invoice.xml --key 2027a.pem --domain example.de --selector 2027a --out signed.xml
esj validate --check-signature signed.xml   # asks the DNS; Signature: intact — example.de signed exactly these bytes
```

**How do I validate PDF/A instead of believing the declaration?**
```sh
esj validate invoice.pdf --verapdf /opt/verapdf   # a veraPDF of your own, never bundled
```

**How do I check the business rules on the data, without XML?**
```sh
esj validate invoice.esj.json               # the rule pack over the terms; the artefacts over the CII written in memory
```

**How do I tell whether two files are the same invoice, in UBL, CII or PDF?**
```sh
esj diff invoice.xml invoice.pdf            # the same semantic digest: no difference, exit 0
```

**How do I get a result a program can read?**
```sh
esj validate invoice.xml --output json      # invoice.ok, syntax.findings, rules.findings, reasons
```

**How do I tell "invalid" from "could not be checked"?** Read the exit code: 0 `VALID`, 1 `INVALID`,
9 `INDETERMINATE` with `reasons`, 7 a limit and no verdict ([`cli.md`](cli.md#exit-codes)).

**Why is an invoice that names an extension `INDETERMINATE`, not `INVALID`?** Because ESJ has no
rules for that extension, and an extension such as the French
`…#conformant#urn.cpro.gouv.fr:1p0:extended-ctc-fr` may relax rules of EN 16931. Without
its rules, findings against the core model are listed as warnings and do not decide. Bring its rules
with `--packs`, or name a pack to ask strictly for the core model
([`validation.md`](validation.md#when-a-profile-brings-no-rules-with-it)).
```sh
esj validate --pack xrechnung/3.0.2/2026-10-12 invoice.xml   # the core rules decide: a broken one is INVALID
```

**Why does a Greek VAT identifier `EL…` pass, when the official Schematron refuses it?** Because
EN 16931-1 admits the prefix `EL`, and release 1.3.17 of the EN 16931 Schematron refuses it by
mistake. The pack names
this as a known defect. The finding is a warning with a link to the issue, and the invoice stays
`VALID`. A recipient whose validator runs the rule unchanged refuses it; `--as-published` gives that
answer ([`validation.md`](validation.md#known-defects-of-published-rules)).
```sh
esj validate --as-published invoice.xml      # every finding at the level of the published artefact
```

**How do I check only the schema of a very large file?**
```sh
esj validate --schema-only invoice.xml       # schema and native rules; INDETERMINATE, exit 9, unless the schema refuses it
```

**What do the two lines above the verdict say?** Whether the invoice meets the rules of the core
model of EN 16931, and the rules of the profile it names. An EXTENDED invoice may break a core rule
its profile allows and still be `VALID`; an XRechnung may meet every core rule and break one of its
own. The lines never change the verdict ([`validation.md`](validation.md#core-rules-and-profile-rules)).

**Which official artefacts run, in which version?**
```sh
esj --list-packs                            # XML Schema, EN 16931 Schematron, XRechnung Schematron, licences
```

## Storing and querying

**How do I store an e-invoice?**
```sql
CREATE TABLE invoice (
    id              BIGSERIAL PRIMARY KEY,
    document        JSONB     NOT NULL,
    semantic_digest CHAR(64)  NOT NULL
);
```

**How do I query invoices in the database?**
```sql
SELECT document -> 'values' ->> '/BT-1' AS invoice_number
  FROM invoice
 WHERE document -> 'values' ->> '/BG-4/BT-27' = ?
```

**How do I index the invoice number?**
```sql
CREATE INDEX invoice_number_idx ON invoice ((document -> 'values' ->> '/BT-1'));
```

**How do I recognize a duplicate, whichever syntax it came in?**
```sh
esj canonicalize invoice.xml --digest       # semantic: the same for the UBL and the CII of one invoice
```

**How do I tell a changed invoice from a changed file?**
```sh
esj canonicalize invoice.esj.json --digest  # semantic: the content; document: the whole file
```

**Do documents stored in format 0.1 stay as they are?** Yes. A reader of format 1.0 reads a
document of version 0.1 and writes it in that version. Its canonical bytes and both digests stay
the same. A document you create now carries `1.0` ([`compatibility.md`](compatibility.md#the-format)).

**How do I keep the link to the bytes that arrived?**
```sh
esj convert invoice.xml                     # ends with "source": the syntax and the SHA-256 of the input
```

## Producing

**How do I produce an e-invoice from my own data without knowing UBL or CII?**
```sh
esj convert invoice.esj.json --to ubl --out invoice.ubl.xml   # or --to cii
```

**How do I convert UBL to CII, or back?**
```sh
esj convert invoice.xml --to cii --out invoice.cii.xml
```

**How do I get a good-looking PDF on my own letterhead?**
```sh
esj render invoice.esj.json --template letterhead.json --out invoice.pdf   # the letter layout, DIN 5008
```

**How do I produce a Factur-X or ZUGFeRD PDF?**
```sh
esj render invoice.esj.json --template letterhead.json --embed cii --out invoice.pdf
```

**How do I attach an e-invoice to a PDF I already have?**
```sh
esj embed pages.pdf invoice.esj.json --out invoice.pdf   # the invoice XML attached; PDF/A-3 stays what it was
```

**Can I leave out the mark `EN 16931:2017 via ESJ`?** Yes, with `--mark none` or `"mark": "none"` in
the template. `--mark plain` sets it without a frame. The mark says that the PDF carries the invoice
as structured data. It is your statement about the file, not a certificate
([`letter-layout.md`](letter-layout.md#the-mark-of-a-hybrid-invoice)).
```sh
esj render invoice.esj.json --template letterhead.json --embed cii --mark none --out invoice.pdf
```

**Does the letter show everything the invoice says?** Everything except a short closed list:
technical entries such as the specification identifier BT-24, and the contact at the buyer. No
particular German VAT law asks for is on it. `esj render` names the ones this invoice carries on the
error stream, and `--details all` prints them
([the list](letter-layout.md#what-the-letter-leaves-out)).
```sh
esj render invoice.esj.json --details all --out invoice.pdf
```

**How does a GiroCode get onto the invoice?**
```sh
esj render invoice.esj.json --out invoice.pdf   # the letter layout puts it in the payment block, where the invoice states a credit transfer
```

**How do I show a consumer the gross prices (B2C)?**
```sh
esj render examples/b2c-gross.esj.json --extension b2c --template examples/templates/gross.json --out invoice.pdf
```

**How do I issue a final invoice after partial invoices?** Name each partial invoice in BG-3. Put
the partial amounts paid as one sum into BT-113, and the details into BT-22 or an embedded
attachment (BG-24). `derive()` computes the amount due, BT-115, with BT-113 taken off. In the
domain API you call `precedingInvoice(number, issued)`, `paidAmount(...)`, `note(...)` and
`attachment(Attachment.embedded(...))`. The BMF letter of 15 October 2026 allows this until 30 June
2030 (Rn. 3 f., [`legal-de.md`](legal-de.md)).

**How do I invoice construction work with a bill of quantities?** Write the trades as invoice
lines. Add the bill of quantities as an embedded human-readable attachment (BG-24) or, structured,
as the sub-lines BG-DEX-01 of the XRechnung extension (BMF letter of 15 October 2026, Rn. 13 f.).
```sh
esj get --extension xrechnung conformance/kosit/business-cases/extension/04.01a-INVOICE_ubl.xml /BG-25/0/BG-DEX-01/0/BT-131   # the net amount of the first sub-line of line 1
```

**How do I correct an invoice?** Send an e-invoice of a correction type: 384, a credit note (381,
`Invoice.creditNote(profile)`) or a self-billed invoice (389). It names the corrected invoice in
BG-3 (`precedingInvoice(number, issued)`), and the letter layout prints that reference under the
title (BMF letter of 15 October 2026, Rn. 20 f.).
```sh
esj render examples/credit-note.esj.json --out credit-note.pdf   # the title names the credit note, the line under it the invoice it corrects
```

**How do I lift an invoice to EN 16931-1:2026, the edition supported as a preview?**
```sh
esj upgrade invoice.esj.json --to 2026 --out invoice-2026.esj.json   # names every open point, never rounds
```

## Integrating

**How do I call it from a service, for input I do not trust?**
```sh
java -Xmx512m -XX:+ExitOnOutOfMemoryError -jar esj.jar validate - --output json --max-runtime 30s < invoice.xml
```

**How do I process very large invoices, 80 MB and 300 000 lines?**
```sh
esj validate --limits large --max-runtime 10m invoice.xml   # streaming reader; rules linear in the lines
```

**How do I get it onto a machine without Java?**
```sh
dist/package.sh native                      # a native executable; also runtime-image, docker, zip
```

**How do I map an e-invoice into my own data model?**
```sh
esj list invoice.xml --format json          # one object per term: path, datatype, value
```

**How do I use it from TypeScript?** ([`bindings-ts.md`](bindings-ts.md))
```ts
const document = readDocumentOrThrow(await readFile('invoice.esj.json'));
document.values.get('/BG-25/0/BT-131');           // { value: '1080' }
```

**How do I use it from C#?** ([`bindings-csharp.md`](bindings-csharp.md))
```csharp
SemanticDocument invoice = EsjReader.Strict().Read(File.ReadAllBytes("invoice.esj.json"));

string digest = Canonicalizer.SemanticDigest(invoice);
```

## Java

The snippets come from [`getting-started.md`](getting-started.md), [`java-api.md`](java-api.md),
[`b2c.md`](b2c.md) and the README.

**How do I read an e-invoice in Java?**
```java
SemanticDocument fromXml = new StreamingReader().read(Files.readAllBytes(xmlFile)).document();
SemanticDocument fromPdf = PdfInvoiceImporter.importPdf(Files.readAllBytes(pdfFile)).document();
```

**How do I read by name instead of by term number?**
```java
Invoice invoice = En16931.view(document);
LocalDate issueDate = invoice.issueDate();
String sellerName = invoice.seller().name();
BigDecimal amountDue = invoice.documentTotals().amountDueForPayment();
```

**How do I write an invoice in the words of the domain?** The chain continues with seller, buyer,
payment and lines. `build()` derives the totals and checks layers L2 and L3 and the fatal rules.
```java
SemanticDocument document = Invoice.create(Profile.EN16931)
        .number("RE-2026-0211")
        .issued(LocalDate.of(2026, 5, 12))
        .currency(CurrencyCode.EUR)
```

**How do I change an existing invoice?**
```java
InvoiceEditor amended = En16931.edit(document);
amended.invoiceLines().remove(0);
amended.buyerReference("KOST-4711");
```

**How do I derive the line amounts, the VAT breakdown and the totals?**
```java
DerivationReport report = invoice.derive(Totals.STANDARD);
```

**How do I check the business rules in Java?**
```java
RuleEngine engine = En16931Pack.engine(Registry.en16931());

List<RuleFinding> findings = engine.evaluate(document);
boolean rejected = findings.stream().anyMatch(RuleFinding::fatal);
```

**How do I run the official artefacts in Java?**
```java
SyntaxReport report = SyntaxValidator.validate(Files.readAllBytes(invoice));
```

**How do I write UBL or CII from Java?**
```java
WriteResult cii = CiiWriter.writeWithReport(document, WriterOptions.defaults());
WriteResult ubl = UblWriter.writeWithReport(document, WriterOptions.defaults());
```

**How do I produce the hybrid PDF from Java?**
```java
byte[] pages = new PdfRenderer().render(invoice,
        RenderOptions.defaults().withLanguage(RenderLanguage.ENGLISH));
EmbedResult hybrid = FacturX.embedWithReport(pages, invoice,
        EmbedOptions.defaults().withProfile(FacturXProfile.EN_16931));
```

**How do I store from Java: the canonical bytes and the digests?**
```java
byte[] canonical = Canonicalizer.canonicalBytes(document);
String semanticDigest = Canonicalizer.semanticDigest(document);
String documentDigest = Canonicalizer.documentDigest(document);
```

**How do I keep the gross figures a consumer was shown?**
```java
Gross gross = Gross.on(invoice);
gross.line(0).displayedGrossUnitPrice("99.99");
gross.displayedGrossTotal("99.99");
```
