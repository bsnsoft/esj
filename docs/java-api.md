# The Java API

*Part of [EN16931 Semantic JSON](../README.md).*

Read any e-invoice in Java by names, not by XPath: `invoice.seller().name()` is the seller,
whether the file was UBL, CII or a PDF. Build, check and write invoices the same way. Add `esj-bom`
and the modules you need ([below](#the-reference-implementation)), then follow the snippet for your
task.

| You want to | One line that works | Section |
|---|---|---|
| read an XML invoice | `new StreamingReader().read(Files.readAllBytes(xmlFile)).document()` | [Reading UBL and CII without a tree](#reading-ubl-and-cii-without-a-tree) |
| read a hybrid PDF | `PdfInvoiceImporter.importPdf(Files.readAllBytes(pdfFile)).document()` | [`pdf-input.md`](pdf-input.md) |
| ask it by name | `En16931.view(document).seller().name()` | [Layers](#layers) |
| write a new invoice | `Invoice.create(Profile.EN16931)` … `.build()` | [The domain API](#the-domain-api) |
| send it as XML | `CiiWriter.writeWithReport(document, WriterOptions.defaults())` | [Writing XML](#writing-xml) |
| check it as `esj validate` does | `InvoiceCheck.with(CheckOptions.defaults()).check(bytes)` | [Checking an invoice](#checking-an-invoice) |
| know the same invoice when it comes twice | `Canonicalizer.semanticDigest(document)` | [Canonical form and digests](#canonical-form-and-digests) |

Every snippet `README.md` and [`getting-started.md`](getting-started.md) show is here, and every
one they leave out. `SPEC.md` is the normative specification of the format.

## The reference implementation

The format needs no library. `SPEC.md` is normative and complete. `schema/esj.schema.json` covers
most of layer L1 for any JSON Schema 2020-12 validator. `model/en16931/2017.json` carries the
registry L2 and L3 check against, and every document in `examples/` has a canonical twin. Every
module is built for Java 17 and depends on `esj-core`. From 0.9.0 they are on Maven Central;
**Building from source** below builds the tree itself.

| Artefact | What it adds | What it pulls in |
|---|---|---|
| `esj-core` | paths, values, reader, writer, canonicalizer, structural validator | `jackson-core` |
| `esj-typed` | the generated typed view and the typed editor | — |
| `esj-bindings` | the table-driven streaming reader and the two writers | — |
| `esj-xr` | the XSLT path for UBL 2.1 and CII D16B, and the XR export | Saxon-HE 13.0 or newer |
| `esj-syntax` | the official XSD and Schematron of a profile, run over an XML input | `esj-xr` |
| `esj-rules` | the business rules of the standard over the semantic model | — |
| `esj-invoice` | the domain API: invoice objects, code list enums, one `build()` | `esj-typed`, `esj-rules` |
| `esj-b2c` | the B2C extension: the gross figures a consumer was shown, and the policies that derive the net invoice from them ([`b2c.md`](b2c.md)) | `esj-invoice` |
| `esj-sign` | the domain signature of an invoice file: keys, signing, the check against the DNS ([`signature.md`](signature.md)); a preview | — |
| `esj-pdf` | hybrid PDFs: the embedded invoice read, and an invoice written into a PDF/A-3 file | `esj-bindings`, `esj-sign`, PDFBox |
| `esj-render` | the XR export, the HTML page and the PDF/A-3b rendering, plain or on a template | `esj-xr`, PDFBox, ZXing |
| `esj-check` | the complete check of `esj validate` in one call: verdict, reasons, findings, document ([below](#checking-an-invoice)); a preview | `esj-bindings`, `esj-syntax`, `esj-rules`, `esj-pdf`, `esj-sign` |
| `esj-generator` | generates the sources of `esj-typed` and the per-term schema, under `-Pgenerate`; a build tool, not published | — |
| `esj-cli` | the `esj` command line tool | every module above but `esj-invoice`, picocli |
| `esj-bom` | the version of every module above but the two tools | — |

Saxon-HE 13.0 is the minimum. Under 12.x the XML Schema, Schematron and XSLT path still work, but
every HTML page of `esj-render`, the HTML report too, fails with `AbstractMethodError` (`UnparsedTextURIResolver`).

Import the bill of materials once, then name a module of the table as a dependency without a
version of its own. The two tools are on no repository ([`releasing.md`](releasing.md)).

```xml
<dependencyManagement>
  <dependencies>
    <dependency>
      <groupId>de.bsnsoft.esj</groupId>
      <artifactId>esj-bom</artifactId>
      <version>1.6.0</version>
      <type>pom</type>
      <scope>import</scope>
    </dependency>
  </dependencies>
</dependencyManagement>
```

### A repository of this project

Every version from 1.4.0 on is also in the Maven repository `https://apt.bsnsoft.de/maven`, as the
same signed files. Maven Central limits what a publisher uploads in a month, so a version can reach
it later ([`releasing.md`](releasing.md#the-libraries)). Name the repository and you have every
version on the day it is out:

```xml
<repositories>
  <repository>
    <id>bsnsoft</id>
    <url>https://apt.bsnsoft.de/maven</url>
    <snapshots><enabled>false</enabled></snapshots>
  </repository>
</repositories>
```

In Gradle, `maven("https://apt.bsnsoft.de/maven") { content { includeGroup("de.bsnsoft.esj") } }`
beside `mavenCentral()` asks it for these modules only. It holds no library of anyone else, so
Maven Central stays in the build for those.

## Packages

**API** keeps its signatures within a major version. **Preview** (`@Preview`) may change in any
minor release. **Internal** is public only because another module needs it ([`compatibility.md`](compatibility.md)).

| Package `de.bsnsoft.esj…` | Module | Status | Holds |
|---|---|---|---|
| (root) | `esj-core` | API | paths, values, documents, exceptions, `Esj` |
| `.json`, `.model`, `.validate` | `esj-core` | API | reader, writer, canonicalizer, limits; registry (`MinorUnits` preview); structural validator, `Severity`, `ValidationStatus` |
| `.imports`, `.handler`, `.xml` | `esj-core` | API | what a reader says about what it read, `InvoiceReader`; event view; syntax and encoding of an XML invoice |
| `.upgrade` | `esj-core` | preview | moving a document between editions ([`editions.md`](editions.md)) |
| `.typed`, `.typed.build` | `esj-typed` | API | view, editor and step builder of the 2017 edition, generated |
| `.typed.v2026` | `esj-typed` | preview | view and editor of the 2026 edition, generated |
| `.xr` | `esj-xr` | API | the XSLT path and the XR export |
| `.syntax` | `esj-syntax` | API | XSD and Schematron of a profile (`PackFetcher`, `PackRecipe`, `PackRecipes` preview) |
| `.rules`, `.rules.en16931` | `esj-rules` | API | rule engine, packs, `En16931Pack` |
| `.rules.en16931.v2026` | `esj-rules` | preview | `En16931V2026Pack` |
| `.invoice`, `.invoice.code` | `esj-invoice` | API | the domain API and the code list enums |
| `.b2c` | `esj-b2c` | preview | the B2C extension |
| `.bindings` | `esj-bindings` | API | streaming reader, CII and UBL writers |
| `.sign` | `esj-sign` | preview | the domain signature: `InvoiceSigner`, `SignatureCheck`, `SignatureKeys`, `DomainRecords` |
| `.pdf` | `esj-pdf` | API | hybrid PDFs (`ContainerChecks`, `InvoiceAttachments`, `PageChecks`, `MarkedCopy`, `EmbedOptions.withSigner` preview) |
| `.render` | `esj-render` | API | HTML and PDF rendering |
| `.check` | `esj-check` | preview | the complete check: `InvoiceCheck`, `CheckOptions`, `CheckResult`, `Answer`, `Badge` |
| `.internal`, `.internal.report`, `.typed.internal`, `.xr.internal`, `.rules.internal…`, `.render.internal`, `.check.internal` | | internal | |

Every snippet below is a test, in the `ReadmeExamplesTest.java` of the module it shows.

## Reading a document

A reader is strict: what fails layer L1 is not a document. `read` throws `EsjFormatException`, or
`EsjLimitException` for a limit of section 12.2. Either carries the `code()`, `path()` and
`subject()` the finding of `SPEC.md` section 9.5 would carry.

```java
SemanticDocument document = EsjReader.strict().read(Files.readAllBytes(file));
```

To see every defect at once, call `readWithFindings`. You get the document it could build with the
findings beside it.

```java
ReadResult result = EsjReader.strict().readWithFindings(bytes);
List<String> problems = result.findings().stream().map(Finding::toString).toList();
```

The limits of `SPEC.md` section 12.2 are the defaults, and you can set every one.

```java
EsjReader reader = EsjReader.withLimits(
        Limits.defaults().withMaxValues(5_000));
```

## Layers

Four layers sit over one registry. You can use each on its own, and each is expressible through
the one below it. Only the top one is written by hand ([`design-decisions.md`](design-decisions.md)).

| Layer | Type | Module | For |
|---|---|---|---|
| document | `SemanticDocument` | `esj-core` | paths and values: storage, mapping, tooling |
| typed view and editor | `En16931.view`, `InvoiceEditor` | `esj-typed` | one accessor and one setter per business term, generated |
| constrained builder | `InvoiceBuilder` | `esj-typed` | the same, with the structure of the model checked by the compiler |
| domain API | `Invoice`, `Party`, `Line`, `Vat` | `esj-invoice` | enums, profile defaults, one `build()` |

**The document.** You address a value by the identifier the standard gives it. `canonicalContent`
returns the string it carries. The typed accessors (`asDecimal`, `asDate`, `asBytes`, `asString`)
read it on demand and refuse what the grammar does not allow. The registry, not the document, says
which of them belongs to a term.

```java
String invoiceNumber = document.value(SemanticPath.of("/BT-1"))
        .map(SemanticValue::asString)
        .orElseThrow();
BigDecimal firstLineNet = document.value(SemanticPath.of("/BG-25/0/BT-131"))
        .map(SemanticValue::asDecimal)
        .orElseThrow();
```

`values()` is the whole document as a sorted map, in the canonical path order of `SPEC.md`
section 7.4.

```java
List<String> lines = new ArrayList<>();
for (Map.Entry<SemanticPath, SemanticValue> entry : document.values().entrySet()) {
    SemanticPath path = entry.getKey();
    SemanticValue value = entry.getValue();
    lines.add(path + " " + value.canonicalContent());
}
```

**The typed view and editor.** You read names where the identifiers stood. Each edition has one
view with its own `En16931`, generated from that edition's registry; `edit` refuses a document of
another edition. A mandatory term comes back directly, an optional one as an `Optional`, a
repeatable term or group as a `List`. The business term stands in the Javadoc, and nothing is
copied. The view neither validates nor hides a defect. An absent mandatory term throws
`MissingValueException`, content outside the grammar of its semantic data type
`ValueTypeException`. The `Invoice` below is `…esj.typed.Invoice`. Six simple names exist in that
package and in `…esj.invoice` (`Invoice`, `Address`, `Allowance`, `Charge`, `Delivery`, `Vat`), so
a class using both qualifies one of them.

```java
Invoice invoice = En16931.view(document);
LocalDate issueDate = invoice.issueDate();
String sellerName = invoice.seller().name();
BigDecimal amountDue = invoice.documentTotals().amountDueForPayment();
List<String> items = new ArrayList<>();
for (InvoiceLine line : invoice.invoiceLines()) {
    items.add(line.item().name() + " " + line.netAmount());
}
```

**The constrained builder.** The same editor stands behind step interfaces generated from the
registry: one step per mandatory member, in the order of the model. Only the terminal step carries
`build()`, and you reach it once all of them are written, not before.

```java
SemanticDocument built = InvoiceBuilder.create(Profile.EN16931)
        .invoiceNumber("RE-2026-0211")
        .issueDate(LocalDate.of(2026, 5, 12))
        .typeCode("380")
        .currencyCode("EUR")
        .seller(seller -> seller
                .name("Example GmbH")
                .postalAddress(address -> address.countryCode("DE"))
                .vatIdentifier("DE123456789"))
        .buyer(buyer -> buyer
                .name("Muster AG")
                .postalAddress(address -> address.countryCode("DE")))
        .invoiceLine(line -> line
                .identifier("1")
                .quantity(new BigDecimal("2"), "H87")
                .price(price -> price.netPrice(new BigDecimal("12.50")))
                .vat(vat -> vat.vatCategoryCode("S").vatRate(new BigDecimal("19")))
                .item(item -> item.name("Sensor module SM-100")))
        .paymentDueDate(LocalDate.of(2026, 6, 11))
        .paymentTerms("Payable within 30 days.")
        .build();
```

`build()` names what is missing, derives with `Totals.STANDARD`, checks layers L2 and L3 and hands
over the document. `derive`, `validate`, `validateOrThrow` and `document` are that chain step by
step. `build(InvoiceRules)` adds the business rules you supply. `InvoiceBuilder.draft(profile)`
takes the same members in any order through `InvoiceDraft.edit(...)`, checks the same completeness
and writes the same document.

A `Profile` is an overlay of facts under `model/profiles/`. It holds the values it fixes, written
when the builder opens, and the cardinalities it narrows, which become steps of its own chain.
`Profile.EN16931` fixes BT-24. `Profile.XRECHNUNG_3_0` fixes BT-23 and BT-24 and narrows 19 members
to mandatory; 17 of them become steps, among them BT-10, BT-34, BT-49 and BG-16. A term a
derivation policy writes is no step of either chain (`model/derivable-terms.json`);
`model/README.md` reads both files.

**The domain API.** The same invoice in the words of the domain, byte for byte the document above.
The section of that name below has the rest.

```java
SemanticDocument written = Invoice.create(Profile.EN16931)
        .number("RE-2026-0211")
        .issued(LocalDate.of(2026, 5, 12))
        .currency(CurrencyCode.EUR)
        .seller(Party.named("Example GmbH").vatId("DE123456789")
                .address(Address.in(Country.DE)))
        .buyer(Party.named("Muster AG").address(Address.in(Country.DE)))
        .line(Line.of("Sensor module SM-100").quantity(2, Unit.PIECE)
                .unitPrice("12.50").vat(Vat.standard(19)))
        .paymentTerms(PaymentTerms.days(30, "Payable within 30 days."))
        .build();
```

## Validating

The validator checks layers L2 and L3 against the registry, and you can select each. A finding is a
value, not an exception: 50 problems produce 50 findings in one pass.

```java
Registry registry = Registry.en16931();
ValidationResult result = StructuralValidator.validate(document, registry);
ValidationStatus status = result.status();

ValidationResult cardinality = StructuralValidator.validate(
        document, registry, EnumSet.of(ValidationLayer.L3));
```

### The three states

`ValidationResult` carries the verdict, the findings and the coverage, and derives the verdict from
the other two. An empty finding list is not conformance: a validator that evaluated nothing also
reports nothing.

| `status()` | when |
|---|---|
| `VALID` | all three layers were evaluated, no finding is an error, and no finding records something not evaluated |
| `INVALID` | some finding is an error that judges the document |
| `INDETERMINATE` | nothing was found to be wrong and something was not evaluated |

Three finding codes record something that was **not** evaluated, not something that is wrong:
`ESJ-L1-LIMIT`, `ESJ-L2-NOT-CHECKED` and `ESJ-L2-EDITION-UNKNOWN`, together
`FindingCode.recordsSomethingNotEvaluated()`. Severity alone does not decide the state.
`ESJ-L1-LIMIT` is an error and yields `INDETERMINATE`, because a limit is this reader's
configuration and no defect of the document.

`evaluated()` and `notEvaluated()` partition the three layers, so every result states what it did
not do. The reason comes from the closed vocabulary `NotEvaluatedReason`: `LIMIT`,
`PRECEDING-LAYER-FAILED` and `EDITION-UNKNOWN` in the order of precedence `SPEC.md` 9.5 fixes, and
`NOT-REQUESTED`. A layer you did not ask for keeps `NOT-REQUESTED` whatever else happened. A
`merge` follows the same rule. A `LIMIT` or `PRECEDING-LAYER-FAILED` a reader names for the model
layers does not displace the `NOT-REQUESTED` of a validator not asked for one. The
`EDITION-UNKNOWN` of a validator that was asked is kept over the `NOT-REQUESTED` of a clean read.
`registries()` names what the run measured against. A structural validator never evaluates L1, and
a reader evaluates nothing else, so neither alone may say `VALID`; `merge` composes them (`SPEC.md`
3.5).

```java
ReadResult read = EsjReader.strict().readWithFindings(bytes);
ValidationResult verdict = read.isWellFormed()
        ? read.validation().merge(
                StructuralValidator.validate(read.orElseThrow(), registry))
        : read.validation();
```

Layer L1 is the reader's: the bytes decide it, so the validator refuses to be asked for it. Load an
extension registry beside the core one, and the paths it describes are checked instead of reported
as unchecked. `withExtension` refuses an extension that defines an identifier outside its own
namespace (`BT-999` as well as `BT-1`). It refuses one whose `imports` disagree with what it does,
such as one that places terms under core terms without naming that model and edition.
`Registry.admits(extension)` asks the edition question before combining.

```java
Registry registry = Registry.en16931().withExtension(Registry.xrechnungExtension());
ValidationResult result = StructuralValidator.validate(
        document, registry, EnumSet.of(ValidationLayer.L2));
```

Give a validator a set of registries, and it picks the one that describes the edition the document
names. Where none does, it evaluates nothing instead of guessing. The result carries
`ESJ-L2-EDITION-UNKNOWN` once at document level, names both model layers as not evaluated for the
reason `EDITION-UNKNOWN`, and is `INDETERMINATE`.

## Canonical form and digests

The canonical form is one byte sequence per document content. The two digests of `SPEC.md`
section 8 are taken over it: the semantic digest over the semantic model and the `values`
object, the document digest over the whole document.

Digest only a document read whole. After layer L1 found an error, a document from
`readWithFindings` misses members, and its digest identifies content the sender never sent.
`EsjReader.strict().read(bytes)` throws instead; after `readWithFindings`, ask `isWellFormed()`.

```java
byte[] canonical = Canonicalizer.canonicalBytes(document);
String semanticDigest = Canonicalizer.semanticDigest(document);
String documentDigest = Canonicalizer.documentDigest(document);
```

A canonicalizer needs no registry and works from bytes. `EsjWriter` writes the same document
pretty, in the same order with another layout.

```java
byte[] fromBytes = Canonicalizer.canonicalize(bytes);

Files.write(file, EsjWriter.pretty().toBytes(document));
byte[] canonical = EsjWriter.canonical().toBytes(document);
```

## Building a document

The builder checks the path grammar and nothing else. The validator decides whether what it
produces is conformant.

```java
SemanticDocument document = SemanticDocument.builder()
        .put("/BT-1", "RE-2026-0001")
        .put("/BT-2", SemanticValue.ofDate(LocalDate.of(2026, 1, 15)))
        .put("/BT-3", "380")
        .put("/BT-5", "EUR")
        .put("/BG-4/BT-27", "Example GmbH")
        .put("/BG-4/BT-29/0", SemanticValue.identifier("0088123456785", "0088"))
        .put("/BG-25/0/BT-129", SemanticValue.ofDecimal(new BigDecimal("1")))
        .put("/BG-25/0/BT-131", SemanticValue.ofDecimal(new BigDecimal("100")))
        .source(SemanticDocument.Source.ofSyntax("UBL"))
        .build();
```

`toBuilder` amends a document without changing it. Documents are immutable, and `put` refuses an
address that is already taken, so you replace a value by a removal and an insertion:

```java
SemanticDocument amended = document.toBuilder()
        .put("/BT-11", "PRJ-2026-7")
        .remove("/BT-19")
        .remove("/BT-10")
        .put("/BT-10", "04011000-12345-34")
        .build();
```

## Building an invoice

`En16931.newInvoice()` opens an editor whose accessors carry the same generated names as the view.
You reach a group through a handle typed by its cardinality: a `1..1` or `0..1` group has one, a
repeatable group has a list handle. You write nested content in a block.

```java
InvoiceEditor invoice = En16931.newInvoice();
invoice.invoiceNumber("RE-2026-0211")
        .issueDate(LocalDate.of(2026, 5, 12))
        .typeCode("380")
        .currencyCode("EUR")
        .paymentDueDate(LocalDate.of(2026, 6, 11))
        .paymentTerms("Payable within 30 days without deduction.")
        .processControl(c -> c.specificationIdentifier("urn:cen.eu:en16931:2017"));

invoice.seller()
        .name("Example GmbH")
        .vatIdentifier("DE123456789")
        .postalAddress(a -> a.addressLine1("Musterweg 12").city("Beispielstadt")
                .postCode("10117").countryCode("DE"));

invoice.buyer()
        .name("Muster AG")
        .vatIdentifier("DE987654321")
        .postalAddress(a -> a.addressLine1("Beispielallee 3").city("Musterstadt")
                .postCode("20095").countryCode("DE"));

invoice.paymentInstructions(p -> p
        .paymentMeansTypeCode("58")
        .creditTransfer(t -> t.accountIdentifier("DE89370400440532013000")));

invoice.documentLevelAllowance(a -> a
                .amount(new BigDecimal("100"))
                .vatCategoryCode("S")
                .vatRate(new BigDecimal("19"))
                .reason("Annual volume rebate")
                .reasonCode("100"))
        .documentLevelAllowance(a -> a
                .amount(new BigDecimal("50"))
                .vatCategoryCode("S")
                .vatRate(new BigDecimal("7"))
                .reason("Annual volume rebate")
                .reasonCode("100"));

invoice.invoiceLine(line -> line
                .identifier("1")
                .quantity(new BigDecimal("100"), "H87")
                .allowance(a -> a
                        .amount(new BigDecimal("120"))
                        .baseAmount(new BigDecimal("1200"))
                        .percentage(new BigDecimal("10"))
                        .reason("Quantity discount")
                        .reasonCode("95"))
                .price(p -> p.netPrice(new BigDecimal("12")))
                .vat(v -> v.vatCategoryCode("S").vatRate(new BigDecimal("19")))
                .item(i -> i.name("Sensor module SM-100")))
        .invoiceLine(line -> line
                .identifier("2")
                .quantity(new BigDecimal("5"), "H87")
                .allowance(a -> a
                        .amount(new BigDecimal("25"))
                        .reason("Damaged packaging")
                        .reasonCode("64"))
                .price(p -> p.netPrice(new BigDecimal("200")))
                .vat(v -> v.vatCategoryCode("S").vatRate(new BigDecimal("7")))
                .item(i -> i.name("Printed documentation set")));

invoice.derive(Totals.STANDARD);

SemanticDocument document = invoice.document();
```

That is `examples/allowances.esj.json`, term for term. The same snippet in `ReadmeExamplesTest`
canonicalizes the document it builds and compares the bytes against
`examples/allowances.canonical.esj.json`. You type no amount the invoice itself implies; the last
line before `document()` derives them. Write a repeatable group through its list handle
(`invoiceLines()`, which also reads, counts and removes) or through the singular block that appends
one instance and hands the parent editor back.

A group comes into being when a value is written into it (`SPEC.md` 4.5); there is no `create`
step. Setting `null` or an empty string removes a value. One wrinkle: a term of the semantic data
type Identifier has both a `String` and an `Identifier` setter of one argument, so the literal
`null` needs the cast `(String) null` or `(Identifier) null`. Nothing is validated on the way in
beyond the grammar of the semantic data type.

`En16931.edit(document)` opens an existing document for changes. A list handle appends with
`add`, reads with `get`, counts with `size`, empties with `clear` and removes with `remove`,
which moves the occurrences that follow one index down.

```java
InvoiceEditor amended = En16931.edit(document);
amended.invoiceLines().remove(0);
amended.buyerReference("KOST-4711");
// an extension term has no generated setter; the builder is the way to it
amended.builder().put("/BG-DEX-09/0/BT-DEX-001", "retention");
SemanticDocument changed = amended.document();
```

## Deriving the totals

`Totals` is the policy that computes the amounts the invoice implies:

```java
DerivationReport report = invoice.derive(Totals.STANDARD);

List<Derived> written = report.values();
List<Derived> rounded = report.roundings();
List<Removed> removed = report.removals();
Optional<Derived> lineNet = report.at("/BG-25/0/BT-131");
```

`removals()` is what the run took out: BT-107 or BT-108 with no allowance or charge behind it, and
a breakdown no category and rate of the invoice uses. `replacements()` are stated values written
over, matched by category and rate, not by index.

The policy writes the line net amount (BT-131) of every line, one VAT breakdown (BG-23) per pair of
VAT category code and VAT rate, and the document totals (BG-22), in that order:

| Written | From |
|---|---|
| BT-131 | BT-129 × BT-146 ÷ BT-149 + Σ BT-141 − Σ BT-136, rounded half up to two decimals |
| BT-116 | the line net amounts of the pair, − Σ BT-92 + Σ BT-99 of the same pair |
| BT-117 | BT-116 × BT-119 ÷ 100, rounded half up to two decimals |
| BT-106, BT-107, BT-108 | Σ BT-131, Σ BT-92, Σ BT-99 |
| BT-109, BT-110, BT-112 | BT-106 − BT-107 + BT-108, Σ BT-117, BT-109 + BT-110 |
| BT-115 | BT-112 − BT-113 + BT-114, taking BT-113 and BT-114 from the invoice |

Base quantity is 1 where not stated. A category keeps the exemption reason (BT-120, BT-121) its
breakdown carried. BT-111 needs the exchange rate in `TotalsOptions`. Prices, quantities and rates
keep your scale. Arithmetic is exact, each amount is rounded half up once, and totals are sums of
rounded amounts (6.5.13).

The derivation runs where you ask for it, never inside `document()`. Where the invoice does not say
enough, it throws `DerivationException` naming the term and the group instance: a line with no VAT
category, a category levied at a rate with no rate, a base quantity with no price, an allowance
with no category, no line at all. A stated line net amount that the formula contradicts is refused
unless you pass `TotalsOptions.defaults().withOverwriteLines(true)`.

The 2026 view (a preview) has its own policy,
`…typed.v2026.Totals.of(En16931V2026Pack.minorUnits())`, with the same report. It rounds each
amount to the minor unit of its currency, adds BT-179 into BT-115, and writes one breakdown per
exemption reason and goods/services code ([`editions.md`](editions.md)).

## The domain API

`Invoice.create(profile)` opens one step chain per profile. `Invoice.draft(profile)` takes the
same members in any order. `Invoice.creditNote(profile)` is the chain with BT-3 381, where
`precedingInvoice(number, issued)` names the invoice credited (BG-3). `build()` runs
`derive(Totals.STANDARD)`, L2 and L3, the members the profile adds, and the fatal findings of
`Rules.en16931()`; a warning or an information goes into the report and refuses nothing.
`buildReport()` returns the document and the findings instead of throwing. `validate()` reports
without deriving, and `document()` hands over what was written. `Draft.edit(e -> ...)` is the
typed editor for a term this layer has no word for. A part a group has no term for is refused by
name. A group the model allows at most once (BG-4, BG-7, BG-10, BG-13, BG-14, BG-16) is refused
the second time instead of merged into the first.

A line states attributes of its item (BG-32) as names and values, any number of them. A note may
name its subject with a code of UNTDID 4451 (BT-21):

```java
Line line = Line.of("Hedge trimming").quantity(5, Unit.HOUR).unitPrice("82.50")
        .vat(Vat.standard(19))
        .attribute("Labour cost, net", "412.50");
draft.line(line)
        .note(NoteSubject.GENERAL_INFORMATION, "Contains labour cost of 412.50 EUR.");
List<ItemAttribute> attributes = line.attributes();
```

The cross industry invoice writes them as `ram:ApplicableProductCharacteristic` and
`ram:IncludedNote/ram:SubjectCode`. UBL writes `cac:AdditionalItemProperty` and the `#AAI#` prefix
of `cbc:Note` that the CEN syntax binding defines. `note(text)` writes a note without a code.

The read side gives the same view of a document that arrived from anywhere:

```java
Invoice invoice = Invoice.read(document);
BigDecimal due = invoice.totals().orElseThrow().amountDue();
Coded unit = invoice.lines().get(0).unit().orElseThrow();
```

11 enums are generated from the code list snapshots the rule pack `en16931/1.3.17` carries
([`../rules/en16931/1.3.17/codelists/SOURCES.md`](../rules/en16931/1.3.17/codelists/SOURCES.md)):
`Unit`, `InvoiceType`, `NoteSubject`, `PaymentMeansCode`, `VatCategory`, `AllowanceReason`,
`ChargeReason`, `CurrencyCode`, `Country`, `ElectronicAddressScheme`, `VatExemptionReason`. Each
constant carries its code and its publisher's name. A slot that takes a code takes the enum of its
list or the interface `Coded`. `Unit.custom("QQQ")` therefore stays reachable, and
`Unit.resolve(code)` reads an unknown code back as a `CustomCode`. The rule pack decides whether a
code is admissible. Unit prices, quantities and percentages keep the scale you gave. The one amount
this layer computes, a percentage of a base amount, is rounded half up to 2 decimals at the result.
`Contact.named(n).telephone(t).email(e)` names the 3 parts that `Contact.of(n, t, e)` tells apart
only by position.

## Errors

An exception that is about a value carries its problem as data, beside its English message:
`problem()` of the interface `HasProblem`. Every `EsjException` has it, and so has
`InvoiceArgumentException` of the domain API, which is an `IllegalArgumentException`. Read the
members, never the message; the message may change in any release.

| member | what it holds |
|---|---|
| `kind()` | `DATA`, `LIMIT`, `SETUP` or `INTERNAL`: who can act on it |
| `code()` | a finding code of the specification (section 9.6), a rule identifier such as `BR-CO-10`, or an `ESJ-ARG-` code of the domain API; empty where the exception has none |
| `path()` | the semantic path the problem is about, empty where there is none or it is not known; the root path only for the document as a whole |
| `term()` | the term or group the problem is about; for a term missing from or not allowed in a group, `path()` is that group instance and `term()` the term |
| `related()` | the other places a problem between several values names |
| `arguments()` | the values a sentence needs, by name and in order, escaped and held to 128 characters |
| `severity()` | `ERROR` for every exception; in a report the severity of the finding or rule |
| `message()` | the English message |

```java
Problem problem = null;
try {
    draft.period(BillingPeriod.of(start, end));
} catch (RuntimeException e) {
    if (!(e instanceof HasProblem refused)
            || refused.problem().kind() != Problem.Kind.DATA) {
        throw e;
    }
    problem = refused.problem();
}
```

A start date in the year 226 gives `ESJ-L2-DATE` at `/BG-13/BG-14/BT-73`, term `BT-73`,
arguments `value` 226, `min` 1000, `max` 9999. A value built on its own (`SemanticValue.ofDate`)
carries the code and no path. The editor, the derivation and the B2C policies write through one
helper that adds the path: `EsjFormatException.at(path)`, with the refusal of the factory as
cause and the message ending in `(at <path>)`. A value of the domain API is built before it has
a place, so it names its term and a path only where the term has one place in every invoice; a
value that can stand in more than one place, such as a `BillingPeriod`, names neither. A draft
that threw a refusal is not used again: a group may already be recorded or half written, so the
caller starts a new draft.
`BuildReport.problems()` lists findings, missing members and rule violations as one list in
canonical path order. `BuildException.problem()` is the first of them that stops the build.
A mistake of the calling code (`null`, an index out of range, a group written twice, a step out
of order) stays a plain exception of the JDK.

| code | raised by | place | arguments |
|---|---|---|---|
| `ESJ-L2-DATE` | `SemanticValue.ofDate`, `asDate`; a strict reader | the path written or read | `value`, `min`, `max` (writing); `value` (reading) |
| `ESJ-L2-TIME` | `SemanticValue.ofTime`, `asTime` | the path written or read | `value` with `nanoseconds` or `offset`, and `min`, `max` for an offset out of range (writing); `value` (reading) |
| `ESJ-L2-DECIMAL` | `SemanticValue.ofDecimal`, `asDecimal`; a strict reader; a decimal text of the domain API | the path; none in the domain API | `length`, `max` (writing); `value` (reading); `value`, `member` (domain API) |
| `ESJ-L2-BASE64` | `asBytes`; a strict reader | the path | none |
| `ESJ-L1-EMPTY-STRING` | an empty member of a `SemanticValue` | the path | `member`, and `subject` once placed (`values["/BG-4/BT-29/1"].scheme`) |
| `ESJ-L1-VALUE-MEMBER` | a scheme version without a scheme | the path | `member`, `subject` |
| `ESJ-L1-LIMIT` | `EsjLimitException` | the path where known | `bound`, `limit`, `unit`, `subject` |
| `ESJ-L3-MISSING-TERM` | `MissingValueException` of a view | the group instance | none |
| `ESJ-L3-MAX-CARDINALITY` | a buyer or payee with two identifiers | `/BG-7`, `/BG-10`; term BT-46, BT-60 | `max`, `count` |
| any finding code | `BuildReport.problems()` | as the finding (section 9.5) | `subject` where the subject is no term |
| rule identifier | `BuildReport.problems()` | the first path the rule names; the others in `related()` | none |
| `ESJ-ARG-ORDER` | `BillingPeriod` that ends before it starts | none | `start`, `end` |
| `ESJ-ARG-RANGE` | `Line.baseQuantity` of zero or less; `PaymentTerms.days` below zero | term BT-149; path `/BT-9` | `value`, and `min` (inclusive) or `above` (exclusive) |
| `ESJ-ARG-MISSING` | a blank text; a period with neither end; a contact with no part; an empty embedded document (BT-125); an allowance or charge without VAT (BT-95, BT-102) or with a percentage and no base (BT-93, BT-100, BT-137, BT-142); a member `BuildReport` misses | the group instance where the draft knows it | `member`; `percentage` with a missing base; `name` in a report |
| `ESJ-ARG-NOT-ALLOWED` | a party member the buyer or payee has no term for; a VAT on a line allowance or charge | `/BG-7`, `/BG-10` with the seller's term for that member (BT-31, BT-32, …); term BT-95, BT-102 | `member` |

`ValueTypeException` of a view carries the code and arguments of the value it could not read,
and `datatype`. Exceptions without a code carry what they have: `DerivationException` and
`PolicyPreconditionException` a path and a term, the second also `policy` and `precondition`;
`XmlEncodingException` `declared`, `assumed`, `repairable`; the two syntax exceptions
`namespace`, `localName`; the PDF exceptions `candidates`, `attachments` and `unestablished`, or
`attachment`; `EmbedRefusedException` the path `/BT-24` where it is about the specification
identifier.

| kind | exceptions |
|---|---|
| `DATA` | `EsjFormatException`, `XmlEncodingException`, `ValueTypeException`, `MissingValueException`, `DerivationException`, `BuildException`, `PolicyPreconditionException`, `BindingFormatException` about a document, `BindingSyntaxException`, `XrFormatException` about a document, `XrSyntaxException`, every `PdfException`, `RenderContentException`, `SigningRefusedException`, `InvoiceArgumentException` |
| `LIMIT` | `EsjLimitException` |
| `SETUP` | `PackException`, `SyntaxNotSupportedException`, `RulePackException`, `TemplateException`, `SignatureKeyException`, `BindingEditionException`, `BindingFormatException` about a binding table, `XrFormatException` about a stylesheet or the XML parser of the module |
| `INTERNAL` | `RenderEngineException` |

## Replaying a document

Consume a document as a stream of events instead of a map. `Replay` produces them in canonical path
order with the group instances nested.

```java
List<String> events = new ArrayList<>();
Replay.replay(document, new SemanticHandler() {

    @Override
    public void beginGroup(SemanticPath groupPath) {
        events.add("begin " + groupPath);
    }

    @Override
    public void value(SemanticPath path, SemanticValue value) {
        events.add("value " + path);
    }

    @Override
    public void endGroup(SemanticPath groupPath) {
        events.add("end " + groupPath);
    }
});

// DocumentCollector builds a document back from those events
DocumentCollector collector = new DocumentCollector();
Replay.replay(document, collector);
SemanticDocument copy = collector.document();
```

## Reading UBL and CII

`esj-xr` reads an invoice written in UBL 2.1 (invoice or credit note) or in UN/CEFACT CII D16B. It
holds no syntax knowledge of its own. The stylesheets of the KoSIT XRechnung visualization
transform the document into the semantic XR representation, and the importer asks the registry what
each identifier is. This is the second of the two readers, the one the command line runs under
`--importer xslt`. Where you name no syntax, it is read off the root element.

```java
XrImporter importer = new XrImporter();
SemanticDocument fromUbl = importer.readUbl(Files.readAllBytes(ublFile)).document();
SemanticDocument fromCii = importer.readCii(Files.readAllBytes(ciiFile)).document();
SemanticDocument either = importer.read(Files.readAllBytes(someFile)).document();
```

Both readers are an `InvoiceReader` and return an `ImportResult`. You get the document, whose
`source` records the syntax and the SHA-256 of the bytes read, and the report of what did not reach
it.

```java
ImportResult result = importer.read(Files.readAllBytes(invoice));

SemanticDocument document = result.document();
String syntax = document.source().orElseThrow().syntax().orElseThrow();
List<ImportNote> notes = result.report().notes();
```

The importer leaves out three things and describes them in the report: an element the registry
cannot place, content that spells no value of its semantic data type, and a supplementary component
the standard does not give that term. The report does not cover content the stylesheets never
emitted; a CII date with a format qualifier other than `102` is the known case.

**What the importer refuses.** It refuses a document type declaration outright, with an
`XrFormatException`, and with it external entities, parameter entities and entity expansion. It
fetches nothing external: no entity, no DTD, no schema, no XInclude. It bounds the input in bytes
before it is parsed, 4 MiB by default, and the XR element nesting as the mapper walks it; both
raise `EsjLimitException`. The byte bound is low because the cost of the transformation grows
faster than the input ([`deployment-measurements.md`](deployment-measurements.md)).
`XrImporter.maxInputBytes()` raises it.

**What the importer writes within.** The `Limits` of the reader its documents are written for,
measured as it writes: path length, number of values, string and binary length, binary content,
canonical size. What does not fit is left out and named in the report: a path too deep as
`PATH_TOO_LONG`, everything else as `LIMIT_REACHED`. Sub invoice lines are the readable case; each
level spends 2 of the 16 segments a path may carry. `XrImporter.readerLimits()` takes a wider
profile.

**What the importer corrects.** The named normalizations of `XrNormalization` it was given: all of
them by default, each switchable. The one of this release splits the note subject code BT-21 out of
the `#AAC#` prefix the UBL binding writes into the note BT-22. It does so at document level and for
UBL only, the scope of the CEN rule `BR-CL-08`; `conformance/ledger/pairs.md` carries the rule and
its source.

`XrImporter.registry()` is the core model combined with the XRechnung extension, so the extension
terms of an XRechnung invoice are checked, not reported as unchecked. Layer L2 accepts every
instance of the corpus. Layer L3 does not; `conformance/ledger/l3-findings.md` names the 2
instances and the reason.

```java
ValidationResult model = StructuralValidator.validate(
        document, importer.registry(), EnumSet.of(ValidationLayer.L2));
ValidationStatus modelStatus = model.status();
List<Finding> modelFindings = model.findings();
```

One layer checked is not three, so `modelStatus` is `INDETERMINATE` here whatever the findings say.
The verdict over the imported document is the merge of all three layers.

Canonicalizing makes two syntaxes comparable. The semantic digest covers `values` and nothing else.
Two documents built from the same invoice in different syntaxes meet on it, while their `source`
members, and therefore their document digests, differ.

```java
byte[] canonical = Canonicalizer.canonicalBytes(document);
boolean sameInvoice = Canonicalizer.semanticDigest(fromUbl)
        .equals(Canonicalizer.semanticDigest(fromCii));
```

The litmus test of [`conformance.md`](conformance.md) is what that comparison says over the
whole corpus.

## Reading UBL and CII without a tree

`esj-bindings` reads the same three document types a second way, at a lower cost and with the same
result. It pulls the document one element at a time and matches it against the binding tables of
`model/bindings/`. It holds one element and the values it has produced, so 80 MB take seconds
([`deployment-measurements.md`](deployment-measurements.md)).

```java
StreamingReader reader = new StreamingReader();
ImportResult result;
try (InputStream in = Files.newInputStream(invoice)) {
    result = reader.read(in);
}

SemanticDocument document = result.document();
List<ImportNote> notes = result.report().notes();
```

You get the same `ImportResult` the importer returns, `source` member included. A root element of
no syntax it reads ends in a `BindingSyntaxException`. `ReaderOptions` says what it may do: the
registry, the `Limits` the documents are written for, and 3 bounds. They are the input in bytes (64
MiB by default), the element nesting, and the largest element it holds whole.

```java
StreamingReader large = new StreamingReader(ReaderOptions.defaults()
        .withLimits(Limits.defaults().withMaxValues(5_000_000))
        .withMaxInputBytes(256L * 1024 * 1024));
```

`ReaderMode` says what happens where the document and the model disagree. `REPAIR`, the default,
applies the named corrections the tables declare and turns a value it cannot build into a note.
`STRICT` ends the read with a `BindingFormatException` naming the path. Both readers answer
`encodingMode` alike. This reader needs no XSLT processor.

Every build reads every instance of the conformance corpus both ways.
[`conformance/readers.md`](../conformance/readers.md) records the result, 74 of 86 identical to the
byte, and every differing path with its cause. This reader writes `conformance/esj/`.

## Writing XML

The tables that say where a business term is read also say how to write it, so `esj-bindings` turns
a semantic document back into XML. The element of every term and its conditions come from
`model/bindings/`, the order of two siblings from the schema modules of the pack.

```java
WriteResult cii = CiiWriter.writeWithReport(document, WriterOptions.defaults());
WriteResult ubl = UblWriter.writeWithReport(document, WriterOptions.defaults());

byte[] xml = ubl.xml();
WriteReport report = ubl.report();
```

`write(document)` returns the bytes alone and discards the report. If you have to know whether a
value was left behind, use `writeWithReport`. `WriterOptions` decides whether the output is
indented, whether it starts with the comment that names ESJ (`withOriginComment(false)` leaves it
out), and `maxOutputBytes`, which the command line sets with `--max-output-bytes`. The output is
UTF-8 and deterministic.

UBL has two document types where the semantic model has one, and `WriterOptions.document()`
chooses. `AUTO`, the default, writes a credit note where BT-3 is a code the artefacts admit on a
credit note and not on an invoice. `INVOICE` and `CREDIT_NOTE` name it; `report.syntax()` says
which was written.

`WriteReport.isComplete()` says whether this document lost anything. Every note names the semantic
path or the element and the reason: a term of an extension the syntax binding does not cover, a
group the schema admits fewer of than the document carries, the `extensions` member, an element the
syntax requires that the document does not state, and a character XML 1.0 has no place for. A text
value may hold any Unicode scalar value (`SPEC.md` 12.6), so the writer leaves such a character
out, writes the rest and reports `CHARACTER_NOT_REPRESENTABLE`.

Some registries declare that their terms belong to no syntax, as the B2C extension does. Hand such
a registry to the writer with `WriterOptions.withExtensions(...)`, and its terms are no loss. Their
note is `TERM_BY_DESIGN` with the registry, they count neither as written nor as dropped, and
`report.byDesign()` gathers the terms by registry.

```java
List<String> lost = new ArrayList<>();
if (!report.isComplete()) {
    for (WriteNote note : report.notes()) {
        lost.add(note.toString());   // kind, semantic path and reason
    }
}
```

[`cii-roundtrip.md`](../conformance/writers/cii-roundtrip.md) and
[`ubl-roundtrip.md`](../conformance/writers/ubl-roundtrip.md) show what the two writers produce
over the corpus and the examples, measured against the artefacts and by reading the result back.

## Writing the XR representation

`XrExporter` writes an ESJ document back as an XR document: the same semantic XML the stylesheets
produce, and the input `XrImporter.readXr` reads. It is not a syntax writer.

```java
XrExporter exporter = new XrExporter();
byte[] xr = exporter.toXr(document);

ExportResult exported = exporter.toXrWithReport(document);
List<ExportNote> left = exported.report().notes();
```

The element names, the attributes the supplementary components are written as and the order of
sibling elements come from the XRechnung semantic model schema of the same KoSIT project.
`esj-xr/src/main/resources/de/bsnsoft/esj/xr/xr-elements.tsv` is derived from it, checked in, and
derived again on every build to be compared. The same document written twice gives the same bytes.
Every instance of the corpus is imported, written and read again.

The report names what the XR representation has no place for: a value at a path it has no element
for (`NO_ELEMENT`), content carrying a character XML 1.0 cannot hold (`NOT_REPRESENTABLE`), a
supplementary component the element cannot carry (`COMPONENT_DROPPED`) and the `extensions` subtree
(`EXTENSIONS_DROPPED`). `source` is dropped without a note: the importer writes a new one when it
reads the result back.

## Rendering an invoice for a reader

`esj-render` has two renderers. Both take a `RenderOptions`, and neither changes the document.
Layout, template and page bound concern only the PDF one, the byte bound only the HTML one.

```java
HtmlRenderer html = new HtmlRenderer();
String german = html.render(document);
String english = html.render(document, RenderOptions.defaults()
        .withLanguage(RenderLanguage.ENGLISH));

RenderResult result = html.renderWithReport(document, RenderOptions.defaults());
List<ExportNote> notLeftBehind = result.report().notes();

PdfRenderer pdf = new PdfRenderer();
byte[] a4 = pdf.render(document);
byte[] usLetter = pdf.render(document,
        RenderOptions.defaults().withLanguage(RenderLanguage.ENGLISH)
                .withPageSize(PageSize.LETTER));
byte[] generic = pdf.render(document,
        RenderOptions.defaults().withLayout(Layout.GENERIC));
```

The HTML rendering is the document written as the XR representation and handed to
`xrechnung-html.xsl` of the KoSIT visualization. Its report is `XrExporter`'s, and the `extensions`
subtree never reaches it. The PDF is PDF/A-3b, drawn with PDFBox in one of two layouts.
`Layout.LETTER` is a business letter and the default (`RenderOptions.DEFAULT_LAYOUT`);
`Layout.GENERIC` has the shape of the semantic model. `withTemplate(…)` brings a letterhead, a logo,
colours, fonts, margins, places for extension terms and a layout, which `withLayout(…)` overrules
([`templates.md`](templates.md)). `withPaymentCode(…)` decides the EPC QR code of the letter,
`withCodes(…)` whether a code stands beside its name. `withMaxPages(int)` (2 000) and
`withMaxHtmlBytes(long)` (1 GiB of UTF-8, counted while written) throw `EsjLimitException`. Two runs
give the same bytes. An edition the registry does not describe is refused with
`IllegalArgumentException`. [`rendering.md`](rendering.md) is what each shows.

**The letter leaves out a closed list of terms** that say nothing about the sale, such as the
specification identifier BT-24 ([the list](letter-layout.md#what-the-letter-leaves-out)).
`withFurtherDetails(FurtherDetails.ALL)` prints them. `renderWithReport` tells you which values of
this document are not on the pages, with the path and the reason of each:

```java
Rendering letter = pdf.renderWithReport(document, RenderOptions.defaults());
for (NotPrinted value : letter.notPrinted()) {
    System.out.println(value.path() + " " + value.reason());
}
```

`withHybrid(true)` says that the pages go into a hybrid invoice, and the first one then carries the
mark *EN 16931:2017 via ESJ* beside its title. **You answer for that statement**, so decide it over
the invoice as you attach it:

```java
WriteResult attached = CiiWriter.writeWithReport(invoice, WriterOptions.defaults());
List<RuleFinding> findings = En16931Pack.engine(Registry.en16931()).evaluate(invoice);
SyntaxReport official = SyntaxValidator.validate(attached.xml());
boolean sound = attached.report().isFaithful()
        && findings.stream().noneMatch(RuleFinding::fatal)
        && official.verdict() == ValidationStatus.VALID;
```

Render with `withHybrid(sound)` and embed the invoice into those pages
([`pdf-output.md`](pdf-output.md#embedding-the-invoice));
[`HybridInvoice.java`](../examples/java/HybridInvoice.java) does both. `withMark(InvoiceMark)`
chooses between `FRAMED`, `PLAIN`, `OMIT` and `TEMPLATE`, the default.

## Validating against the official artefacts

`esj-syntax` checks an XML invoice against the rules of its profile: its XML Schema, the EN 16931
Schematron of CEN/TC 434 and the Schematron of the core invoice usage specification the document
names in BT-24. Those artefacts travel with the repository as validation packs under `packs/`. ESJ
executes them as data and never reimplements them.

```java
SyntaxReport report = SyntaxValidator.validate(Files.readAllBytes(invoice));

ValidationStatus verdict = report.verdict();
List<SyntaxFinding> fatal = report.fatal();
List<SyntaxFinding> warnings = report.warnings();
```

A finding names the rule identifier as the artefact reports it, its category, the level the
artefact set, the message and location it wrote, and the pack and component that produced it. The
verdict is `INVALID` when any finding is fatal. Findings are ordered by engine, category,
identifier and location, so two runs over the same bytes produce the same report.

```java
SyntaxOptions options = SyntaxOptions.defaults()
        .withMaxInputBytes(16L * 1024 * 1024)
        .withMaxRuntime(Duration.ofSeconds(30));
SyntaxReport report = SyntaxValidator.validate(Files.readAllBytes(invoice), options);

List<ComponentRun> ran = report.ran();
List<SkippedComponent> skipped = report.skipped();
Optional<String> profileNote = report.profileNote();
boolean profileRulesSkipped = report.profileRulesSkipped();
boolean coreFindingsOpen = report.coreFindingsOpen();
```

`profileNote` is set where a component of the pack was left out because of the profile the document
names. `profileRulesSkipped` is the same fact without the sentence. `ran` and `skipped` say which,
and [`validation.md`](validation.md) has the two cases.

`coreFindingsOpen` is true where BT-24 names an extension the pack carries no rules for. The
findings of the EN 16931 Schematron are then warnings whose `flag()` keeps the level the artefact
set, and the verdict is `INDETERMINATE` at most. An extension may relax rules of the standard, so
the core rules cannot decide it alone. It is true as well where BT-24 names another edition of
EN 16931; the findings of the schema are then warnings too. `PackSelection.unknownExtension()` and
`unknownEdition()` are the same tests before a run. A pack named with `SyntaxOptions.withPack` decides as before and leaves the flag false
([`validation.md`](validation.md#when-a-profile-brings-no-rules-with-it)).

A pack may name known defects of the rules it publishes (`Pack.knownDefects()`, preview). A fatal
finding such an entry matches is a warning whose `flag()` stays fatal, and the report pairs it
with the entry:

```java
for (KnownDefectFinding known : report.knownDefects()) {
    String rule = known.finding().code();
    String issue = known.defect().issue();
    String sentences = known.defect().sentences();
}
SyntaxOptions published = SyntaxOptions.defaults().withAsPublished(true);
SyntaxOptions schema = SyntaxOptions.defaults().withSchemaOnly(true);
```

`withAsPublished(true)` keeps every finding at the artefact's level and still pairs the defects.
`withSchemaOnly(true)` runs the schema of the syntax alone, streaming, without a tree; the rule sets
are in `skipped()` with `SkippedComponent.Reason.SKIPPED_BY_CALLER`, and the verdict is
`INDETERMINATE` unless the schema refuses the document
([`validation.md`](validation.md#known-defects-of-published-rules)). `Pack.profileName(id)` gives
the name a pack knows for a profile.

The message of a schema finding is the platform validator's, in the default locale of the virtual
machine. The rule identifier in `code` is read off the front of it and is the same everywhere. If
your reports travel, fix the locale.

A rule set that stops over a document is a fatal finding of that component with the code
`ARTEFACT-STOPPED`, not a `PackException`. Its `ComponentRun` stays in `ran()` and carries
`stopped() == true`. The exception is kept for a pack that cannot be read or an artefact that will
not compile. Reaching either limit ends the run in an `EsjLimitException`, not in a verdict;
`bound()` names `maxInputBytes` or `maxRuntime` and the value it had. A document of a syntax no
pack binds raises `SyntaxNotSupportedException`.

Which packs are available, and under which licences:

```java
for (Pack pack : Packs.bundled()) {
    String identity = pack.directory();
    SortedSet<String> licenses = pack.licenses();
}
Pack fromDisk = Packs.fromDirectory(directory);
PackSource source = fromDisk.source();          // SUPPLIED
```

`source()` is the one thing about a pack that the pack does not get to say; a report reads
everything else out of its manifest. `PackCatalog.withDirectories(directories)` reads pack
directories beside the bundled packs, and `SyntaxOptions.withPacks(catalog)` lets a document choose
among them. `PackRecipes` and `PackFetcher` are what `esj packs fetch` runs
([`validation.md`](validation.md#packs-made-on-this-machine)). Compiling a schema library and a
rule set does not depend on the document, so each artefact is compiled once per process and shared.
A `ComponentRun` reports the run and the compilation apart.

## Checking the business rules

`esj-rules` answers the third question, the only one you can put to a document that was never XML:
do the business rules of EN 16931-1, clause 6.4 hold? They are written over business terms, not
over the XPath of a syntax, so one rule serves UBL, CII and a native document.

```java
RuleEngine engine = En16931Pack.engine(Registry.en16931());

List<RuleFinding> findings = engine.evaluate(document);
boolean rejected = findings.stream().anyMatch(RuleFinding::fatal);
```

A finding carries the rule identifier as its `code`, the category (`EN_BR`, `EN_DEC` or `EN_CL`),
the severity the rule declares, a message naming the terms and the values seen, the semantic paths
the rule read, and the pack identifier and version with the engine name `native`.
`RuleFinding.ORDER` sorts a report so that two runs over one document produce the same list.
Compiling a pack is the expensive part and does not depend on the document. Compile an engine once
and evaluate it many times; it is immutable and safe to share between threads. `En16931Pack.engine`
is the pack this build carries, brought together from 3 things:

```java
RulePack pack = RulePacks.bundled(En16931Pack.PACK_ID, En16931Pack.version());
RuleEngine other = RuleEngine.compile(pack, Registry.en16931(),
        CodeLists.bundled(pack), En16931Pack.javaRules());
```

You supply the third argument for a pack you did not write. **The manifest names the classes of the
rules written in Java; it does not load them**, so `compile` checks that exactly the named
instances arrived. A pack that names a code list it has no snapshot for does not compile either: a
membership test against a list nobody loaded would pass every code. Either way the refusal is a
`RulePackException`, a fault of the installation, never a statement about an invoice. A document
the engine cannot decide a rule on produces an informational finding.

[`../conformance/rules/coverage.md`](../conformance/rules/coverage.md),
[`../conformance/rules/not-applicable.md`](../conformance/rules/not-applicable.md) and
[`../conformance/rules/ledger.md`](../conformance/rules/ledger.md) show what the pack covers, what
it does not, and what it comes to beside the official artefacts.
[`../rules/README.md`](../rules/README.md) is the rule language. These findings are a layer of
their own and never ESJ conformance (`SPEC.md` 9.4). CEN/TC 434 and the core invoice usage
specifications remain the authority on the rules.

## Checking an invoice

`InvoiceCheck` of `esj-check` runs what `esj validate` runs, in one call: the container of a PDF,
the official XSD and Schematron of the profile, the structural layers, the native business rules,
the written syntax of an ESJ document and the esj checks of the pages. It takes the bytes of an XML
invoice, of a hybrid PDF or of an ESJ document. It is a preview.

```java
InvoiceCheck check = InvoiceCheck.with(CheckOptions.defaults());
try {
    CheckResult result = check.check(Files.readAllBytes(file));
    System.out.println(result.verdict().map(Enum::name).orElse("no verdict"));
    for (CheckReason reason : result.reasons()) {
        System.out.println(reason.component() + ": " + reason.cause());
    }
    for (CheckFinding finding : result.findings()) {
        if (finding.severity() == Severity.ERROR) {
            System.out.println(finding.code() + ": " + finding.message());
        }
    }
} catch (InvoiceCheckException e) {
    System.out.println(e.reason() + ": " + e.getMessage());
}
```

`with` reads the packs once. The check is immutable and can be shared between threads.
`CheckOptions.defaults()` are the defaults of `esj validate`, except that `ESJ_PACKS` is not read:
`withPackDirectories` names pack directories. The other `with` methods match the options of the
command: `withNativeRules`, `withOfficialArtefacts` (`FULL`, `SCHEMA_ONLY`, `NONE`),
`withAsPublished`, `withPack`, `withExtensions`, `withPageCheck`, `withSignatureCheck`,
`withMaxRuntime` and the bounds.

The verdict, the `reasons`, `core()` and `profile()` are those of `esj validate --output json`.
Every finding has its part of the check, its engine and code, the level that counted and the level
the rule declares, and the business term paths where they are known. `document()` is the semantic
document that was read, `pages()` the esj checks of a PDF, `signature()` the domain signature where
it was asked for.

A bound or the time limit is no exception: the result then has no verdict, and `limit()` names
what was met. Bytes that carry no invoice throw `InvoiceCheckException`; its `reason()` is
`NO_INVOICE_IN_PDF`, `SEVERAL_INVOICES`, `UNKNOWN_KIND`, `NOT_WELL_FORMED`, `UNSUPPORTED` (ZUGFeRD
1.0), `NOT_CHECKABLE` (an invoice ESJ recognizes and has no rules for) or `UNREADABLE`. The check runs in the caller's process: for input from strangers, run the command
line as a process of its own ([`deployment.md`](deployment.md)).

### The answer

`result.answer()` is the answer for the person who received the invoice: one of six, its points,
its small differences (`remarks()`) and what was checked, in German and English ([`answer.md`](answer.md)). `e.answer()` is the answer
to bytes that carry no invoice. `Badge.svg` draws it. Both are a preview.

```java
InvoiceCheck check = InvoiceCheck.with(CheckOptions.defaults());
Answer answer;
try {
    answer = check.check(Files.readAllBytes(file)).answer();
} catch (InvoiceCheckException e) {
    answer = e.answer();
}
System.out.println(answer.headline().in(AnswerLanguage.DE));
for (AnswerPoint point : answer.points()) {
    System.out.println("- " + point.title().in(AnswerLanguage.DE) + ": "
            + point.text().in(AnswerLanguage.DE));
}
Files.writeString(badgeFile,
        Badge.svg(answer, AnswerLanguage.DE, Badge.Appearance.LIGHT));
```

The answer changes neither the verdict nor the findings. Its headlines are *Gültige E-Rechnung* /
*Valid e-invoice*, *n Punkte prüfen* / *Check n points*, *Berichtigung nötig* / *Correction
needed*, *Betrug möglich* / *Possible fraud*, *Keine E-Rechnung* / *No e-invoice* and *Teilweise
geprüft* / *Partly checked*. Every badge has the same size, so a program can place it once.

### What the reading noticed

`result.imported()` is the report of the reading: a value that was left out, a line the profile
does not count, bytes read in a charset other than the declared one. These notes are no findings
and no points of the answer. An ESJ document has none.

```java
CheckResult result = check.check(Files.readAllBytes(file));
for (ImportNote note : result.imported().notes()) {
    System.out.println(note.level() + " " + note.kind() + " at " + note.location());
}
```

## Does the page show the invoice

A hybrid PDF is the invoice twice: the XML and the page a person approves. `PageChecks` of
`esj-pdf` looks for the IBAN, the number, the dates, the totals and the VAT of the XML in the text of
the pages ([`page-checks.md`](page-checks.md)). It is a preview.

```java
byte[] pdf = Files.readAllBytes(pdfFile);
SemanticDocument invoice = PdfInvoiceImporter.importPdf(pdf).document();
PageCheckReport pages = PageChecks.run(pdf, invoice);

if (pages.status() == PageCheckReport.Status.MISMATCH) {
    for (PageFinding finding : pages.findings()) {
        System.out.println(finding.code() + ": " + finding.message());
    }
}
for (PageCheck value : pages.values(PageCheck.Status.FOUND)) {
    PageOccurrence first = value.occurrences().get(0);
    System.out.println(value.kind().label() + " on page " + first.page() + ": " + first.text());
}
try (OutputStream copy = Files.newOutputStream(markedFile)) {
    MarkedCopy.write(pdf, pages, copy);
}
```

`run` never throws for what is in the file. A page nobody can read, a bound that is reached and an
error of the PDF library all end in `NOT_COMPARED` with a reason. An occurrence has its page, the
text as printed and its boxes in points of that page. Before you approve a payment, look for
`PageFinding.IBAN_OTHER`: the page names another account than the invoice.

`NOT_COMPARED` is no match: an account, the total with VAT or the amount due was not compared, or the
pages could not be read, and `pages.reason()` says why. `PageCheck.Kind.isPayment()` names these three.

The dates are `INVOICE_DATE`, `DELIVERY_DATE`, `PERIOD_START`, `PERIOD_END` and `DUE_DATE`. A due date
found as a payment period in days is `FOUND` with the reason `PAYMENT_PERIOD`. One that ends a cash
discount the page extends is `MISSING` with `CASH_DISCOUNT` and the finding
`PageFinding.DUE_DATE_DISCOUNT`. A due date that is `NOT_COMPARED` never makes the file `NOT_COMPARED`.
A delivery date or a day of the invoicing period found as its month is `FOUND` with `MONTH`, a delivery
date in a range of dates with `IN_A_RANGE`; with `PAYMENT_PERIOD` these are the found values with a
reason. On pages that name no other date they are `NOT_COMPARED` with `NO_OTHER_DATE`, which never makes
the file `NOT_COMPARED` either.

`onPage()` of a value that is not found is what the pages name in its place: a `PageReading` with the
value in the form of the XML, the text as printed, the page and the boxes. It is filled only where the
page says what the value is, by a label or a column head
([`page-checks.md`](page-checks.md#what-the-page-names-instead)). A due date has `days()`, the payment
period of the XML, and `pageDays()`, the days the page grants without discount.

Where the heap is nearly full, the check asks the JVM to collect garbage before it gives up, and that
stops the whole application for a moment. It does so at most once per check, and `MarkedCopy` once per
copy.

`PageCheckOptions` has the bounds. `MarkedCopy` writes the pages with a green box around every value
found, without the invoice and without any other attachment. It throws `EsjLimitException` past a
bound and `PdfException` for a file it cannot copy.

## Building from source

Build with Maven and a JDK 17, 21 or 25; the compiler targets release 17.

```text
mvn -B verify
```

That compiles the 14 modules, runs every test, builds the source and Javadoc jars and writes
`esj-cli/target/esj.jar`, which `bin/esj` runs. Warnings are errors in `javac` and in Javadoc. The
generated sources under `esj-typed/src` and `esj-invoice/src` and the model schemas under `schema/`
are checked in. Regenerate them from the registries with

```text
mvn -B -Pgenerate -pl esj-generator -am process-classes
```

which must leave the tree unchanged; `.github/workflows/ci.yml` fails where it does not.

## The three version numbers

| Number | Where it is written | Value today |
|---|---|---|
| format version | the `version` member of every document, `SPEC.md` | `1.0` written; `1.0` and `0.1` read |
| semantic model edition | the `semanticModel` member of every document, the `edition` member of the registry | `EN16931-1:2017+A1:2019/AC:2020`, `EN16931-1:2026` |
| artifact version | `pom.xml` | `1.7.0-SNAPSHOT` |

The format version follows `MAJOR.MINOR`; a reader rejects a version it does not implement.
`SemanticDocument.formatVersion()` is the version a document carries. It is the one it was read in,
kept by `toBuilder()`, the editor, `derive` and the upgrade, or `Esj.formatVersion()` for a
document built here. The writers write it, so a document of 0.1 keeps its canonical bytes. A reader
needs no registry for the edition a document names; the model layers then report
`ESJ-L2-EDITION-UNKNOWN` (`SPEC.md` 9.2). The artifact version says nothing about the format; the
libraries are on Maven Central from 0.9.0 ([`releasing.md`](releasing.md)). `Esj.formatVersion()`
and `Esj.defaultSemanticModel()` return the first two of this build, `Esj.acceptedFormatVersions()`
the versions its reader reads. A registry names an edition by `editionKey()` (`2017`), `edition()`
(`EN 16931-1:2017+A1:2019/AC:2020`) and `semanticModel()` (`EN16931-1:2017+A1:2019/AC:2020`).
[`compatibility.md`](compatibility.md) is what each promises.
