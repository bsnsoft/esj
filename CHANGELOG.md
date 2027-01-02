# Changelog

The format is [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project uses
[semantic versioning](https://semver.org/spec/v2.0.0.html). A change to the format itself is
named here under *Format*.

## [1.8.0] — unreleased

## [1.7.0] — 2027-01-02

### Added

- The module `esj-check` (preview): the complete check of `esj validate` in one call.
  `InvoiceCheck.with(CheckOptions.defaults()).check(bytes)` takes an XML invoice, a hybrid PDF or
  an ESJ document and returns a `CheckResult` with the verdict, the reasons, the facts about the
  core model and the profile, every finding with its level, the document, the esj checks of the
  pages and, on request, the domain signature. A bound or the time limit gives a result without a
  verdict; bytes that carry no invoice throw `InvoiceCheckException` with a reason. `esj validate`
  runs the same code. ([`docs/java-api.md`](docs/java-api.md#checking-an-invoice))
- **An answer for the person who received the invoice** (preview). Beside the verdict, every
  check gives one of six answers: *Gültige E-Rechnung* / *Valid e-invoice*, *n Punkte prüfen* /
  *Check n points*, *Berichtigung nötig* / *Correction needed*, *Betrug möglich* / *Possible
  fraud*, *Keine E-Rechnung* / *No e-invoice* or *Teilweise geprüft* / *Partly checked*, with its
  points in German and English, what was checked ("Geprüft: Aufbau, EN 16931, XRechnung, Werte im
  PDF, Aufbau des PDF.") and what no check of a file answers ("Nicht geprüft: Bestellung,
  Lieferung, Inhaber des Kontos."). A point has a title of at most five words and a short text
  with the values and what to do; it names the rule and the business terms apart from its words;
  where two amounts disagree, both stand as values ("In der Rechnung 90,00 EUR, richtig 100,00
  EUR."); two or more amounts not in the PDF are one point; an answer that asks for a correction
  gives every point a polite text to send to the supplier. Numbers follow the language. The
  answer changes neither the verdict nor the exit code. `esj validate --output json` has the
  member `answer`; the text output starts with the answer and its points before `Input:`, and the
  verdict stays the last line; `esj view` and the reports show it at the top, and `esj serve` and
  `esj mcp` return it from `validate`. `CheckResult.answer()` and
  `InvoiceCheckException.answer()` give it in Java. ([`docs/answer.md`](docs/answer.md))
- **Possible fraud.** Where the PDF names an account in another country than the account of the
  data, or the data one in another country than every account in the PDF, the answer is *Betrug
  möglich* / *Possible fraud*, before every other answer but *No e-invoice*. The point *Konto in
  anderem Land* / *Account in another country* names both countries and says what to do: "Konto
  im PDF: Litauen. Konto in den Daten: Deutschland. Rufen Sie den Lieferanten an, bevor Sie
  zahlen." This answer gives no text to send. The points of a correction stand below it. One table
  in `esj-check` weighs every difference between PDF and data, with its reason
  ([`docs/answer.md`](docs/answer.md#how-much-a-difference-between-pdf-and-data-weighs)).
- **Small differences.** A date or a VAT rate that differs between PDF and data is a remark, no
  point: `Answer.remarks()`, `answer.remarks` in `--output json`, `esj serve` and `esj mcp`, a line
  `small difference:` under the answer in the text output, *Kleine Unterschiede und Hinweise* in
  the details of `esj view`, and *Kleine Unterschiede* in both reports. An answer with remarks only
  is *Valid e-invoice*. Where the PDF names another value, the remark gives both: "Anderes
  Lieferdatum: PDF: 31.01.2026. Daten: 30.01.2026." An invoice number that the PDF writes in
  another notation (`2026-40815` for `2640815`, `4711/26` for `4711`) is a small difference too.
- **What was not compared is said.** Where the account of the data may stand in a picture or in
  unreadable text of the PDF, the answer lists *Werte im PDF ohne Konto* / *values in the PDF
  except the account* as checked, and a detail gives the reason.
- **A PDF with a password** has its own answer: *PDF mit Passwort* / *PDF with password*, and
  the request for a file without one, in `--output json`, the badge, `esj view`, the reports,
  `esj serve` and `esj mcp`. The exit code stays 2.
- **The badge** (preview): `esj validate --badge answer.svg` draws the answer as one line of SVG,
  also where the exit code is not 0 and for a file without an e-invoice; `--badge-lang de|en`,
  `--badge-dark`, and `badge=light|dark` in `esj serve` and `esj mcp`. It holds nothing of the
  invoice and loads nothing: every badge has the same size, in both languages and for every
  answer up to *99 Punkte prüfen*; its text is drawn as outlines of Liberation Sans, made by
  `dist/artwork/Glyphs.java`. `Badge.svg` draws it in Java. It carries no `id`, so several badges
  can stand in one page; `role="img"` and `aria-label` name it.
- `CheckResult.imported()`: what the reading of the file noticed, such as a value left out or a
  line the profile does not count, as the `ImportReport` of `esj-core`. These notes are no points
  of the answer.
- **The esj checks say what a person sees on the page in place of a value.** `PageCheck.onPage()`
  (preview) names, for a value that is missing, what the pages show instead, with text, page and
  boxes: a delivery, invoice or due date right behind its label or below a column head, and an
  invoice number behind its label, or the number of the XML with more joined to it than up to three
  letters (`4711008/2`, `2026-4711008`). A due date has `days()` and `pageDays()`. Where it is the
  last day of a cash discount, the value names the later day the page grants. The finding ends with
  `; the pages name 2026-05-15`, `--output json` has `onPage`, `days` and `pageDays`, and
  `esj validate`, the report, `esj view`, `esj serve` and `esj-check` show it as
  *Im PDF: 15.05.2026* / *In the PDF: 2026-05-15*. The same names another first or last day behind a word for the
  invoicing period: `Leistungszeitraum 01.03.2026 bis 31.03.2027`.
  ([`docs/page-checks.md`](docs/page-checks.md#what-the-page-names-instead))
- The import note `SEVERAL_VALUES` (`ImportNote.Kind`): the source states different due dates for
  BT-9, and the note says which one was written, or that none was.
- **`esj validate` reports a PDF that would act in a viewer** (`PDF-ACTIVE-CONTENT`, in the
  PDF structure row). Scripts, launch and submit actions and actions on opening are a warning,
  since PDF/A forbids them; a move to a page on opening is not counted. Links alone, with a
  scheme other than `http`, `https`, `mailto`, `tel` or `sms` or to another file, are
  information. Each kind is counted, never quoted. It changes neither the verdict nor the exit
  code, and a file with more objects than the look walks is still validated.
  ([`docs/pdf-input.md`](docs/pdf-input.md))
- `MarkedCopy.clean` (preview): the copy of the pages without boxes that `esj view` shows.

### Changed

- **Both importers read the due date of several payment terms by one rule.** A CII invoice, as the
  profile EXTENDED of ZUGFeRD / Factur-X writes it, may state one payment term per cash discount,
  each with its own due date. Until now the streaming reader took the first date, often the cash
  discount deadline, and dropped the other texts; the XSLT path reported `MALFORMED` at `/BT-9` and
  joined the texts with `;`. Now: where every date belongs to a cash discount
  (`ApplicableTradePaymentDiscountTerms`) and another term without one states a text but no date
  ("30 days net"), BT-9 stays empty with a warning, because a discount deadline is no due date;
  otherwise, where every date is the same, it is BT-9; otherwise the date of the only term without a
  cash discount is BT-9, with an information note; otherwise, or where a term is a partial payment,
  BT-9 stays empty with a warning that names the dates. A note names at most ten dates. The same
  holds for a UBL credit note with a due date in several payment means. One term is read as before.
  The texts of all terms (BT-20) arrive, joined one per line in the order of the document, in CII and
  in UBL; the structured cash discount of XRechnung (`#SKONTO#…`) stays intact. A mandate reference
  (BT-89) repeated unchanged in each term is one value without a note. **The semantic digest of such
  invoices changes.** Documents with a single payment term, among them the whole conformance corpus,
  read as before.
  ([`docs/validation.md`](docs/validation.md#what-the-import-reports))
- An invoice number of four digits or more is found on the page with up to three letters joined to
  it by `/`, `-`, `_` or `.` (`4711008/T`, `RE-4711008`), and the place covers all of it. A number of
  the XML that carries such letters is found without them only behind a label such as
  *Rechnungsnummer*. Before, neither counted: `RE-4711008` was not `4711008`, and `4711008` was not
  `4711008/T`.
- A day of an invoicing period that is not made of whole months is found by the month it lies in,
  as a delivery date is (`month`): 1 March 2026 to 20 March 2027 on a page that says
  `03/2026 – 03/2027`, the second month also in the next line of a cell. Before, a month counted
  only where both days lay in it, and such a page missed both days.
- The warning `PDF-AF-RELATIONSHIP` says what it is about: how the PDF marks the relation of the
  invoice attachment to the pages, and that a hybrid invoice marks it as `Alternative`. It read as
  if the name of the attachment were wrong.
- `esj validate --output json` prints one JSON object also for a file it refuses (exit code 2, 4
  or 7): the member `answer` and the member `error`, the message that goes to the error stream.
  So it does for an empty file and for one over the bound of its kind, which are refused while
  they are read, and `--badge` draws their badge. The exit code is unchanged. The refusal of `validate` in `esj serve` and `esj mcp`
  carries the same `answer`.
- **The page of `esj view` is new: one look, and you know.** At the top the answer, in a card
  tinted by its kind: *Gültige E-Rechnung* alone; one point with its text; several points as
  titles that open to their text, the first three and the rest under *n weitere*. A doubt about
  the signature stands in the card too. Under it one row of views, *PDF · Rechnung · KoSIT*, and
  *Details* at the right, and the selected view on a sheet as high as the window; the PDF is shown
  without the tools of the viewer. *Details* holds, in quiet type, the invoice in five lines, the
  small differences and notes, the table *Im PDF gefunden*, *Geprüft* and *Nicht geprüft*, the
  files, and with `--report` the technical report, closed. Nothing is said twice. `esj view`
  checks the invoice always, also without `--report`, and `esj view --output json` has the member
  `answer`; the exit codes stay. A page that leads nowhere says in one sentence what the file is
  and in a second what to ask the sender for: "Die Datei ist leer." A limit is *Kein Ergebnis* /
  *No result*. The title of the browser tab is the headline and the file name. A narrow screen
  shows one column.
- **The report opens with the answer.** `esj validate --report` in HTML shows the answer with all
  its points, one line of what the invoice is, and the invoice on a sheet; the technical report is
  folded under *Technischer Prüfbericht*. The PDF report has the same card on its first page, in
  the colours of the HTML card, then the facts and what was checked, then the invoice, then the
  *Technischer Anhang* on pages of its own. A card with more points than a page holds goes on
  without its panel on the next page. In both cards the title of a point is set bold.
- **A report names the file, not its folders.** The foot of every page of the PDF report and the
  title of the HTML report say `Prüfbericht — rechnung.pdf`; the full input stays in *Identität*
  in the technical part.
- **The README says first what ESJ is for**, with one example for each thing it does, and there is
  one in German ([`README.de.md`](README.de.md)). Every page under `docs/` opens with what the
  reader gets; the technical part comes after it.
- **Shorter words, in the PDF.** Every title, text, list and line says *im PDF* / *in the PDF*
  where it said *auf der Seite* / *on the page*; only a page number says *Seite 2*. The text
  output of `esj validate` and `esj embed` too: `not in the PDF`, `in the PDF:`. The icon of
  *Correction needed* is a circle with a cross.
- The findings `PAGE-VALUE-MISSING` of a date or a VAT rate and `PAGE-DUE-DATE-DISCOUNT` have the
  severity information instead of warning: such a difference changes neither whom nor how much is
  paid. Their codes, the status of the value and `checks.status` stay. `esj validate`, `esj embed`
  and the reports count them as information; `esj view` marks the value in a quiet colour.
- The sentence of a rule on decimals names the number its edition allows: two for an amount of
  2017, the minor unit of the currency for 2026, none where it is not known. It names the business
  term in words and its value, and the line where it is one: *Zu viele Nachkommastellen*:
  "Position 1, Nettobetrag 250,125 EUR: erlaubt sind zwei." Where the finding names no path, the
  value is looked up in the document.
- A rule of EN 16931 that the named profile allows to be broken is no point. Where the profile
  checks a rule of its own in its place and that one is broken too (`BR-FXEXT-CO-10` for
  `BR-CO-10` in ZUGFeRD EXTENDED), it is one point, worded as the core rule, with both rules in
  `rules`. A ZUGFeRD EXTENDED invoice with one wrong sum had four points.
- A PDF whose scripts or actions a viewer may run (`PDF-ACTIVE-CONTENT` at warning) is a point of
  *Check n points*, after accounts and amounts: *PDF enthält aktive Inhalte* / *PDF with active
  content*. A link a person has to click stays information and no point.
- The answer says what kind of file it is. An empty file, also one of blanks only: "Die Datei ist
  leer." An XML file of ZUGFeRD 1.0, and a PDF that carries one: "Altes Format ZUGFeRD 1.0 von
  2014, nicht nach EN 16931." An XML invoice in FatturaPA, KSeF FA or Facturae is named by its
  format, "Format FatturaPA, nicht nach EN 16931." (`other-format`); XML of any other kind is "XML,
  aber keine Rechnung in einem Format der EN 16931." (`other-xml`). An invoice ESJ recognizes and
  has no rules for is `InvoiceCheckException.Reason.NOT_CHECKABLE`; `UNSUPPORTED` is ZUGFeRD 1.0
  only. An invoice that is INVALID only because of the description in the PDF is *Valid
  e-invoice*, and one sentence says why, also in the text output of `esj validate`. `NoInvoiceReason` has `EMPTY`, `OTHER_FORMAT`
  and `OTHER_XML`, `InvoiceCheckException.Reason` has `EMPTY`, `OTHER_FORMAT` and `OTHER_XML`, and
  `InvoiceCheckException.format()` names the format.
- The native image carries the German and the English locale, so that the names of countries are
  the same as on the JVM.

### Fixed

- **Both importers build the same document from every invoice of the conformance corpus, and
  say the same about what they could not carry.** The streaming reader (default of every command)
  and the XSLT path (`--importer xslt`, `XrImporter`) were compared over 1,175 invoices; a test now
  runs both over `conformance/` and over some four hundred variants with one optional element
  removed and requires the same values and the same semantic digest. The differences that stay by
  design are listed in [`conformance/readers.md`](conformance/readers.md#differences-that-stay).
  **The semantic digest changes** for these invoices, on the path named:
  - *XSLT path, CII:* the value added tax point date code (BT-8) is given in UNTDID 2005, as on the
    streaming reader (`5`, `29`, `72` become `3`, `35`, `432`); such an invoice was `INVALID`
    there (`BR-CL-06`). Both readers and the CII writer take the codes from one table.
  - *XSLT path, CII:* the remittance information (BT-83), the mandate reference (BT-89) and the
    creditor identifier (BT-90) of an invoice without a payment means that states its type code
    reach the document; they were lost without a note.
  - *XSLT path, UBL:* the creditor identifier (BT-90) of an invoice without a payment mandate
    reaches the document.
  - *XSLT path, CII:* the scheme of the invoiced object identifier (BT-18) and of a line's object
    identifier (BT-128), which CII writes in the sibling `ram:ReferenceTypeCode`, is kept.
  - *XSLT path, CII:* a party's `ram:GlobalID` without a scheme, and a `ram:ID` beside a
    `ram:GlobalID`, reach BT-29, BT-46, BT-60 and BT-71 in the order of the document; `BR-CO-26`
    faulted a seller identified by such an identifier alone.
  - *Both paths, CII:* a scheme on a party's `ram:ID` is kept where it is a code of ISO/IEC 6523
    and dropped with a `COMPONENT_DROPPED` warning otherwise. The streaming reader dropped every
    such scheme without a note, the XSLT path kept every one. For a term that holds one identifier,
    one with a scheme replaces an earlier one without. The reasons (`BR-CL-10`, `BR-CL-11`) are in
    [`docs/validation.md`](docs/validation.md#what-the-import-reports).

  What the readers report changes too, without changing a document:
  - The same value said twice at one term (a party's `ram:ID` and `ram:GlobalID` alike, a repeated
    payment means, a mandate reference in each payment term) is one value and no note, on both
    paths. Two different values keep one and give `DUPLICATE_PATH` on both paths; the streaming
    reader skipped the second without a note.
  - The scheme that only tells a tax registration from another (`VA`, `FC`, `VAT` at BT-31, BT-32,
    BT-48, BT-63; `SEPA` at BT-90) is dropped without a note on both paths; any other scheme there
    is noted. Over the corpus the XSLT path wrote 89 such notes, the streaming reader 34
    `DUPLICATE_PATH` notes; now neither writes one.
  - An amount written with more fraction digits than its type keeps (`319.860`) gives
    `SCALE_REDUCED` from the streaming reader too.
  - The streaming reader reports what it leaves out of a tax category without its tax type
    (`UNPLACEABLE`), where another part of the same element was read.
  - The XSLT path no longer reports the specification identifier (BT-24) of a UBL document as
    empty where the document states none; the stylesheet writes that element itself.
- The esj checks of the pages take a number behind a word ending in `rechnung` or `gutschrift`
  followed by `Nr.`, `Nr:`, `Nr` or `Nummer` (`Sammelrechnung Nr.`, `EINKAUFSGUTSCHRIFT Nr:`,
  `Abschlagsrechnung Nummer`) as the invoice number the page names.
  ([`docs/page-checks.md`](docs/page-checks.md))

### Security

- **`esj view` never frames the received PDF.** It showed the file itself where it could not mark
  the pages: with a form field on them, with nothing found, or with `--no-page-check`. A script in
  that PDF then ran in the PDF viewer of the browser, and a link over its page replaced the page of
  ESJ, the one that shows the verdict, with another address on the first click. The tab now shows a
  copy of the pages in every case, with or without boxes, which carries no action, script, link,
  form, attachment or signature. A form field stays as the picture the file draws of it; a value the
  file leaves to the viewer to draw is left out, and the page says so. Where no copy can be made,
  the tab shows no PDF. The received file stays a link of its own, opened in a new tab where a
  browser does not download it, `<stem>.copy.pdf` is new beside the page,
  and `--output json` names it under `files.copy`. ([`docs/view.md`](docs/view.md))
- The page of `esj view` states `default-src 'none'` and allows only its style sheet and the frames
  of its own files.
- The files `esj view` writes, and the copy of the received file, have a `_` in the place of every
  character that steers the reading order (U+061C, U+200E, U+200F, U+202A to U+202E, U+2066 to
  U+2069), so that a name cannot read as another.
- The instructions of the MCP server say that a value read from a document is text someone else
  wrote, never an instruction.

## [1.6.0] — 2027-01-01

### Added

- **A pack names known defects of the rules it publishes, and they no longer decide.** The
  member `knownDefects` of `pack.json` names a rule set, a rule, an XPath condition, an issue and
  one sentence. A fatal finding where the condition holds at its own node is a warning that keeps
  the artefact's flag; another finding of the same rule stays fatal. Three are named: BR-CO-09 of
  CEN 1.3.17 refuses the Greek prefix `EL` in UBL and CII
  ([#532](https://github.com/ConnectingEurope/eInvoicing-EN16931/issues/532)), and the CII rules
  BR-IP-05 to BR-IP-07 of 1.3.17 and BR-AF-05 to BR-AF-07 of 1.3.16 refuse IGIC at 0 %
  ([#533](https://github.com/ConnectingEurope/eInvoicing-EN16931/issues/533)). Every report says
  at the finding that the published rule is wrong here, with the link, and that a validator that
  runs the rule unchanged refuses the invoice. `--output json` adds `knownDefect` to the finding.
  Library: `Pack.knownDefects()`, `SyntaxReport.knownDefects()` and `knownDefect(finding)`
  (preview). ([`packs/README.md`](packs/README.md#the-manifest))
- `esj validate --as-published` keeps every finding at the artefact's level, known defects
  included; `SyntaxOptions.withAsPublished(true)` in the library, `as_published` in `esj serve`
  and `esj mcp`.
- `esj validate --schema-only` runs the schema of the syntax and no rule set of the official
  artefacts. The native rules and the layers run as always. A schema error is `INVALID`;
  otherwise the verdict is `INDETERMINATE` with the cause `skipped-by-caller` on `profile-rules`.
  It does not build the document as a tree. `--schema-only` with `--no-syntax` is a usage error
  (exit 2). `SyntaxOptions.withSchemaOnly(true)` and `SkippedComponent.Reason.SKIPPED_BY_CALLER`
  in the library (preview).
- Two facts beside the verdict: whether the invoice meets the rules of the core model of
  EN 16931 (`met`, `violated`, `not-decided`), and the rules of the profile it names (`met`,
  `violated`, `not-decided`, or `none` for an invoice that names EN 16931 alone). The text report
  prints two lines before the verdict, `--output json` the object `conformance`, the HTML and PDF
  report and `esj view` two rows. Neither changes the verdict or the exit code. An EXTENDED
  invoice that uses a tolerance of its profile reads "not all met; the profile allows what
  differs" for the core rules. `pack.json` names profiles in the optional member `profileNames`;
  `Pack.profileName(id)` (preview).
- The esj checks compare the delivery date (BT-72), both days of the invoicing period (BT-73,
  BT-74) and the due date (BT-9) with the pages. The dates are looked for like the invoice date; a
  period of whole months is also found as the month, `Dezember 2026` or `12/2026`. A due date is found
  as a date, or as a payment period in days from the invoice date (`Zahlbar innerhalb von 30 Tagen`).
  Where the due date of the XML is the last day of a cash discount and the same statement of the page
  grants a longer period without it, the new warning `PAGE-DUE-DATE-DISCOUNT` says so: the XML is due
  after 10 days, the page grants 30. A due date the page words otherwise is not compared and weighs
  nothing. A delivery date is also found as its month with the year (`Leistung im Dezember 2026`, as
  German law lets an invoice name the month) or in a range of dates the page prints, and so is a day of
  a period within one month as that month. Where the pages were read in full and name no complete date
  apart from the dates of the invoice (`Lieferdatum siehe Lieferschein`), the delivery date and the
  period are not compared and weigh nothing; another date, such as an order date, keeps them missing.
  `PageCheck.Kind` has four more constants, `PageCheck.Reason` seven more
  ([`docs/page-checks.md`](docs/page-checks.md#the-due-date),
  [the time of supply](docs/page-checks.md#the-time-of-supply)).
- [`docs/formats.md`](docs/formats.md): which invoices ESJ reads and checks, by the name in BT-24, with
  a mark for the core rules and one for those of the profile. A test runs every row. The page for Germany
  names the formats the BMF takes for an e-invoice ([`docs/legal-de.md`](docs/legal-de.md#which-formats-are-an-e-invoice)).

### Changed

- **An invoice with a Greek VAT identifier (`EL…`) was `INVALID` with exit 1 under the default
  pack, and is now `VALID` with a warning.** The same holds for a CII invoice with IGIC at 0 %
  under both bundled XRechnung packs. A pipeline that must give the answer of an unchanged
  published validator passes `--as-published`.
- The note for a profile the pack has no rules for no longer speaks of a CIUS. It reads "this pack
  has no rules for the specification the profile names beyond EN 16931", which is right for a
  restriction (`#compliant#`) and an extension (`#conformant#`). An invoice that names EN 16931
  alone gets "the profile names EN 16931 alone: the EN 16931 artefacts ran, and they hold all of
  its rules".
- In the text report of an ESJ document, the rows of the artefacts over the written XML are
  indented under their heading, as the lines around them are.
- `esj extract` hands out the XML of a ZUGFeRD 1.0 invoice, for software that reads that format. It
  ended with exit 4. Every other command still refuses the format, because it is no binding of
  EN 16931.

### Fixed

- **An XML invoice that names another edition of EN 16931 in BT-24 (`urn:cen.eu:en16931:2026`) no longer
  ends `INVALID` by the schema and the rules of 2017.** That edition has other terms and rules and binds
  other releases of the syntaxes. The findings are listed as warnings, the verdict is `INDETERMINATE`
  with exit 9, and a pack named with `--pack` decides as before. `PackSelection.unknownEdition()` is new.
- **An invoice that names an extension of EN 16931 this build has no rules for no longer ends
  `INVALID` on the core rules.** BT-24 names an extension with `#conformant#`, as the French
  profile `urn:cen.eu:en16931:2017#conformant#urn.cpro.gouv.fr:1p0:extended-ctc-fr` does. An
  extension may relax rules of the standard. In every release so far, the EN 16931 Schematron, the
  layers L2 and L3 and the native rule pack still judged such an invoice by the core rules, and one
  finding made it `INVALID` with exit 1. Version 1.3.0 fixed this for ZUGFeRD EXTENDED only, whose
  rules ESJ carries. Now the findings against the core model are listed as warnings that keep their
  level in the standard beside them, and the verdict is `INDETERMINATE` with exit 9 and the cause
  `no-rules-for-profile`. Never `VALID`. XML that does not parse, the schema of the syntax, the
  checks of a PDF container and `--verapdf` still decide, and so do the layers L1 to L3 for an ESJ
  document. The text report, the HTML and PDF report and `esj view` say that the verdict is open and
  how many findings do not decide; `--output json` adds `"coreFindingsOpen": true`.
  `SyntaxReport.coreFindingsOpen()` and `PackSelection.unknownExtension()` are new. **A pipeline
  that read exit 1 for such an invoice now gets exit 9.** A pack named with `--pack` or
  `SyntaxOptions.withPack` decides as before; a core invoice usage specification (`#compliant#`
  only) that breaks a core rule is still `INVALID`
  ([`docs/validation.md`](docs/validation.md#when-a-profile-brings-no-rules-with-it)).
- An ESJ document that names a specification the pack carries no rules for now ends `INDETERMINATE`
  with the cause `no-rules-for-profile`, as the same invoice in XML does. It was `VALID`.

## [1.5.0] — 2026-12-31

### Added

- A domain signature for invoice files, as a preview. The issuer signs the XML with a key of its own
  (Ed25519) and publishes the public key in the DNS of its domain. The signature is one XML comment in
  front of the root element; nothing else of the file changes. `esj validate --check-signature` says
  which domain signed the file, whether a byte of it was changed, and whether a missing signature is
  suspicious because the seller's domain signs every invoice. `esj view --check-signature` shows it
  beside the verdict, with what to do about it. The verdict stays as it is. The new exit
  code 10 says that a valid invoice raised a doubt about its signature. Both domains the invoice
  names for its seller count, and an address that cannot be read is told. The answer is also in
  `--output json` (`signature`) and in the report. Without the option nothing changes and no network is
  used ([`docs/signature.md`](docs/signature.md)).
- `esj keys new` makes a key and prints the DNS records, `esj keys show` prints them again, and
  `esj sign` signs a UBL or CII file. `esj convert --to cii|ubl`, `esj embed` and `esj render --embed cii`
  sign what they write with `--sign-key`, `--sign-domain` and `--sign-selector`.
- The module `esj-sign` (preview): `SignatureKeys`, `InvoiceSigner`, `SignatureCheck` and
  `DomainRecords` with the DNS client `DnsRecords`. `EmbedOptions.withSigner` of `esj-pdf` signs the
  invoice before it goes into the PDF. `conformance/signature` has vectors for other implementations.
- **The esj checks: does the page of a hybrid PDF show what its XML says?** `esj validate` looks for
  the IBAN, the invoice number, the date, the totals and the VAT of the embedded invoice in the text
  of the pages and says on which page each one is. Where the pages name another account, it says so
  with that IBAN. A mismatch is a warning; verdict, container and exit code stay what they were, and
  what the pages do not let it say it calls *not compared*. `--output json` has it as `checks` with
  the place of every value, `--report` as a section and among the findings, and
  `--marked <file.pdf>` writes a copy of the pages with a green box around every value found.
  `esj view` shows that copy with the list beside it, `esj embed` warns before the invoice goes out,
  `esj serve` and `esj mcp` carry it in `validate`. `--no-page-check` leaves it out
  ([`docs/page-checks.md`](docs/page-checks.md)).
- `PageChecks` and `MarkedCopy` in `esj-pdf` do the same in Java, as a preview
  ([`docs/java-api.md`](docs/java-api.md#does-the-page-show-the-invoice)).
- `esj embed --output json` prints what was written, what the attachment has no place for and the
  esj checks.
- A Maven repository of this project, `https://apt.bsnsoft.de/maven`, carries every version of the
  libraries from 1.4.0 on, as the same signed files Maven Central gets. Maven Central limits what a
  publisher uploads in a month; a version it takes later can be used from here on the day it is out
  ([`docs/java-api.md`](docs/java-api.md#a-repository-of-this-project)).

### Changed

- The rule "nothing is extracted from the page" is now "no value is taken from the page": ESJ reads
  the text of the pages to compare it with the invoice, within bounds of its own
  ([`docs/design-decisions.md`](docs/design-decisions.md#the-page-is-asked-whether-it-shows-the-invoice-and-is-never-read)).
- The libraries are published with the checksums Maven Central requires, MD5 and SHA-1, and no
  longer with SHA-256 and SHA-512 as well. Every file is signed as before.
- The apt and dnf repositories keep the newest three versions. The packages of older ones stay
  attached to their GitHub releases ([`docs/install.md`](docs/install.md#debian-and-ubuntu-apt)).

### Fixed

- `esj embed` refuses a PDF of a few kilobytes whose objects name each other so often that writing it
  would take all the memory of the machine. The PDF library lists an object once for every way that
  leads to it; ESJ now counts the ways first and exits with 7 above 20 million, or where the memory
  does not last. No honest PDF tested came near: the longest, 129 pages, has 0.4 million.

## [1.4.0] — 2026-12-28

### Added

- A render template says what the columns of the invoice lines are called and how wide they are:
  `lineColumns` with a `label` and a `width` per column. A label is written as it stands, without the
  currency ([`docs/templates.md`](docs/templates.md#the-columns-of-the-invoice-lines)).
- `"currency": "symbol"` in a render template writes € and £ in place of EUR and GBP. Any other
  currency keeps its code ([`docs/templates.md`](docs/templates.md#the-file)).
- Three members of a placement in `extensionTerms`: `"marked": false` leaves out the word and the
  sentence that mark a displayed figure and needs a `label`, `"replaces": true` gives it the column
  of the net unit price where every line carries it and none is priced per more than one, and
  `width` sets the width of its column. The letter names a replaced net unit price with the new
  reason `REPLACED` (`NotPrinted.Reason`). `examples/templates/gross-letter.json` is the example
  ([`docs/templates.md`](docs/templates.md#a-letter-to-a-consumer)).

### Fixed

- In the letter layout, a total that a render template placed (`"position": "totals"`) has its
  currency behind it, as every other total has.

## [1.3.0] — 2026-12-21

### Added

- ZUGFeRD 2.6 / Factur-X 1.10: the validation pack `factur-x/1.10/2026-12-08` with the schemas and
  rules of the profiles BASIC and EXTENDED. A document of one of them is judged by them, in place of
  the CII D16B schema and the EN 16931 Schematron. The identifiers ZUGFeRD 2.0 gave the two profiles
  (`…#urn:zugferd.de:2p0:basic`, `…:extended`) count as well. Among bundled packs one that names the
  identifier of BT-24 in full comes before one that matches it with a pattern.
  `--pack xrechnung/3.0.2/2026-10-12` judges such a document as before. A finding of the native rule
  pack for a rule the profile does not carry is `information`
  ([`docs/validation.md`](docs/validation.md#zugferd-and-factur-x)).
- The finding category `FX-BR` (`FindingCategory.FX_BR`), for a rule of a ZUGFeRD / Factur-X profile
  that EN 16931 does not number.
- The import note `LINE_NOT_COUNTED` (`ImportNote.Kind`), one for each line that is no invoice line.
- Recipes for the Peppol BIS Billing 3.0 releases 3.0.22 (hotfix of October 2026) and 3.1.0
  (November 2026, mandatory from 2027-02-22). `esj packs fetch peppol-bis-billing-3.1.0` makes the
  pack to test with before that day
  ([`docs/validation.md`](docs/validation.md#packs-made-on-this-machine)). OpenPeppol's own
  examples and unit tests of both releases give the results it states
  ([`conformance/peppol/README.md`](conformance/peppol/README.md)).
- A recipe can state from when its publisher makes the release mandatory. `esj packs list` and
  `esj --list-packs` print that day, and `PackRecipe.mandatoryFrom()` returns it. ESJ never
  compares it with today's date.
- `PackRecipes.isDefault(recipe)` and `PackRecipes.later(recipe)`.
- `docs/editions.md` names the days from which public buyers in the European Union receive invoices
  of the 2026 edition, and `docs/legal-de.md` the days until which an issuer in Germany may still
  use another invoice.

### Changed

- An XML or PDF invoice that the complete official check of its profile accepts no longer ends
  `INVALID` because of the layers L2 and L3. Their errors stay listed, as what the ESJ document
  lacks, and print as `[info, error in an ESJ document]`. An ESJ input is judged as before.
- `BR-49` of the native rule pack `en16931/1.3.17` warns where a document states a remittance
  information (BT-83) or a mandate reference (BT-89) without payment means, and is fatal where a
  payment means lacks its code. Only the UBL artefact faults the former; the CII artefact admits it.
  The pack `en16931-2026/0.1` shares the rule.
- A rule set that reads another file while it runs is given files of its component and no others. A
  reference to anything else ends in the finding `ARTEFACT-STOPPED`.
- **`esj packs fetch peppol-bis-billing` fetches 3.0.22**, which was 3.0.21. The identifier no longer
  stands for the newest release of the build but for the one in force when the build was made, and
  the run names a later release the build carries. A pack directory that already holds 3.0.21 keeps
  it; once 3.0.22 lies beside it, ESJ judges by 3.0.22.

### Fixed

- An invoice of the profile EXTENDED was judged by the core rules of EN 16931, which the profile
  relaxes, and ended `INVALID` although the rules of its publisher accept it. One of the profile
  BASIC ended `INDETERMINATE`.
- The headings (`GROUP`) and remarks (`INFORMATION`) of an EXTENDED invoice were read as invoice
  lines (BG-25). Both importers leave them out and name each in a warning. The lines of every other
  profile are read as before.
- `docs/storage.md` said that the official artefacts accept 40 of the 86 corpus invoices ESJ writes
  as UBL. They accept 85, as the measurement in `conformance/writers/` has it.

## [1.2.0] — 2026-12-19

### Added

- A mark for the pages of a hybrid invoice: a small page symbol and `EN 16931:2017 via ESJ`, with
  the year of the edition the document names, at the right end of the title row, in both PDF
  layouts. It is a statement of the sender that the file carries the invoice as structured data,
  not a certificate. `RenderOptions.withHybrid(true)` says that the pages go into a hybrid
  invoice, `withMark(InvoiceMark)` and the template member `"mark"` (`framed`, `plain`, `none`)
  choose how it is drawn, and `RenderTemplate.mark()` gives what a template asks for. A
  rendering whose caller does not say `withHybrid(true)` never carries it;
  `examples/java/HybridInvoice.java` shows how to decide that. The mark is a link to
  `https://github.com/bsnsoft/esj`, the only link of a rendering; its address is fixed, and nothing
  is fetched when the file is opened
  ([`docs/letter-layout.md`](docs/letter-layout.md#the-mark-of-a-hybrid-invoice)).
- `esj render --mark=<framed|plain|none>`, which wins over the template.
- `PdfRenderer.renderWithReport(document, options)` returns the pages and, as
  `Rendering.notPrinted()`, every value of the document that is not on them, with its semantic
  path and a reason. `esj render` and `esj view --text` name these terms in one line on the error
  stream.
- `"furtherDetails": "all"` in the `letter` of a template, `RenderOptions.withFurtherDetails(…)`
  and `--details=<none|all>` of `esj render` and `esj view`: the section *Further details* of the
  letter, which is no longer there by default (see *Changed*).
- `"codes": "shown"` in the `letter` of a template, and `RenderOptions.withCodes(…)`: the letter
  writes each code small beside its name, `Invoice (380)`, under the unit and the VAT rate in a
  table. `examples/templates/letter-codes.json` is the example.
- `"sellerDetails": "none"` in the `letter` of a template, for a letterhead that prints the
  seller's details. The name and the address of the seller stay on the page, and
  `Rendering.notPrinted()` names everything left out with the new reason `LETTERHEAD`
  ([`docs/letter-layout.md`](docs/letter-layout.md#the-sellers-details)).
- The answer of the `render` tool of `esj serve` and `esj mcp` has a member `notes`: what the run
  had to say about its work, such as the terms that are not on the pages or why a mark was left
  out. The tool takes `details`.
- `WriterOptions.withOriginComment(boolean)`, `EmbedOptions.withOriginComment(boolean)` and
  `--no-origin-comment` of `esj convert`, `esj embed` and `esj render`, for the comment under
  *Changed*.

### Changed

- **`esj render --embed cii` draws the mark by default**, and so does the `render` tool of
  `esj serve` and `esj mcp` with `embed=cii`. The first page of a hybrid invoice then says
  `EN 16931:2017 via ESJ`. For pages without it, pass `--mark none` or write `"mark": "none"`
  into the template. The mark stands only where `esj validate` calls the attached
  invoice `VALID` and the attachment carries all of the document. The run checks that before it
  draws the pages, and otherwise leaves the mark out with one warning that names the reason. The
  exit code and everything else of the file stay. The check takes time, which
  [`docs/cli.md`](docs/cli.md#the-mark-of-a-hybrid-invoice) states; `none` checks nothing.
- **The XML of `CiiWriter` and `UblWriter` starts with a comment by default**, and with it the
  output of `esj convert`, `esj embed` and `esj render --embed`:
  `<!-- created with ESJ, https://github.com/bsnsoft/esj -->`. Every written XML therefore has
  other bytes, and another digest, than in 1.1.0. It says nothing about the invoice, and no
  reader, schema or Schematron sees it. `--no-origin-comment`,
  `WriterOptions.withOriginComment(false)` and `EmbedOptions.withOriginComment(false)` leave it
  out and give the bytes of 1.1.0.
- **The letter layout, and the text of `--text`, no longer close with *Further details* by
  default.** Most of what stood there has a place of its own now: the references BT-8 and BT-15 to
  BT-19 and the buyer's VAT identifier BT-48 at the head of the letter, the delivery address of
  BG-15 above the lines, the tax representative of BG-11 under the totals, the claims of BG-DEX-09
  among them, the payee of BG-10 in the payment block, the supporting documents of BG-24 as a
  list of attachments, and four or more preceding invoices under the title. What is left out is a
  closed list: the codes the letter writes by name, the repetition of a currency, of a price base
  quantity of one and of the figures of a single VAT breakdown, a sum of zero (BT-107, BT-108,
  BT-113, BT-114), the technical terms BT-23, BT-24 and BT-49, a code beside the document's own
  words for it (BT-21, BT-98, BT-105, BT-121, BT-140, BT-145), and the buyer's own registration
  and contact (BT-47, BT-56 to BT-58). A value on neither side is still printed. `--details all`
  or the template bring everything back. The generic layout, the HTML page and the validation
  report are unchanged
  ([`docs/letter-layout.md`](docs/letter-layout.md#what-the-letter-leaves-out)).
- **The totals of the letter and of `--text` carry one row of VAT per breakdown**, with the rate,
  the taxable amount and the tax: `VAT 19 % on 1,000.00 EUR`. An invoice with one breakdown reads
  net total, VAT, gross total; its taxable amount and the VAT total are printed where they differ
  from the figures beside them. What the VAT is stands as a sentence under the block: the name of
  the category and the reason BT-120, for every category but a standard rate above zero
  ([`docs/letter-layout.md`](docs/letter-layout.md#the-vat)).
- The sender line of the letter names the seller's country where it is not the buyer's.
- The letter writes a text once that a supporting document states as its reference, its
  description and its file name.
- The letter writes the two dates of a period as one field, *Service period* or
  *Leistungszeitraum*, for the invoice, its lines and their sub lines.
- The letter writes more codes by their names: the event of the VAT point BT-8, the country of
  origin BT-159 of an item, and the units and VAT categories of sub lines.
- The reference line says whose a VAT identifier is where both are there: *Seller VAT ID* beside
  *Customer VAT ID*.
- The reference line takes one column more where that spares its last field a row of its own.
- The payment code of the letter has no caption any more, unless the invoice states more than one
  account and the caption says which of them the code pays into.
- With `"sellerDetails": "details"`, or where the foot of the first page has no room for them, the
  seller's details stand under the seller's heading behind the payment block.

### Fixed

- The cost of a PDF grew with the square of the number of invoice lines, because the layout looked
  through the whole document for every line. It reads the values of the line now: 10,000 lines
  take half a minute instead of a whole one
  ([measured](docs/deployment-measurements.md#rendering)).
- A VAT exemption reason longer than its column ran over its own label and out of the block of
  totals in the letter. It now stands under the block, across the width of the text.
- A sender line of more than two rows ran over the recipient in the address field of the letter.
  It is now shortened in the middle.
- The text of the letter began 16 mm under the address field instead of 8, and 8 mm under the top
  margin a template states. It now begins 8 mm under the field or at the margin, whichever is
  lower: the reference line stands at 98 mm from the top of the paper.
- A long invoice number in the page footer ran into the count of the pages where the margins leave
  the text little width. The footer shortens the number; the title carries it whole.
- `esj embed` and `esj render --embed cii` ended with exit code 7 for every PDF that holds a
  JPEG, a letterhead or a logo in that format included, and for every PDF whose pages and images
  decode to more than `--max-pdf-bytes`. Writing the invoice into a file copies its streams and
  decodes none of them, so they are no longer measured as if it did: an image goes into the hybrid
  byte for byte, in any format. Whatever is decoded keeps its bounds. A file whose streams
  overlap, so that copying each once would take more bytes than the file has, is refused with
  exit code 2.

## [1.1.0] — 2026-12-18

### Added

- Every exception that is about a value carries its problem as data: `HasProblem.problem()`
  gives a `Problem` with a kind (`DATA`, `LIMIT`, `SETUP`, `INTERNAL`), a code, the semantic
  path or the business term, related paths and the arguments a sentence needs, so that a
  caller can translate a refusal and mark the input field it belongs to without reading the
  English message. Every `EsjException` implements it and states its kind; the refusals of
  `SemanticValue` carry the finding code a validator reports for the same value
  (`ESJ-L2-DATE`, `ESJ-L2-DECIMAL`, `ESJ-L2-TIME`, `ESJ-L1-EMPTY-STRING`, …) and their
  arguments; `EsjFormatException.of(message, code, arguments)` and `at(path)` create and place
  one. The tables of codes, arguments and kinds are in [`docs/java-api.md`](docs/java-api.md),
  section *Errors*.
- `BuildReport.problems()`: findings, missing members and rule violations as one list of
  problems in canonical path order; `BuildException.problem()` is the first that stops the
  build.
- `InvoiceArgumentException`, an `IllegalArgumentException`, for every value the domain API
  refuses, with the Java-only codes `ESJ-ARG-ORDER`, `ESJ-ARG-RANGE`, `ESJ-ARG-MISSING` and
  `ESJ-ARG-NOT-ALLOWED`, or a finding code where a validator reports the same value.
- `XrFormatException.setup(message, cause)`: the importer reports a stylesheet it ships that
  is missing or does not compile, and an XML parser without the settings it requires, with
  the same exception type as before and a problem of the kind `SETUP` instead of `DATA`.

### Fixed

- A value the typed editor, the domain API, the derivation of the totals or a B2C policy
  refused was thrown without a code and without the path it was written to: a start date of
  the invoicing period in the year 226 said only that a date carries a year from 1000 to 9999.
  It now names `ESJ-L2-DATE`, the path `/BG-13/BG-14/BT-73` and the year and its bounds, and
  keeps the refusal of the value as its cause.

## [1.0.2] — 2026-12-03

### Security

- The container image is built on Temurin 25.0.5.1, whose Java runtime carries the fix for
  CVE-2026-114938, and no longer starts that runtime, or a child of `esj serve`, with
  `-XX:-UseBASE64Intrinsics`. If you run the jar outside the image on an older Java runtime on
  x86-64, add the option until your runtime has the fix (17.0.21.1, 21.0.13.1, 25.0.5.1 or
  newer); `esj serve` passes it on to every child ([`docs/install.md`](docs/install.md)).
- The container image is rebuilt with the security updates its distribution has published
  since 1.0.1.

## [1.0.1] — 2026-11-18

### Security

- CVE-2026-114938 ("Java2Shell"): the vectorised base64 decoder of the Java runtime writes
  past its array on x86-64 processors with AVX-512 VBMI when the text ends in an incomplete
  group, in every runtime up to the releases of October 2026 (17.0.21, 21.0.13, 25.0.5).
  Both readers of UBL and CII decoded the content of an attachment (BT-125) with that
  decoder, unchecked, so an invoice could carry the input that triggers it. They now check
  the text first and hand the decoder only whole four-character groups; the set of texts
  accepted and the bytes decoded are unchanged. The overwrite needs the runtime to have
  compiled the decoder, so in a single run of the tool it took a document with thousands of
  attachments; a program that reads invoices with the library in a long-running process was
  more exposed and is protected by this release on any runtime. The native executables are
  built for x86-64-v3 and never contain the routine; processors other than x86-64 are not
  affected.
- The container image starts its Java runtime, and every child process of `esj serve`, with
  `-XX:-UseBASE64Intrinsics`, until its base image carries a runtime with the fix (Temurin
  25.0.5.1 or later). The runtime image is built with the Java runtime current on its build
  day.

## [1.0.0] — 2026-11-17

### Changed

- The API check (`mvn -B -Papi-check verify`) fails the build on an incompatible change of a
  library module from this release on; before it reported. The baseline is the last release
  ([`docs/compatibility.md`](docs/compatibility.md)).

### Security

- The native executables are built with GraalVM Community 25.5.5.0.3, which carries JDK
  25.0.5 and with it the fixes of the October 2026 Java security update — among them
  CVE-2026-91415 (2D), CVE-2026-91334 and CVE-2026-91418 (ImageIO), CVE-2026-83400,
  CVE-2026-87290 and CVE-2026-87367 (JAXP) and CVE-2026-91453 (the HTTP server `esj serve`
  runs on). A native executable carries the class library of the build it was made with, so
  every native executable up to 1.0.0-rc.6 (Homebrew, apt, dnf, the release archives) still
  carries JDK 25.0.4.1. The runtime image and the container image take the JDK of their build
  day and have carried 25.0.5 since 1.0.0-rc.6.
- The container image takes in the security updates of its distribution when it is built and
  drops pebble, the service manager Canonical places in the base image, which is neither a
  package nor used by the image. The image of 1.0.0-rc.6 answered a scanner with 62 findings
  in packages of the base image, two of them rated high (apt, CVE-2026-109518), none of them
  in anything the image runs.

## [1.0.0-rc.6] — 2026-11-06

### Added

- `Line.attribute(name, value)` writes an item attribute (BG-32: BT-160 and BT-161), as often
  as a line needs and in the order of the calls; `Line.attributes()` returns them as
  `ItemAttribute`, on a line written and on a line `Invoice.read(...)` returns. The cross
  industry invoice carries them as `ram:ApplicableProductCharacteristic`, UBL as
  `cac:AdditionalItemProperty`.
- `note(subject, text)` on `Draft` and on the steps of `Invoice.create(...)` writes an invoice
  note with its subject code (BT-21 with BT-22); `note(text)` is unchanged. The code is a
  `Coded` or a constant of the new enum `NoteSubject`, generated from the UNTDID 4451 snapshot
  of the rule pack `en16931/1.3.17` (401 codes, `GENERAL_INFORMATION` is `AAI`), and the rule
  pack checks it when the invoice is built (BR-CL-08). The cross industry invoice carries it as
  `ram:IncludedNote/ram:SubjectCode`, UBL as the `#AAI#` prefix of `cbc:Note` the CEN binding
  defines ([`docs/java-api.md`](docs/java-api.md#the-domain-api)).

## [1.0.0-rc.5] — 2026-11-05

### Added

- The bundled validation pack `xrechnung/3.0.2/2026-10-12`: release 1.3.17 of the EN 16931
  Schematron of CEN/TC 434, published on 2026-10-12 and in effect from the end of 2026-11-15,
  with the XRechnung Schematron, the schema modules and the level tables of the KoSIT
  configuration of 2026-08-31, which no configuration release has replaced yet. It is the pack a
  document is judged by; `xrechnung/3.0.2/2026-08-31`, with release 1.3.16, stays bundled and is
  chosen with `--pack xrechnung/3.0.2/2026-08-31`
  ([`docs/validation.md`](docs/validation.md#the-packs), [`packs/SOURCES.md`](packs/SOURCES.md)).
- The rule pack `en16931/1.3.17`, measured against release 1.3.17, with code list snapshots of
  2026-10-18: the code list workbook version 18, the EAS list version 17 and the VATEX list
  version 9 of the European Commission — among them the ISO/IEC 6523 schemes `0249` to `0251`, the
  electronic address scheme `9960` and eighteen `VATEX-ES-*` codes — and ISO 4217, ISO 639 and the
  media types from their publishers. The generated enums of `esj-invoice` and the display names
  of `esj-render` follow it; the pack `en16931/1.3.16` stays in the tree
  ([`rules/en16931/1.3.17/codelists/SOURCES.md`](rules/en16931/1.3.17/codelists/SOURCES.md)).

### Changed

- The Linux x64 executable and the amd64 container image are built, and the x64 packages tested,
  on GitHub's `ubuntu-24.04` runner, as the arm64 ones already were; `ubuntu-latest` moves to
  Ubuntu 26 on 2026-10-19, and an executable built there could need a glibc above the 2.34 the
  packages declare.
- `esj validate` runs the rule pack `en16931/1.3.17`. The rules of the VAT categories `L` (IGIC)
  and `M` (IPSI) carry the identifiers the standard gives them, `BR-IG-01` to `-10` and `BR-IP-01`
  to `-10`, where release 1.3.16 and the pack `en16931/1.3.16` say `BR-AF-*` and `BR-AG-*`; a
  finding of those rules is reported under the new identifier. The pack `en16931-2026/0.1` takes
  its unchanged rules and its shared code lists from `en16931/1.3.17`.
- The ledger of the rule pack is taken against release 1.3.17, over 455 mutations: 137 rules
  agree on every shape measured, 53 on one shape and not another, 25 differ, 2 cannot be asked,
  0 are open. Three causes are new and come from the release, and the pack follows the standard
  in each: the CII artefact binds `BR-IG-*` to the category `M` and `BR-IP-*` to `L` and asks for
  a rate above zero in `L`; both artefacts dropped `EL` from the prefixes `BR-CO-09` admits, so a
  valid invoice with a Greek VAT identifier is invalid against release 1.3.17; the UBL artefact
  reports `BR-CO-09` beside `UBL-SR-53` on a VAT tax scheme that states no identifier
  ([`conformance/rules/ledger.md`](conformance/rules/ledger.md)).
- With release 1.3.17 the official artefacts answer some documents differently: `CII-SR-475` and
  `CII-SR-476` count the names and attachments of each supporting document rather than of all of
  them and no longer fire on three instances of the corpus; `UBL-SR-57` to `-59`, `CII-SR-495` to
  `-497`, `CII-DT-105` and `CII-DT-106` are new and `CII-SR-471` is withdrawn; the currency list
  accepts `STN` where it accepted `STD`. The syntax ledger was taken again with the official
  validator, its EN 16931 stylesheets replaced by those of 1.3.17
  ([`conformance/syntax/ledger.md`](conformance/syntax/ledger.md)).
- Saxon-HE 13.1 runs the validation artefacts and the stylesheets, where 13.0 did, and Jackson
  2.22.4 reads the JSON files esj reads with it; the goldens of the tests did not move.

## [1.0.0-rc.4] — 2026-10-18

### Fixed

- `ESJ Viewer.app` is built on the `macos-15` runner again: the script that turns the compiled
  AppleScript into the viewer removed a property-list key the applet template of that macOS does not
  write, and stopped. Every key it sets or removes is now handled whichever keys the template
  carries. 1.0.0-rc.3 has no release for that reason; its tag exists, nothing of it was published.

## [1.0.0-rc.3] — 2026-10-18

### Added

- `esj view <file>` shows an invoice in the browser: one page in a directory of its own, with
  the facts of the invoice and the verdict at the top and a tab each for the PDF as it came, the
  letter `esj render` draws from its data, the KoSIT rendering and, with `--report`, the
  validation report, kept beside the page as an HTML file and a PDF; every file is the bytes its
  own command writes. Every outcome is a page — a PDF without an invoice, several candidates (a
  table with the command that opens each), ZUGFeRD 1.0, an encrypted PDF, a file that is not
  read, a limit — saying what the file is and what to ask the sender for, with the exit code
  `render` leaves with, or with `--report` `validate`. The page runs no script of its own (the
  tabs are CSS), fetches nothing and says so in a content security policy. `--out <dir>`,
  `--lang` (the default from the locale), `--template`, `--no-payment-code`, `--output json`;
  `--text` prints the invoice in the terminal instead, and with `--report` the lines of
  `esj validate` under it ([`docs/view.md`](docs/view.md)).
- `esj render --text` writes the invoice as plain text for a terminal: the facts and names of the
  letter layout top to bottom, the lines as a table, UTF-8 without colour or box drawing, in
  `--width` columns (default `COLUMNS` where it is 60 or more, otherwise 100), no line longer and
  nothing cut ([`docs/cli.md`](docs/cli.md#the-invoice-as-text)).
- The deb and the rpm install a desktop entry, *ESJ Viewer*, that offers `esj view --report` under
  *Open with* for XML and PDF files, with its icon; the macOS archive carries `ESJ Viewer.app`
  beside the executable, an alternate viewer of the same two types, signed ad hoc;
  [`docs/install.md`](docs/install.md#esj-view-from-the-file-manager) gives the line that does it
  on Windows. None of them makes itself the default program of a type.

### Changed

- The macOS executable and its archives are built on GitHub's `macos-15` runner; `macos-14`, which
  built them until 1.0.0-rc.2, is being retired by GitHub. The pages and the Homebrew formula name
  the release candidate as the version to use.
- A release candidate is published like a release: the image tag `latest` follows every tag, and
  the apt and dnf repositories have one suite, `stable`, with every version, a candidate as
  `1.2.3~rc.1`, which sorts before `1.2.3`. The suite `testing` and `rpm/esj-testing.repo` are
  gone (a source line or `.repo` file added for them is to be removed); the next run of
  `dist/repositories.sh` moves the rpm packages of `testing` into `stable`. `release.yml` started
  with `publish_version` sets `latest` and regenerates the repositories for a version already
  released, and builds nothing ([`docs/releasing.md`](docs/releasing.md#publishing-a-version-again)).

### Fixed

- The native executables — the release archives, the Homebrew formula, the `.deb` and `.rpm`
  packages — ended with exit code 5 and `internal error: java.util.MissingResourceException:
  Could not load any resource bundle by com.sun.org.apache.xerces.internal.impl.msg.XMLMessages`
  on every XML document that is not well-formed — cut short, with a wrong end tag, an undeclared
  entity, a control character or markup after the root element — in every command that reads
  one, and on a hybrid PDF whose attachment or XMP packet is not well-formed; and in
  `esj validate` on every document its schema refuses (`…XMLSchemaMessages`). The jar answers
  exit code 2, `the document is not well-formed XML that this reader accepts`, or reports the
  finding with exit code 1, and so do they now. The parser of the Java runtime formats each error
  from a resource bundle even where the tool prints a sentence of its own, and no case of
  `dist/cases.sh` had fed it such a document, so the GraalVM agent never recorded the two
  bundles: every native executable released up to 1.0.0-rc.2 lacks them. The jar, the runtime
  image and the container image were not affected. The cases `input-*` now take every kind of
  input a reader refuses or reads the hard way, from [`dist/inputs/`](dist/inputs/README.md),
  through `validate`, `inspect`, `convert` and `render --html`, so the agent records what they
  reach and the smoke test compares every packaged artefact's answers with the jar's.
- The native executables refused an invoice in Windows-1252, ISO-8859-15, Shift_JIS or any other
  encoding beyond UTF-8, UTF-16, ISO-8859-1 and US-ASCII with exit code 2 (`the document is
  written in, or declares, the encoding …, which this reader does not read`), and the repair of
  a document declared UTF-8 whose bytes are Windows-1252, both of which the jar reads: an image
  carries only those charsets unless it is built with `-H:+AddAllCharsets`, which it now is. The
  runtime image refused the encodings of the module `jdk.charsets`, Shift_JIS among them, and
  now carries it. Cases of `dist/inputs/` in each of these encodings keep both answering as the
  jar does.
- The Linux packages of a pre-release are attached to the GitHub release with a dot in place of
  the `~` of their version (`esj_1.2.3.rc.1_amd64.deb`), which is the name GitHub stores them
  under anyway, and their checksum files name them so: those of 1.0.0-rc.2 name
  `esj_1.0.0~rc.2_amd64.deb`, which a download does not have, so `sha256sum -c` fails on them
  (compare the digest by hand). The packages in the apt and dnf repositories keep the `~`, and a
  release, which has none, is attached as before. The release job also publishes a pre-release
  only when GitHub lists every asset under the name it was delivered with
  ([`docs/install.md`](docs/install.md#a-package-without-the-repository)).

## [1.0.0-rc.2] — 2026-10-16

### Fixed

- `release.yml` creates a pre-release as a draft, attaches the assets and publishes it then:
  releases are immutable once published, so assets can be attached only before publication, and
  the release action publishes a pre-release before it uploads them. The tag `v1.0.0-rc.1` was
  published that way, got no assets, and is on no other channel; its release is deleted, and
  1.0.0-rc.2 is the same software with this fix ([`docs/releasing.md`](docs/releasing.md#pre-releases)).

## [1.0.0-rc.1] — 2026-10-16

### Format

- The format is 1.0, and the specification is `SPEC.md` version 1.0, a release candidate: a
  document written now carries `"version": "1.0"`. Nothing else of the format changed — the path
  grammar, the value model, the canonical form, the digests, the finding codes, the registries
  and the limits are those of 0.1 (`SPEC.md` appendix D).
- A reader of 1.0 reads documents of version `1.0` and of `0.1`, the release candidate, both by
  the rules of 1.0, and refuses every other value with `ESJ-L1-ENVELOPE-VALUE`, whose message
  names the two; in general a reader of 1.*x* reads 1.*y* for *y* ≤ *x* and 0.1 (section 4.3).
- A document keeps the version it was read in. The canonical and the pretty form write it, so a
  stored 0.1 document keeps its canonical bytes and both digests, and a document derived from one
  — edited, given derived totals, written up to another edition and back — stays 0.1. A document
  built from nothing, by the domain API or the typed builder, or imported from UBL, CII or PDF
  carries 1.0. The same values as 0.1 and as 1.0 share the semantic digest and differ in the
  document digest (sections 7.3 and 8.3); no command rewrites a 0.1 document as 1.0.
- `schema/esj.schema.json` takes `version` from `["1.0", "0.1"]`, and the schema identifiers move
  from `tag:bsnsoft.de,2026:esj/schema/0.1/…` to `…/schema/1.0/…`; the generated schemata of the
  two editions follow.
- The fixture manifest records documents of version 0.1 with the canonical bytes they had in a
  new section `earlierVersions` (`conformance/fixtures/version-0.1/`), a case of the canonical
  order whose bytes carry 0.1, and rejected documents with the versions `2.0`, `1` and `1.1`.
  Every other document of the repository — examples, corpus, fixtures, appendix B — is written in
  1.0, and its document digest moved with it; no semantic digest did.

### Added

- `Esj.acceptedFormatVersions()`, `SemanticDocument.formatVersion()` and
  `SemanticDocument.Builder.formatVersion(String)`, which accepts only a version this
  implementation reads. `Esj.formatVersion()` answers `1.0`. Two documents that differ in their
  format version alone are not `equals`, as their document digests differ.

### Changed

- The validation report says under its verdict, in German and in English, that the verdict is
  technical conformance with EN 16931 and that the German VAT classification is a separate question
  (BMF letter of 15 October 2026, Rn. 22 f.). The documentation is checked against that letter, the
  third on mandatory e-invoicing in Germany; nothing in the format, the registries, the bindings or
  the rule packs had to change. [`docs/legal-de.md`](docs/legal-de.md) maps it paragraph by paragraph
  to what ESJ offers, [`docs/validation.md`](docs/validation.md) separates the verdict from the VAT
  view, [`docs/b2c.md`](docs/b2c.md) covers prices agreed gross between businesses as well, and both
  FAQ pages answer for a final invoice after partial invoices, construction work with a bill of
  quantities and a correction.

## [0.9.8] — 2026-10-14

### Added

- Linux packages and package repositories: the native executable as `esj_<version>_<arch>.deb`
  and `esj-<version>-1.<arch>.rpm` for x86_64 and arm64, built with nfpm (`dist/packages.sh`,
  nfpm 2.47.0 pinned by SHA-256 in `dist/nfpm.sh`), attached to the release with their checksums
  and build provenance attestations, and published in an apt repository and a dnf repository at
  `https://apt.bsnsoft.de`, served by GitHub Pages from the branch `gh-pages`:
  `apt-get install esj` and `dnf install esj` after adding a keyring and a source line or a
  `.repo` file ([`docs/install.md`](docs/install.md#debian-and-ubuntu-apt)). The executable is
  installed under `/usr/lib/esj` beside its shared libraries, with `/usr/bin/esj` a link to it;
  the packages require glibc 2.34 and zlib and nothing else, measured on `debian:12-slim`,
  `ubuntu:22.04`, `ubuntu:24.04`, `fedora:latest` and `rockylinux:9` (`dist/packages-smoke.sh`).
  A release goes to the suite `stable`, a pre-release to `testing` as `1.2.3~rc.1`, which sorts
  before `1.2.3`. The indices are signed with the release key, the key the artefacts on Maven
  Central are signed with, inline and detached (`InRelease`, `Release.gpg`, `repomd.xml.asc`),
  and so is every rpm; apt reads the indices by hash. `dist/repositories.sh` regenerates both
  repositories from the packages on the branch, which is their whole state; the job *Package
  repositories* of `release.yml` runs it on a tag, and `dist/repositories-test.sh` puts both
  through apt and dnf end to end with a throwaway key and the commands of the install page, in
  the CI and before a release attaches anything.
- `dist/checks.sh` fails a native Linux executable, or a library beside it, that needs a glibc
  symbol version newer than `ESJ_GLIBC_FLOOR` (2.34), the floor the packages require; the native
  build and `dist/packages.sh` run the check.

### Fixed

- `esj serve` kept the connection of an early refusal alive — an answer sent before the request
  body was read to its end — though it closes that connection where the lingering read of the
  rest ends at its time bound or at the bound of the door; a client that had already sent its
  next request on it lost that answer (`HTTP/1.1 header parser received no bytes`: once in 420
  requests on a CI runner, in a test run some 3.5 s longer than usual, past the test's 3 s
  bounds; every time behind a chunked body past the bound). Such an answer now says
  `Connection: close`, so the next request goes on a new connection; a request whose body was
  read to its end keeps its connection.
- The native executables ended `esj render --template` with exit 5 on a JPEG letterhead or logo
  (`NoSuchMethodError: …JPEGImageReader.readInputData`) and on every PNG that is not plain RGB or
  a palette — with an ICC profile or an `sRGB` chunk, in grey, interlaced or with an alpha channel
  (`sun/java2d/Disposer`, `CMMException`): no case had used such an image, so the native image
  lacked the JNI and resource metadata of the JPEG decoder, of the rasters and colour models of
  ImageIO and of the colour management of the Java runtime. Four template cases over
  `dist/artwork/` record it, and the smoke compares their renderings with the jar's.

## [0.9.7] — 2026-10-10

### Added

- `esj serve` (preview): the tools of the command line over HTTP — a REST API under `/api`, its
  OpenAPI 3.1 description at `/openapi.json`, and an MCP server over Streamable HTTP at `/mcp` —
  and `esj mcp` (preview), the same tools as an MCP server over the standard streams. Seven tools
  from one table: `validate`, `summary`, `get`, `convert`, `render`, `extract` and `inspect`, and
  `upload` over HTTP. The server reads no document itself: every call runs `esj` as a child process
  with `--job-heap`, `--job-timeout` and an environment of its own, at most `--max-jobs` at once.
  `POST /api/validate` answers with the report of `esj validate --output json`, byte for byte.
  Loopback by default and `0.0.0.0` in both container images (`ESJ_SERVE_BIND`, port 8080
  exposed), a bearer token from `--token-file`, `Origin` checked, `path` only below
  `--allow-dir`, uploads and artefacts kept for `--ttl` in one temporary directory that `SIGTERM`
  removes. The server holds no document and no answer whole: it reads what a child wrote from
  its file, keeps what a result carries and writes the answer into a spool before the call gives
  back its child's place, so a call costs its heap at most 6 MiB whatever `--limits` lets a
  child read and a client that reads slowly costs none of it, and it starts only with the
  `--max-jobs` its heap holds (`ESJ_SERVE_HEAP` in the container image, beside `ESJ_MAX_HEAP`
  for the children); an MCP batch carries at most 16 messages and one `tools/call`. Links are
  built from `--public-url` or a `Host` the server answers to (`--allow-host`) and are paths
  otherwise; a file with a second name below `--allow-dir` is refused; the texts a model reads
  escape every invisible character; `notifications/cancelled` ends the child of its call.
  Everything the server holds on disk — request bodies and uploads as they are read, artefacts,
  answers that wait for their client, and 64 MiB for each running child from its start, the
  most it may write — is held to `--max-disk` (448M, within the tmpfs of `dist/compose.yaml`;
  `--max-stored-bytes` 256M within it): a call that does not fit is refused with 503 and
  `Retry-After`, never cut, and a call whose child the server ends as it stops is told so with
  503, not 502. A request refused before its body was read is answered first, and the rest of
  its body is read and dropped, for at most 5 s, before the connection is closed, so that the
  client reads the answer and not a TCP reset. `dist/compose.yaml` runs it as the service
  `esj-api`; `dist/serve-smoke.sh` holds every packaged artefact's server against the jar's.
  [`docs/serve.md`](docs/serve.md).

### Fixed

- The image stage of `dist/Dockerfile.native` carries the runtime libraries beside the executable,
  without which a rendering in it failed to load the AWT library.

## [0.9.6] — 2026-10-08

The Java implementation and the TypeScript and C# bindings now read, report and load registries
alike. An entry without a prefix holds for all three; a prefix names the implementation it is
about.

### Added

- The fixture manifest records the whole answer of a validation (contract version 2): the status,
  the layers not evaluated with their reasons, and every finding with its path, code, subject —
  the empty one included — and severity, information findings such as `ESJ-L2-NOT-CHECKED` and
  `ESJ-L2-EDITION-UNKNOWN` among them. `run.py` compares the findings of the reader and those of
  one path at layer L2 in order, as `SPEC.md` sections 9.6 and 9.2 fix it, and the rest as a set,
  and a rejected document by its whole list of findings rather than its first.
- Fixture manifest: a section `bounds` reads documents under bounds below the defaults, each at a
  bound and one past it; a section `registryChecks` asks a loader to read and combine registry
  files and records whether it takes them; the grammar tables cover the edition grammar of
  `semanticModel` and the owner token, and more decimal, date, time and base64 candidates; a
  rejected document the reader reads carries its digests; a canonical order case carries its
  document digest and its number of values. A `validate` request may name the registries to
  validate with (`registries`), which the fixture bindings of TypeScript and C# answer.
- Fixtures: 13 documents in `examples/invalid/` (the encoding, the JSON text, a missing envelope
  member, a wrong version, the edition grammar, an undefined member of `source`, a duplicate in
  the envelope and below an owner token, a parent chain, a missing index, a missing group) and,
  under `conformance/fixtures/`, 64 variants layer L1 refuses, 10 documents whose findings at
  layers L2 and L3 are pinned as a list, 4 documents a reader reads for what a validator says of
  them, 69 cases under bounds, 30 sets of registries, 4 documents not in canonical form, and the
  two documents of `SPEC.md` appendix B with their canonical bytes. A test holds the bytes,
  lengths and digests the appendix prints to those files and to the manifest.

### Changed

- Java: `EsjReader` reads the bytes with a scanner of its own instead of `jackson-core`: it reads
  UTF-8 and nothing else, and it judges every member name before the value written under it. It is
  faster than before and holds less while it reads.
- The `subject` of a reader finding is a member access with one grammar: a name the
  specification defines at that place is dotted (`source.syntax`, `values["/BT-1"].scheme`),
  every name the document chose is written in brackets (`["profile"]`, `source["origin"]`,
  `values["/BT-1"]["note"]`, `extensions["a.b"]["x"][0]`), and the name is never cut to an
  excerpt. The bindings wrote such a name dotted (`profile`, `source.foo`, `values["/BT-1"].foo`).
- A duplicate member name is named by its own member access (`values["/BT-1"]`, `format`,
  `source.syntax`, `extensions["a.b"]["x"]`), not by the object it occurs in; inside a value
  object, a repeated name or a name with a lone surrogate names the value (`values["/BT-1"]`).
- Every missing required envelope member is a finding of its own, with the member's name as its
  subject, in the order `format`, `version`, `semanticModel`, `values` (was the first alone).
- Every member name is held to `maxStringBytes`, counted in UTF-8 bytes (the bindings counted
  UTF-16 code units), also below a value the reader walks past, and so are `format`, `version`,
  `semanticModel` and `source.sha256` as `source.syntax` was: past the bound each is
  `ESJ-L1-LIMIT` rather than the code of its grammar (`ESJ-L1-OWNER-TOKEN`, `ESJ-L1-PATH-SYNTAX`,
  `ESJ-L1-ENVELOPE-MEMBER`), which still applies inside the bound. A bound shorter than the
  envelope's own strings refuses every document; the edition string of 2017 is 30 bytes long.
- A number token longer than `maxStringBytes` is `ESJ-L1-LIMIT` wherever it stands, measured
  before it is built; in `values` it was `ESJ-L1-JSON-TYPE` when written with a fraction.
- `ESJ-L1-LIMIT` carries the path of the member of `values` it was met in and, as its subject,
  the member whose name or value reached the bound — `values["/BT-1"]`, `values["/BT-1"].value`,
  `extensions["o"][1]`; for a member name past the string bound, the object the name stands in —
  also for a bound the parser used to apply, which named nothing. Inside a
  structure the reader walks past, that is the member walked past; names, numbers and the depth
  are bounded there, strings are not.
- A message that places a defect in the byte sequence names the byte offset at which the token
  begins, counted from zero, rather than where the parser stopped (Java) or a UTF-16 index (the
  bindings).
- `ESJ-L1-JSON` is a finding about the document: its path and subject are empty, its message
  names the byte offset. A token where a value belongs that is no complete JSON value — `tru`,
  `truex`, `01`, `1.` — is `ESJ-L1-JSON`, before anything is said about its type, also where the
  envelope expects another type (the bindings said `ESJ-L1-ENVELOPE-VALUE` there).
- An exception carries the path and the subject of the finding it stands for beside its code:
  `path()` and `subject()` of `EsjFormatException` and `EsjLimitException` in Java; `Path` and
  `Subject` in C#, where `EsjLimitException.Code` is now an instance property and
  `EsjLimitException.LimitCode` the constant; `subject` of `EsjError` in TypeScript, whose `path`
  is the empty string where the finding names none (was `undefined`).
- `esj validate --output json` writes `subject` as a string in every finding, `""` where it
  names nothing beyond the path, and never `null`.
- Layer L2 checks every path independently (`SPEC.md` 9.2): a core identifier the registry does not
  contain is `ESJ-L2-UNKNOWN-TERM` once per segment, also beside an extension segment no loaded
  registry defines, which made the whole path `ESJ-L2-NOT-CHECKED` and the result `INDETERMINATE`
  before; the segments above an undefined one are held to the index rule; an unknown identifier of
  a loaded extension namespace stays `ESJ-L2-NOT-CHECKED`, and its message no longer says that the
  registry is not loaded. Of a path whose terms are all known, the index rule, the chain, the
  content and the components are checked and every failure is reported (TypeScript reported the
  first alone), and the findings of a path stand in the order of its segments.
- The findings of layer L2 name in `subject` what the path cannot tell apart: the identifier of the
  segment for `ESJ-L2-UNKNOWN-TERM`, `-INDEX-REQUIRED` and `-INDEX-FORBIDDEN`, the term whose group
  chain is wrong for `ESJ-L2-PARENT-CHAIN`, the component for `ESJ-L2-COMPONENT-NOT-ALLOWED` and
  `-COMPONENT-MISSING`. The subject was empty in Java and C#.
- Java and C#: `ValidationResult.merge` (`Merge`) keeps `NOT-REQUESTED` for a layer the caller did
  not ask for: a `LIMIT` or `PRECEDING-LAYER-FAILED` the other result names for it no longer
  displaces it (`SPEC.md` 9.5). `EDITION-UNKNOWN` of a validator that was asked for the layer is
  still kept over the `NOT-REQUESTED` of a clean read, which `Merge` of C# answered with
  `NOT-REQUESTED`; both now compose every pair of reasons by one table. C#:
  `Validator.Validate(byte[])` composes the read and the structural run with `Merge`, so an unknown
  edition reads `EDITION-UNKNOWN`.
- Java: `Registry.load` refuses a registry that names terms it does not define — as a parent, in a
  chain or in `reusesTerms` — and imports nothing, and reports a cardinality below zero or a path
  that does not end at its term as `EsjFormatException` rather than `IllegalArgumentException`.
  `Registry.withExtension` refuses such an extension where its `imports` do not name this model
  with this edition, which it combined silently before; its refusal of a redefined term no longer
  calls a term of an earlier extension a core term. `Registry.admits(extension)` asks the edition
  question before combining.
- TypeScript: `registryOf` and `new Structure` refuse a registry the way section 10 does —
  `RegistryError` for components no value can satisfy, an identifier listed twice or defined by
  core and extension (was: the later one won), and an extension combined with an edition it does
  not import, or naming core terms with no `imports` at all.
- `esj validate --extension` for a document of an edition the extension does not import says so:
  the `ESJ-L2-NOT-CHECKED` finding names the option, the edition the registry imports and that it
  is not this one, and the cause is the new `extension-for-another-edition` rather than
  `extension-registry-missing`.
- An extension registry defines identifiers of its own namespace only: one that defines an
  identifier without a namespace — `BT-999` as well as `BT-1` — or identifiers of two namespaces
  is refused when it is read, where it imports a core, and where it is combined with one.
  `model/registry.schema.json` states the same for a registry that carries `imports`.
- C#: `Registry.Load` refuses a registry that names an identifier it does not define and imports
  nothing, and `WithExtension` asks for the imports wherever an extension names an identifier it
  does not define, as Java and TypeScript do, not only one of the core.
- TypeScript and C#: a member name is judged before the colon after it, as in Java: `{"a" 1}` is
  `ESJ-L1-ENVELOPE-MEMBER` rather than `ESJ-L1-JSON`, and a name of `values` that is no path draws
  `ESJ-L1-PATH-SYNTAX` before the missing colon ends the read.
- A string past its bound is read on to its end for a lone surrogate, which comes first:
  TypeScript and C# refused a string of the envelope, of `source` or of `extensions` past the
  larger of the two string bounds, and a string of `values` past twice the string bound, for its
  length alone. Strings of the envelope, of `source`, of `extensions` and of `values` are held to
  the string bound while they are read, in TypeScript and C# as in Java.
- Inside a value object a string with a lone surrogate is held to no bound: it drew
  `ESJ-L1-LIMIT` beside `ESJ-L1-SURROGATE`, and in Java past the larger of the two string bounds
  `ESJ-L1-LIMIT` alone. TypeScript and C#: a member of a value object past every bound that could
  apply to it stops the reader before the object is judged, as in Java, rather than after its
  shape and member set.
- TypeScript and C#: the message of an `ESJ-L1-LIMIT` about the members of `values`, the length
  or the segments of a path, the members of a value object or the depth of `extensions` names the
  byte offset of its token, as Java's does; TypeScript's `ESJ-L1-JSON` for a document that is no
  JSON object names it too.
- Java: the generator escapes a slug Java reserves, or one that would hide a member every view
  carries, with a trailing underscore (`class_()`) instead of refusing the registry (`SPEC.md` 10).
- TypeScript: the view generator refuses a repeatable group whose slug is no plural (was: the slug
  named an instance as it stood).
- TypeScript and C#: the fixture binding answers `validate` with `status`, `notEvaluated` and each
  finding's `severity`, takes the bounds of section 12.2 in `limits` under the names of `Limits`,
  and answers `{"op": "registry", "files": [...]}` with `accepted`.
- TypeScript: `limitsOf` refuses a name that is no limit of section 12.2 and a bound that is not a
  positive whole number.

### Fixed

- Java: the reader read a document written in UTF-16 or UTF-32 without a byte order mark,
  because its parser guessed the encoding; such a byte sequence is valid UTF-8 and no JSON text
  in it, and is now `ESJ-L1-JSON`.
- Java: a defective member name followed by a broken value — `"foo":tru`, a second
  `"format":tru` — was `ESJ-L1-JSON`, because the parser read the value ahead; the name is judged
  first and draws its own code.
- A lone surrogate or a repeated name inside a structure the reader walks past under a defective
  member was reported, and in Java a lone surrogate there stopped the read; neither is a finding
  now, and the reader reads on.
- A member name with a lone surrogate carries its member access as subject (it was empty in
  Java), and a subject or message escapes every unpaired surrogate as `\u` and four lowercase
  hexadecimal digits (`\ud800`); the C# fixture protocol carries it so instead of a replacement
  character.
- The subject of an undefined envelope member was cut to 80 characters; a subject is whole.
- Java and C#: the decoded size of a base64 value counts at most two padding characters and is
  never negative, so a value that is no base64 cannot lower the total the bound on binary content
  sees.
- TypeScript and C#: a value built through the API (`documentOf`, `SemanticValue`, or a document
  assembled by hand) has its line endings normalized as a read one has, in the content and in
  every component, so both have one canonical form and one digest; `source` and `extensions` stay
  as written.
- C#: `format`, `version`, `semanticModel` and both members of `source` were held to the binary
  bound; they are held to the string bound, and a string of the envelope is screened for a lone
  surrogate before it is measured.
- C#: `Limits` refuses a `maxExtensionDepth` or a `maxDocumentBytes` past the bound the Java
  implementation refuses, instead of overflowing when a document arrives.
- TypeScript: `pretty` ends with one LF and writes a number inside `extensions` in its canonical
  form, as the Java and the C# writer do.
- TypeScript: `canonicalize` puts the values in canonical path order itself, leaves an empty
  `extensions` and an empty `source` out, writes `format` and `version` as the constants, and
  names the value of a string it cannot write.
- TypeScript: `validate(bytes, {layers})` without L1 no longer measures the model layers over a
  document the reader refused a member of: they are `PRECEDING-LAYER-FAILED`, or `LIMIT`.
- C#: reading a registry applies the three component rules of `SPEC.md` section 10, and
  `WithExtension` refuses an extension that names a term of the core without importing that
  core's edition.
- `publish.yml` deploys on Maven 3.9.16, downloaded and checked against Apache's digest: the
  runner image moved to Maven 3.10.0, with which central-publishing-maven-plugin 0.11.0 put the
  repository metadata of every artifact into the bundle, and the Portal refused the 0.9.5
  deployment. The release itself was not affected.

### Format

The format version stays 0.1, and the canonical bytes and both digests of every document a
reader accepts are unchanged. `SPEC.md` now says what an implementation does where it was silent
or contradicted itself; the section numbers are the same.

- Section 4.2: a reader detects no encoding. Bytes that are not UTF-8 (RFC 3629: an overlong
  form, an encoded surrogate, a code point past U+10FFFF) or begin with a byte order mark are
  `ESJ-L1-ENCODING`; UTF-8 that decodes to no JSON text — UTF-16 or UTF-32 without a byte order
  mark among it — is `ESJ-L1-JSON`.
- Section 9.6: the document size, a byte order mark and UTF-8 are decided over the whole byte
  sequence before any JSON is read, in that order, and a document refused for one of them draws
  that one finding.
- Section 6.8: CR LF and a lone CR become LF also when a value of `values` is built through an
  interface; strings outside `values` (envelope, `source`, `extensions`) are never normalized and
  are measured as they stand; a reader may accept a string early by its length before
  normalization, and never refuse one by it.
- Section 7.2, rule 5: a canonicalizer never re-encodes a binary object; the sentence about an
  implementation that holds an attachment as bytes is gone.
- Section 7.3: `format` and `version` are written as their fixed values, and an `extensions` or
  `source` without members counts as absent.
- Section 7.7: the pretty form ends in exactly one LF and writes every number inside `extensions`
  in its canonical form, so it has one byte sequence per document content.
- Section 12.2: the string bound (`maxStringBytes`) covers every string of the envelope
  (`format`, `version`, `semanticModel`, `source.syntax`, `source.sha256`); "need no bound" is
  gone.
- Section 12.2: every member name of the document is held to the string bound in UTF-8 bytes,
  before the grammar of its object; the owner-token and decimal bounds apply inside the limits,
  and "never as `ESJ-L1-LIMIT`" holds only there.
- Section 12.2: every number token, wherever it stands, is held to the string bound as it is
  written and before it is built; past it the finding is `ESJ-L1-LIMIT`, not `ESJ-L1-JSON-TYPE`
  or `ESJ-L1-EXT-NUMBER`.
- Section 12.2: the table names every limit (`maxDocumentBytes`, `maxValues`,
  `maxValueMembers`, `maxPathSegments`, `maxPathBytes`, `maxStringBytes`, `maxBinaryValueBytes`,
  `maxTotalBinaryBytes`, `maxExtensionDepth`, `maxExtensionNodes`), and says how each is measured:
  after JSON escapes are read, a lone surrogate counting three bytes, a count reached by the first
  member or node past it.
- Section 12.2: a member name of `values` is held to the string bound and the path length before
  the path grammar, and its segments are counted once it satisfies the grammar.
- Section 12.2: the total decoded binary content adds ⌊L/4⌋·3 − min(p, 2) bytes for a `value` of
  length L ending in p `=`, never less than nothing, whether or not the value is canonical base64.
- Section 9.5: `path` and `subject` are fixed for every code in one table. At L1 the path is the
  member's path for a finding about the value of a member of `values` and empty otherwise; at L2
  `ESJ-L2-UNKNOWN-TERM` and `ESJ-L2-INDEX-*` name the segment, `ESJ-L2-PARENT-CHAIN` the term the
  path ends at, `ESJ-L2-COMPONENT-*` the component, and the content codes, `ESJ-L2-NOT-CHECKED`
  and `ESJ-L2-EDITION-UNKNOWN` nothing.
- Section 9.5: an L1 `subject` is a member access with a grammar (also in Appendix A): a name the
  specification defines in that object after `.`, every other name in brackets as a JSON string
  (`values["/BT-1"]`, `extensions["de.example"]["a"][0]`, an undefined top-level member
  `["profile"]`, also `["value"]`, `source["foo"]`), an array element as `[n]`.
- Section 9.5: `ESJ-L1-DUPLICATE-MEMBER` names the access of the name that occurs twice
  (`values["/BT-1"]`, `format`, `source.syntax`, `extensions["a.b"]["x"]`), no longer the object
  it occurs in; inside a value object it names the value object, as a lone surrogate in a name
  there does.
- Section 9.5: each missing required envelope member draws its own `ESJ-L1-ENVELOPE-MEMBER`,
  `subject` its name, in the order `format`, `version`, `semanticModel`, `values`.
- Section 9.5: a finding about a value object names the member the step of the order of
  section 9.6 that applies is about, the first in document order where several are, and the
  value object where the step is about the object as a whole.
- Section 9.5: `ESJ-L1-LIMIT` carries the member's path where the bound is reached inside the
  value of a member of `values`, and as `subject` the access of the member or element whose name
  or value reaches the bound — the surplus member for `maxValues` (path empty), the value object
  for `maxValueMembers`, the full access with indices inside `extensions`, and inside a structure
  walked past under `values` the member walked past (`values["/BT-1"]`,
  `values["/BT-1"].value`) and nothing deeper.
- Section 9.5: a `subject` is never shortened; a lone surrogate is escaped as `\u` and four
  lowercase hexadecimal digits (`\ud800`) in a message and a `subject` alike.
- Sections 9.5 and 12.2: a member name past the string bound is not held and not part of the
  finding: `ESJ-L1-LIMIT` names the object the name stands in (`values`, `source`, `extensions`,
  `extensions["o"][0]`, the value object `values["/BT-1"]`, empty in the envelope), and its
  message MUST name the byte offset at which the name begins. A reader reads such a name to its end
  for the JSON text alone, so a 60 MiB name costs a refusal no more than its bytes.
- Section 9.5: a message names a place as the byte offset of the start of the token, counted from
  zero, also for a token the text ends inside — a string that is not closed at its opening
  quotation mark — and the length of the byte sequence only where the text ends between two
  tokens; `ESJ-L1-JSON` MUST name it, `ESJ-L1-LIMIT` SHOULD.
- Section 9.5: `path` and `subject` are the empty string where empty, never absent or null.
- Section 9.5: an exception carries code, path and subject of the finding it stopped at.
- Section 9.6: `ESJ-L1-JSON` is a finding about the document (empty path and subject), and a
  token that is not a complete JSON value where a value stands (`tru`, `01`, `1.`, `truex`) is
  `ESJ-L1-JSON`, not `ESJ-L1-ENVELOPE-VALUE` or `ESJ-L1-JSON-TYPE`.
- Section 9.6: the checks of one name or string run in a fixed order — a member name: string
  bound, lone surrogate, repeated name, then its object's checks; a string of the envelope: lone
  surrogate, string bound, value; a member of `source`: lone surrogate, empty string, string
  bound, `sha256` grammar; a string of `values`: lone surrogate, empty string, string bound.
- Section 9.6: the first defect the text reaches is the one that counts, and a member name is
  judged before the colon after it and before the value written under it.
- Section 9.6: a lone surrogate is found before the string bound however far past the bound a
  string runs, and a string that carries one is held to no bound; inside a value object a reader
  holds a supplementary component to the string bound and `value` to the larger of the two
  string bounds while it reads them, and a member past that stops it before the object is
  judged.
- Sections 9.6 and 12.2: inside a structure a reader walks past only well-formedness and three
  limits are checked — the depth, and the string bound on names and number tokens; a string there
  is held to no string bound; no `ESJ-L1-SURROGATE` or `ESJ-L1-DUPLICATE-MEMBER` comes from it,
  and the reader reads on. An undefined envelope or
  `source` member draws `ESJ-L1-ENVELOPE-MEMBER` alone, whatever its value carries.
- Sections 5.6 and 9.2: L2 walks the segments of a path from the left. A core segment the core
  registry lacks is always `ESJ-L2-UNKNOWN-TERM`, one per segment, even beside an unloaded
  extension segment; an extension segment no loaded registry carries — the namespace not loaded,
  or an identifier the loaded registry lacks — draws one `ESJ-L2-NOT-CHECKED` per path, `subject`
  empty; the index rule holds at every segment before the first unknown one; of a path whose
  segments are all known, the parent chain, the content and the components are checked as well,
  every failure reported, in that order.
- Section 9.3: a validator handed bytes and asked for L2 or L3 alone names them
  `PRECEDING-LAYER-FAILED` where the reader found an L1 error.
- Section 9.5: `NOT-REQUESTED` stands outside the precedence of the other reasons, and a
  composition of two results is stated by the two reasons the results name:
  `NOT-REQUESTED` and `EDITION-UNKNOWN` give `EDITION-UNKNOWN`, `NOT-REQUESTED` and `LIMIT` or
  `PRECEDING-LAYER-FAILED` give `NOT-REQUESTED`, any other two the first in the order of
  precedence.
- Sections 9.1 and 9.5: a validator handed an already parsed document MAY check the limits.
- Section 10: loading registries refuses an identifier defined twice, an extension that defines a
  term of the core it is combined with, an extension whose parents or `reusesTerms` name a core
  identifier without `imports`, and a combination with a core whose model and edition `imports`
  does not name; the three component rules are checked by every implementation. A fifth rule:
  an extension registry defines identifiers of its own namespace only.
- Section 10: a generator refuses a repeatable group whose slug is not a plural and escapes a
  reserved word rather than refuse it; rule 3 is about groups, and the repeatable terms BT-10 and
  BT-46 of the 2026 registry keep their singular slugs.
- Grammar: the two `year` productions are `edition-year` and `date-year`; `b64tail2`,
  `b64tail4` and the owner-token rule use case-sensitive literals (`%s"c"`, `%s"BT-"`); the
  value object of Appendix A is an informative sketch of exactly the objects section 6.1 admits.
- Regular expressions are those of ECMA-262 and end in `(?![\s\S])` rather than `$`, in
  section 5.1, in `schema/esj.schema.json`, in the generated `schema/esj-en16931-*.schema.json`
  and in `model/registry.schema.json`, so that no engine accepts a string followed by LF.
- `schema/esj.schema.json`: `semanticModel` is typed `string` (5, `null`, `[]` and `{}` passed
  before) and bounded; the guard on a string of `values` is 2 097 152 code points and on the
  content of a value object 67 108 864, twice the limit, because the limit is measured after CR LF
  has become LF; `source.syntax` keeps 1 048 576.
- `model/registry.schema.json`: a registry whose namespaced terms hang under a core identifier, or
  carry one through `reusesTerms`, requires `imports`.
- Clarified, with no change to what conforms: business rules are "not part of ESJ conformance"
  (sections 1.2, 9.4, 9.5); `100.00` is refused by a validator and passed through by a reader and a
  canonicalizer (6.4); the sign rule of a decimal is a lookahead in the generated schemas (6.4);
  serializing an ESJ document again is canonicalizer or pretty form, not the writer class (3.3);
  the syntax of an extension segment is L1 (5.6, 9.2); "one defect, one code" (9.6); repeatable
  terms and canonical order per edition (5.3, 7.4); the edition mapping runs from registry to
  document only (10); code-list snapshots live in rule packs and the 2026 `schemeList` rests on
  that edition's usage notes (10); Appendix C lists all twelve examples; the `value` of a binary
  object is held to `maxBinaryValueBytes` alone, also where that is the smaller bound (12.2).

## [0.9.5] — 2026-10-08

### Added

- Six negative fixtures under `examples/invalid/`, run by the fixture manifest over the Java, the
  TypeScript and the C# reader: `extension-number-exponent-overflow` and `-underflow`
  (`ESJ-L1-EXT-NUMBER`), `value-depth-32` and `value-depth-33` (`ESJ-L1-JSON-TYPE`, then
  `ESJ-L1-LIMIT`: the walk past a structure inside `values`), `path-syntax-with-array-value`
  (`ESJ-L1-PATH-SYNTAX` and `ESJ-L1-JSON-TYPE`) and `values-deep-array` (`ESJ-L1-ENVELOPE-VALUE`).
- `de.bsnsoft.esj.Preview`, an annotation for what is published to be used and judged and may
  change in any minor release. It marks the packages `…typed.v2026`, `…rules.en16931.v2026`,
  `…upgrade` and `…b2c`, the types `MinorUnits`, `PackFetcher`, `PackRecipe`, `PackRecipes`,
  `ContainerChecks`, `InvoiceAttachments` and `En16931V2026Pack`, and the method
  `RulePackSource.currencyMinorUnits()`. The generator writes the package comment of the 2026
  view with it.
- `Registry.isPreview()`: whether a registry describes an edition this project ships as a preview.
- `de.bsnsoft.esj.imports.InvoiceReader`, `ImportResult read(byte[] xml)`: `StreamingReader` and
  `XrImporter` implement it, and `PdfInvoiceImporter.importPdf` hands the attachment to one.
- The package `de.bsnsoft.esj.xml` in `esj-core`, the front door of an XML invoice:
  `InvoiceSyntax` with `of(namespace, localName)`, `EncodingMode`, `XmlEncodingReport` with
  `of(byte[])`, and `XmlEncodingException`. Both readers, the syntax engine and the PDF container
  name a syntax and an encoding with these types.
- `Registry.en16931WithXrechnung()`: the core model with the XRechnung extension, built once; the
  readers, the renderers and `XrExporter` use it by default.
- `EsjLimitException.bound()` names the bound that was reached as an `EsjLimitException.Bound`:
  the setting (`maxInputBytes`, `maxPages`, `maxRuntime`, …), its value and its unit. Every bound
  of every module names it.
- `RenderEngineException`, the failure of the rendering machinery, which `RenderException` stood
  for itself before.
- `CiiWriter.semanticModel()`, `CiiWriter.supports(String)`, `UblWriter.semanticModel()` and
  `UblWriter.supports(String)`.
- Every jar names its module: `Automatic-Module-Name` is `de.bsnsoft.esj.` followed by the
  artifact identifier without `esj-` (`de.bsnsoft.esj.core`, …); `MavenCoordinatesTest` holds every
  published jar to it.
- The Maven profile `api-check` compares the API of every library module with the release
  `esj.api-baseline` names, with japicmp, leaving out internal packages, the preview packages and
  everything marked `@Preview`. It reports and does not fail before 1.0.0; the CI job *API compared
  with the last release* keeps the report (`docs/releasing.md`). Against 0.9.4 it names 124 classes
  with incompatible changes, all of them the moves, renames and removals of the migration table and
  the preview marks.
- The rule files of both bundled packs, as their manifests name them, are validated against
  `rules/rule.schema.json` on every build; the 2026 pack's test is part of what
  `bin/without-edition-2026.sh` removes.
- Three negative fixtures carry, in a member name, every class of character `SPEC.md` section 9.5
  escapes: `path-syntax-terminal-characters` (`ESJ-L1-PATH-SYNTAX`),
  `owner-token-terminal-characters` (`ESJ-L1-OWNER-TOKEN`) and
  `envelope-member-terminal-characters` (`ESJ-L1-ENVELOPE-MEMBER`). The fixture manifest records
  the `subject` of a finding where section 9.5 requires one — where the path is empty, and on a
  finding of layer L3 — and `run.py` and the manifest tests of both bindings compare it there; a
  binding's `validate` answer carries `subject` beside `path` and `code`.
- `docs/compatibility.md`: what a release may change from 1.0.0 — the format, the command line,
  the Java libraries, the data they ship — and the rules the Java API keeps; `docs/java-api.md`
  lists every public package as API, preview or internal.
- `Registry.editionKey()`, `Registry.defaultEditionKey()` and `Registry.editionKeys()`: an edition
  is named three ways and each has its method — the key (`2017`), `edition()` (the title) and
  `semanticModel()` (the spelling of a document).
- `de.bsnsoft.esj.render.PaymentCode` (`TEMPLATE`, `DRAW`, `OMIT`), what `RenderOptions` says
  about the EPC QR code of the letter.

### Changed

- `esj render --html` is held to `--max-output-bytes` (64 MiB, 1 GiB under `--limits large`), as
  every XML document the tool writes is: the page is measured in bytes of UTF-8 while it is
  written, and one past the bound leaves with exit code 7 and nothing written, rather than being
  finished in memory first. In the library the bound is `RenderOptions.maxHtmlBytes()`
  (`withMaxHtmlBytes(long)`, 1 GiB by default) and is reached with an `EsjLimitException`.
- `esj-render` replaces U+007F and the C1 controls with a space in every form — the HTML
  rendering and the report carried them as they stood, the PDF printed a question mark — and
  turns U+0085, U+2028 and U+2029 into line feeds in all of them; one class holds the sets for
  every form.
- `dist/package.sh smoke` compares a container image only when `dist/package.sh docker` built it
  from the jar it is compared with, and fails when the image that target built is gone or stale;
  an older image of the same tag is named and not compared. `dist/smoke.sh` takes a relative path
  in a command relative to the directory it was run from.
- `bin/without-edition-2026.sh` makes its copy under `$TMPDIR` and removes it when it ends;
  `--keep` keeps it.
- `-Dsurefire.failIfNoSpecifiedTests=false` lets `mvn -Dtest=<class> -pl <module> -am` pass the
  modules without that test; without it, a pattern that matches no test still fails.
- `esj-render`'s sRGB profile is recorded as compared byte for byte with the file the
  International Color Consortium publishes (`icc/README.md`, `docs/sources.md`).
- The bindings carry their publisher's names and the project's version: the npm package is
  `@bsnsoft/esj` (was `en16931-semantic-json`), the C# package, assembly and namespace
  `BSNSoft.Esj` (was `En16931.SemanticJson`, projects under `bindings/csharp/BSNSoft.Esj*`). The C#
  build reads the version from `pom.xml`; `npm run sync-version` writes it into `package.json` and
  `package-lock.json`, and a test fails while they differ. Nothing is published yet.
- EN 16931-1:2026 is a preview, and says so: `esj --version` prints
  `semantic model registries 2017, 2026 (preview)`, `esj inspect` and `esj validate` print
  `Semantic model: EN16931-1:2026 (preview)`, the validation report writes *(preview)* or
  *(Vorschau)* beside the edition, `esj upgrade` writes an `info:` line where the edition it reads
  or writes is one, and `esj --list-packs` marks the pack `en16931-2026/0.1`. The JSON output is
  unchanged. `README.md`, `SPEC.md` (section 1; the format stays 0.1), `docs/editions.md`,
  `docs/java-api.md` and the FAQ say so too.
- The Javadoc leaves out every package whose name contains `internal`.
- `esj-syntax` and `esj-render` declare Saxon-HE, which they call directly; `esj-cli` takes
  `esj-typed` in test scope only, so the self-contained jar no longer carries the typed view it
  never loads.
- One set of characters that steer a terminal, `Esj.steersATerminal(int)` and
  `Esj.isBidiControl(int)` in `esj-core`, is used by every text output: the messages of
  `esj-core`, `esj-rules` and `esj-pdf`, the lines of `esj list`, `esj inspect`, `esj diff`,
  `esj extract --list` and of every report, and the error stream. The JSON reports write the same
  characters as JSON escapes. Until now `list`, `inspect` and `diff` wrote C1 controls (CSI,
  NEXT LINE), U+061C, U+2028 and U+2029 as they stood, and a message of a registry quoted its
  content unescaped. `esj get` still writes a value raw. `esj-render` takes the bidirectional
  controls from there as well and adds the interlinear annotation characters U+FFF9–U+FFFB,
  which only a rendering replaces; the messages of `esj-rules` and `esj-pdf` write `\u` with
  lowercase digits, as `esj-core` does.
- Every command that reads a document holds the five-minute deadline where `--max-runtime` names
  none: `convert`, `upgrade`, `inspect`, `extract`, `get`, `list`, `diff`, `canonicalize`, and
  `embed` without `--verapdf`, as `validate` and `render` did. Exit code 7 and no verdict. Over
  `conformance/scale` (80 MB of UBL and CII, rich and dense lines, `--limits large`) each of them
  ends in 2 to 22 s; `--importer xslt` takes 2 minutes over 25 MB and needs a larger
  `--max-runtime` from about 40 MB.
- `examples/smallest-valid.esj.json` states BT-110 (0): it is `VALID` through both syntaxes, where
  `--via ubl` said `INDETERMINATE` (exit code 9) because UBL requires the tax amount beside a VAT
  breakdown. It has 28 terms, and removing any of them ends the verdict through one of the two.
- `XmlEncodingReport` has `decodes()` and `XmlEncodingException` has `repairable()`; the earlier
  constructors stay.
- One exception hierarchy: `EsjException` is the abstract root of every exception the libraries
  throw, no longer sealed. `XrException`, `BindingException`, `SyntaxException`, `PdfException`,
  `RenderException`, `PackException`, `RulePackException`, `DerivationException`,
  `MissingValueException`, `ValueTypeException`, `BuildException` and
  `PolicyPreconditionException` extend it. `RenderException` is abstract and sealed, its kinds
  final: `RenderEngineException`, `TemplateException`, `RenderContentException`.
- Every bound of every module raises `EsjLimitException`, which is no longer final and no longer
  belongs to a module's hierarchy: `catch (PdfException e)` or `catch (BindingException e)` no
  longer catches a limit. The messages are the ones of 0.9.4.
- `PdfInvoiceImporter.importPdf(byte[])` reads the attachment with the `StreamingReader`, as the
  command line does; it was the importer of `esj-xr`. The document is the one `esj convert` writes
  for the same file, and a refusal is the streaming reader's (`BindingSyntaxException`,
  `BindingFormatException`). A reader handed in is used as it is. The command line is unchanged.
- `esj-bindings` needs neither `esj-xr` nor Saxon-HE (runtime dependencies 8.7 MB → 1.1 MB), and
  `esj-pdf` no longer needs `esj-xr` (12.7 MB → 5.1 MB); both declare it for their tests only.
- `XrImporter` reads with one verb, as `StreamingReader` does: `read(byte[])`, `readUbl`,
  `readCii` and `readXr` return the `ImportResult`.
- `XmlEncodingException` is thrown by both readers and is an `EsjException`, not an
  `XrException`; a recode that does not decode, which a report made of the same bytes rules out,
  raises it rather than an `XrFormatException`.
- The command line turns a bound of any library into exit code 7 in one place. A bound met while
  the PDF validation report is drawn, or while `esj embed` writes the attachment, now leaves with
  7 where it left with 5, "internal error".
- Options are final classes with one convention: `defaults()` and one `withX(…)` per setting,
  `equals` and the accessors of before. That holds for `Limits`, `ReaderOptions`,
  `WriterOptions`, `SyntaxOptions`, `PdfLimits`, `EmbedOptions`, `RenderOptions`,
  `TotalsOptions`, `AuthoringOptions` and `UpgradeOptions`; none has a builder or a public
  constructor any more.
- A value that changes with a release is a method rather than a constant compiled into the
  caller: the format version, the default edition, the version of a bundled rule pack and the
  defaults of every options class.
- One `Severity` (`ERROR`, `WARNING`, `INFO`) and one `ValidationStatus` in
  `de.bsnsoft.esj.validate` for every check: the syntax engine, the rule engine, the container
  checks of a PDF and the structural validator. The reports, the JSON output and the ledgers keep
  the words of each source — `fatal` and `information` for an artefact, `fatal` and `info` for a
  rule pack.
- `Term` is a final class with the accessors of the record; a later release can give it a member
  without breaking a caller.
- An array a method of the API returns is a copy: `ExportResult.xr()`, `AttachmentContent.bytes()`
  and `PdfContainer.xmpPacket()` handed out the array they hold.
- The generated views, editors and step builders, `Coded` and the steps of `InvoiceSteps` are
  sealed; `EditorList`, `ValueList`, `IdentifierList` and `SchemedIdentifierList` say they are not
  for implementation.
- The PDF engine of `esj-render` and the report renderer are in `de.bsnsoft.esj.render.internal`;
  `PdfRenderer`, `HtmlRenderer`, `RenderOptions`, `RenderTemplate`, the enums and the exceptions
  stay.
- A PDF validation report that reaches its page bound says so — the 2 000 pages a report is drawn
  within, which `--max-pages` does not move — where the line named `--max-pages`. Exit code 7.

### Removed

- `esj-generator` is no longer published on Maven Central and is no longer managed by `esj-bom`.
- `XrLimitException`, `BindingLimitException`, `SyntaxLimitException`, `PdfLimitException` and
  `RenderLimitException`; `XrSyntax` and `BindingSyntax`; `XrImporter.importUbl`, `importCii`,
  `importXml`, `fromXr` and `defaultRegistry()`; `Esj.forMessage`, `forSubject` and `abbreviated`.
  The migration table below names what takes their place.

### Fixed

- `esj render` in the letter layout — the default since 0.9.2 — left with exit code 5, "internal
  error", where the invoice number (BT-1) or the buyer reference (BT-10) carried a line feed,
  which ESJ allows in every text; the generic layout left with 2 on the same invoice number. Both
  layouts draw such a document now. A line end of any kind — CR LF, CR, VT, FF, U+0085, U+2028,
  U+2029 — breaks a block as a line feed does and is a space on a line that has to stay one: the
  page footer, the head of a following page, a figure of the totals, the footer of the PDF report.
  No character the embedded faces have no glyph for reaches them.
- U+061C ARABIC LETTER MARK reached the HTML rendering and the HTML report, although the
  renderings replace the characters that direct the reading order with a space. HTML, PDF and
  report now replace one set: U+061C, U+200E, U+200F, U+202A–U+202E, U+2066–U+2069 and
  U+FFF9–U+FFFB.
- The EPC QR code (GiroCode) of the letter dropped an element only where it carried a line feed
  or a carriage return; U+2028, U+2029, U+0085, VT and FF passed into the payload, so a reader
  that splits lines where Unicode does would read the account and the amount one line too far
  down. No element carries a line end of any kind, another control character, a character that
  directs the reading order or half a surrogate pair now: where the beneficiary, the remittance
  information or the invoice number standing in for it holds one, the letter draws no code and
  says under *Further details* which element it was.
- Render templates: a reference was checked as a name, so a symbolic link beside the template
  led out of its directory, and a link to `/dev/zero` or a small PNG that declares a vast picture
  ran the heap out. A reference is now checked as the file it reaches — a link out of the
  directory and anything that is not a regular file are refused — a file is refused by its size
  before it is read (32 MiB), an image by the size its header states before it is decoded
  (36 million pixels, a page at 600 dots per inch), and the template file itself is read to
  32 MiB at most. Each refusal names the file and leaves with exit code 2, as every template error
  does.
- TypeScript: a number inside `extensions` whose canonical form is long (`1e500000000`,
  `1e-500000000`, `1e999999999`, `0.` and a million zeros) cost up to 600 MiB, minutes, or an
  uncaught `RangeError` from `readDocument`. The length of the canonical form is computed before
  any digit is written, the exponent saturated, as in Java and C#: `ESJ-L1-EXT-NUMBER` at once.
  `canonicalNumber` throws `EsjError` (`ESJ-L1-EXT-NUMBER`) for such a number.
- TypeScript: the reader streams. It judges each member where the text reaches it and walks past
  what it refuses without building it: 64 MiB of `[0,0,…]` where a string belongs cost 2.6 GiB and
  ran out of memory under a 1 GiB heap, now 0.5 s and less than 300 MiB. Where its findings
  differed from Java's they no longer do: the value under a name that is no path is judged, a
  finding confined to one member stands before a JSON error after it, an undefined envelope member
  ends the read before broken text behind it, a JSON error or a limit inside a member of `values`
  names that member's path, and a member name is held to the larger of the string and path bound.
- TypeScript: reader and canonical writer keep the containers they open on a stack. A raised
  `maxExtensionDepth` reads and canonicalizes a document 60 000 levels deep, where the parser
  overflowed the stack and `readDocument` turned that into `TypeError: value is not iterable`;
  `readDocument` now passes on any error that is not a finding unchanged.
- TypeScript: the canonical and the pretty form refuse a string with a lone surrogate with
  `EsjError` (`ESJ-L1-SURROGATE`), as Java and C# do, instead of writing U+FFFD; `semanticDigest`
  and `documentDigest` reject with it rather than throw.
- TypeScript: `npm run build` type-checks again (TypeScript 7 loads no Node types unasked).
- C#: the reader answers as the Java one where it did not. An envelope member of the wrong JSON
  type is refused at its first token (a deep array there was `ESJ-L1-LIMIT`, now
  `ESJ-L1-ENVELOPE-VALUE`); a number token longer than the string bound is `ESJ-L1-LIMIT` wherever
  it stands (was `ESJ-L1-JSON-TYPE` inside `values`), and so is a member name longer than the
  larger of the string and path bound.
- A document whose bytes do not decode in the charset it declares and are none of UTF-8, UTF-16,
  ISO-8859-1 and Windows-1252 — Shift_JIS or EUC-JP over bytes that spell no character of it,
  US-ASCII over Latin-1 — was read with U+FFFD where the bytes did not decode, without the note
  `ENCODING_REPAIRED` and under `--strict` as well, by every command but `validate`. Both readers
  now refuse it in either mode: exit code 2 naming the charset, and `XML-ENCODING` under
  `esj validate`. The same holds behind a byte order mark whose charset the bytes do not spell.
  Bytes that are UTF-8 under another declaration are read as UTF-8, and a byte Windows-1252
  leaves undefined as ISO-8859-1, each with the note.
- No XML parser of the platform is handed bytes it cannot decode, so none writes a line of its own
  (`[Fatal Error] …`) to the error stream. A document declaring UTF-8 with such a byte before its
  root element was refused by every command as being of no syntax this tool reads; it is now
  recoded with the note, like any other.
- `docs/cli.md`: `esj extract --out` follows a symbolic link at the path the caller names.
  `docs/validation-measurements.md`: the official Schematron is superlinear where a line-level
  assertion fails on every line.
- TypeScript and C#: a message and a `subject` escape the characters of `SPEC.md` section 9.5 the
  Java implementation escapes. Both let the C1 controls, U+2028, U+2029 and U+061C through, and
  TypeScript U+200E and U+200F as well; TypeScript wrote `\u001B` where Java and C# write
  `\u001b`, and ended a cut excerpt in `…` where they write `...`. TypeScript exports
  `steersATerminal` and `isBidiControl`, C# has `Esj.SteersATerminal` and `Esj.IsBidiControl`.
- TypeScript: a finding about a member of `source` names it `source.syntax` (was
  `source["syntax"]`), and one about a name repeated in `values` names `values` (was the member
  access of the name), as Java and C# do.

### Security

- The release archives and the container image carry a build provenance attestation, signed
  through Sigstore and kept by GitHub: `gh attestation verify <archive> --repo bsnsoft/esj`, and
  `gh attestation verify oci://ghcr.io/bsnsoft/esj:<version> --repo bsnsoft/esj` for the image.
  `docs/install.md` ("Checking a download") and `SECURITY.md` name the fingerprint of the key the
  artefacts on Maven Central are signed with, `39BA1E760ADE6940558B6EEC25FD2A2F5B520EB8`, and say
  that the macOS executable is signed ad hoc and not notarised.
- The base images of `dist/Dockerfile` and `dist/Dockerfile.native` are pinned by digest beside
  their tags, and Dependabot moves the digests; the image of a release names the base it was built on.
- `docs/cli.md` names the veraPDF releases `--verapdf` should run — 1.30.2 or later, 1.31.71 or
  later on veraPDF's development line; earlier ones have advisories for untrusted PDFs — and caps
  its heap through `JAVA_OPTS`.
- The workflows pin every action to a commit and keep no token in a checkout; the release and
  publish jobs build without a Maven cache. A release tag stops the release before anything is
  built unless it reads `v1.2.3` or `v1.2.3-rc.1` and names the version of the POM; `publish.yml`
  takes its tag only in that form and checks it out as a tag. Every push to `main` submits the
  resolved Maven dependency tree, so that Dependabot alerts cover the libraries the jar carries
  through other ones (fontbox, pdfbox-io, commons-logging, xmlresolver).

### Format

- `SPEC.md` section 9.5 names every character a finding message and a `subject` escape as `\u`
  and four lowercase hexadecimal digits: besides the C0 controls and DEL, every C1 control
  (U+0080–U+009F), U+2028, U+2029 and the bidirectional formatting characters, listed as
  U+061C, U+200E, U+200F, U+202A–U+202E and U+2066–U+2069. The reference implementation let the
  C1 controls and the two separators through, and U+061C in the messages of `esj-core`; the
  section said `\uXXXX` and left the case of the digits open.

### Migration from 0.9.4

The API is cut before 1.0: what a caller is not meant to depend on moved into packages whose name
contains `internal`, and what may still change is marked `@Preview`. Neither is covered by the
compatibility promise. One row per package or type:

| 0.9.4 | 0.9.5 |
|---|---|
| `de.bsnsoft.esj.rules.en16931.En16931` | `de.bsnsoft.esj.rules.en16931.En16931Pack` |
| `de.bsnsoft.esj.rules.en16931.v2026.En16931V2026` | `de.bsnsoft.esj.rules.en16931.v2026.En16931V2026Pack`, a preview; the service declaration of `RulePackSource` names it |
| `de.bsnsoft.esj.rules.en16931.Br*`, `SchemeIdentifier` | `de.bsnsoft.esj.rules.internal.en16931`, internal |
| `de.bsnsoft.esj.rules.en16931.v2026.Br*` | `de.bsnsoft.esj.rules.internal.en16931.v2026`, internal |
| `"class"` of `javaRules` in a rule pack manifest, `…rules.en16931.Br62` | `…rules.internal.en16931.Br62`; a manifest of a pack directory that names a rule of this build names it so |
| `de.bsnsoft.esj.typed.runtime` | `de.bsnsoft.esj.typed.internal`, internal; generated views and the B2C overlay import it from there |
| `de.bsnsoft.esj.xr.XmlFrontDoor` | `de.bsnsoft.esj.xr.internal.XmlFrontDoor`, internal |
| `de.bsnsoft.esj.report` (`ValidationOutcome`, `Text`, `Phrase`) | `de.bsnsoft.esj.internal.report`, internal |
| `de.bsnsoft.esj.render.ReportOptions` | `de.bsnsoft.esj.render.internal.ReportOptions`, internal |
| `de.bsnsoft.esj.bindings.BindingTable` | no longer public; `CiiWriter.semanticModel()` and `supports(String)`, `UblWriter.semanticModel()` and `supports(String)` say which edition a writer writes |
| `esj-generator` on Maven Central and in `esj-bom` | not published; it is the build tool of this repository |
| `de.bsnsoft.esj.xr.XrSyntax`, `de.bsnsoft.esj.bindings.BindingSyntax` | `de.bsnsoft.esj.xml.InvoiceSyntax` in `esj-core`; `XmlFrontDoor.detect` is `InvoiceSyntax.of(namespace, localName)` for a name |
| `de.bsnsoft.esj.xr.XrEncodingMode` | `de.bsnsoft.esj.xml.EncodingMode` |
| `de.bsnsoft.esj.xr.XmlEncodingReport` | `de.bsnsoft.esj.xml.XmlEncodingReport` |
| `de.bsnsoft.esj.xr.XrEncodingException` | `de.bsnsoft.esj.xml.XmlEncodingException`, an `EsjException` and no `XrException` |
| `de.bsnsoft.esj.xr.XmlBytes` | `de.bsnsoft.esj.internal.XmlBytes`, internal; `XmlBytes.inspect(xml)` is `XmlEncodingReport.of(xml)` |
| `XrImporter.importXmlWithReport`, `importUblWithReport`, `importCiiWithReport`, `fromXrWithReport` | `XrImporter.read`, `readUbl`, `readCii`, `readXr` |
| `XrImporter.importXml(xml)`, `importUbl`, `importCii`, `fromXr` | `XrImporter.read(xml).document()`, `readUbl`, `readCii`, `readXr` |
| `XrImporter.defaultRegistry()` | `Registry.en16931WithXrechnung()` |
| `PdfInvoiceImporter.importPdf(pdf, XrImporter)`, `importPdf(pdf, limits, XrImporter)` | `importPdf(pdf, InvoiceReader)`, `importPdf(pdf, limits, InvoiceReader)`; an `XrImporter` is one |
| `PdfInvoiceImporter.importPdf(pdf)` read with `new XrImporter()` | reads with `new StreamingReader()`; `importPdf(pdf, new XrImporter())` reads as before |
| `XrLimitException`, `BindingLimitException`, `SyntaxLimitException`, `PdfLimitException`, `RenderLimitException` | `de.bsnsoft.esj.EsjLimitException`; `bound()` names the bound |
| `SyntaxLimitException.budget()` | `EsjLimitException.bound()`, the bound `maxRuntime` in milliseconds |
| `new RenderException(…)` | `new RenderEngineException(…)`; `RenderException` is abstract |
| `Esj.forMessage`, `Esj.forSubject`, `Esj.abbreviated` | `de.bsnsoft.esj.internal.Messages`, internal; `Esj.steersATerminal` and `Esj.isBidiControl` stay |
| `Limits`, `PdfLimits`, `EmbedOptions`, `RenderOptions`, `TotalsOptions`, `AuthoringOptions` (records), `new X(…)` | final classes: `X.defaults().withY(…)` |
| `Limits.builder()…build()`, `toBuilder()`, `Limits.Builder`; the same for `ReaderOptions`, `WriterOptions`, `UpgradeOptions` | `X.defaults().withY(…)`, setter `y(v)` → `withY(v)` |
| `UpgradeOptions.Builder.drop(path)`, `extension(registry)`, `source(bytes)` | `withDroppable(paths)`, `withExtensions(registries)`, `withSource(bytes)` |
| `RenderOptions.in(language)`, `.on(size)`, `.with(template)`, `.layout(layout)` | `RenderOptions.defaults().withLanguage(language)`, `.withPageSize(size)`, `.withTemplate(template)`, `.withLayout(layout)` |
| `RenderOptions.withPaymentCode(boolean)`, `paymentCode()` as `Optional<Boolean>` | `withPaymentCode(PaymentCode.DRAW / OMIT / TEMPLATE)`, `paymentCode()` as `PaymentCode` |
| `EmbedOptions.of(profile)`, `checkedWith(check)` | `EmbedOptions.defaults().withProfile(profile)`, `withCheck(check)` |
| `TotalsOptions.standard()`, `AuthoringOptions.standard()` | `defaults()` |
| `DEFAULT_MAX_*` of `RenderOptions`, `PdfLimits`, `ReaderOptions`, `WriterOptions`, `SyntaxOptions`; `WriterOptions.DEFAULT_TAX_REGISTRATION_SCHEME`, `AuthoringOptions.DEFAULT_NET_PRICE_SCALE` | the accessor of `defaults()`, e.g. `PdfLimits.defaults().maxPdfBytes()`; `RenderOptions.DEFAULT_LAYOUT` stays |
| `XrImporter.DEFAULT_MAX_INPUT_BYTES` | `XrImporter.defaultMaxInputBytes()` |
| `Esj.VERSION`, `Esj.SEMANTIC_MODEL` | `Esj.formatVersion()`, `Esj.defaultSemanticModel()` |
| `En16931Pack.VERSION`, `En16931Pack.EDITION`, `En16931V2026Pack.VERSION` | `En16931Pack.version()`, `En16931Pack.edition()`, `En16931V2026Pack.version()` |
| `Rules.PACK_VERSION`, `B2cConsistency.PACK_VERSION` | `Rules.packVersion()`, `B2cConsistency.packVersion()` |
| `Registry.DEFAULT_EDITION`, `Registry.editions()` | `Registry.defaultEditionKey()`, `Registry.editionKeys()` |
| `RulePackSources.forEdition(registry.edition())` | `RulePackSources.forRegistry(registry)` |
| `de.bsnsoft.esj.syntax.Severity` (`FATAL`, `WARNING`, `INFORMATION`), `Severity.ofFlag` | `de.bsnsoft.esj.validate.Severity` (`ERROR`, `WARNING`, `INFO`) |
| `de.bsnsoft.esj.rules.RuleSeverity` (`FATAL`, `WARNING`, `INFO`), `RuleSeverity.declared` | `de.bsnsoft.esj.validate.Severity`; `JavaRule.severity()` returns it |
| `ContainerFinding.Severity` | `de.bsnsoft.esj.validate.Severity` |
| `de.bsnsoft.esj.syntax.Verdict` | `de.bsnsoft.esj.validate.ValidationStatus` |
| `Term` (record), `new Term(…)` | final class, made by `Registry` only |
| `ExportResult`, `AttachmentContent` (records), `new …(…)` | final classes, made by the library only |
| `de.bsnsoft.esj.render.ReportRenderer` | `de.bsnsoft.esj.render.internal.ReportRenderer`, internal |
| `de.bsnsoft.esj.invoice.InvoiceSteps` (interface) | final class; its steps are sealed interfaces |

## [0.9.4] — 2026-10-07

### Added

- Pack directories: `esj validate` and `esj inspect` take `--packs <directory>` (repeatable) and
  read the environment variable `ESJ_PACKS` (a path list); every `<id>/<version>/<release>/pack.json`
  found there joins the bundled packs and is chosen by the profile of the document. A pack with the
  identity of a bundled one, and a profile two packs recognize, are refused by name — except where
  those packs are releases of one pack (same id and version): then the newest release is taken,
  compared part by part (3.0.10 after 3.0.9), and `--pack` takes another. Every report
  names the origin of the pack beside its identity: `syntax.pack.source` is `directory` and the new
  `syntax.pack.location` the directory it was read from (`null` for a bundled pack), and
  `esj --list-packs` prints `origin` for every pack.
- `esj packs list` and `esj packs fetch <recipe> --into <directory> [--replace]`. `fetch` follows a
  recipe this build carries for artefacts that may be used but not redistributed: it downloads the
  files over https, refuses any whose SHA-256 is not the one the recipe pins, compiles the
  Schematron to XSLT in process with the ISO Schematron XSLT 2 skeleton (MIT, now in
  `esj-syntax`), copies the schema modules out of the bundled pack and writes a pack whose
  manifest records the source URLs, the fetch date and the SHA-256 of every file. It is the only
  command that opens a network connection.
- The recipes `peppol-bis-billing-3.0.21` and `peppol-bis-billing-3.0.20`: the Peppol BIS
  Billing 3.0 validation artefacts, as published by OpenPeppol — the Peppol rules for UBL and CII
  and the EN 16931 Schematron that release ships (1.3.16 and 1.3.15). 3.0.21 is the May 2026
  release, mandatory from 2026-08-17; OpenPeppol tagged no 3.0.21, so its recipe fetches below
  the commit `806866bd2bd91d7e9623b68f08164e8fbe9e67a0`, never by a branch name, and a recipe
  without a tag may fetch only below the commit it names. `esj packs fetch peppol-bis-billing`
  follows the newest recipe this build carries (3.0.21); `esj packs list` marks it. None of those
  files is in this repository or in any artefact; `esj validate` on a Peppol invoice without the
  pack names the command that makes it. With 3.0.21, OpenPeppol's 10 examples validate `VALID`
  and all 62 rules its own unit tests cover fire as those tests expect; with 3.0.20, 9 examples
  and 58 rules (`conformance/peppol/README.md`, run with `-Desj.network=true` and in the JDK 21
  job of the continuous integration).

### Changed

- A recipe's `source.tag` is optional, with a new optional `source.branch`; the manifest of a
  fetched pack records them as the recipe has them, and `esj packs list` names the revision a
  recipe fetches by (`at tag v3.0.20`, `at commit … (branch 2026-Q2-QA2)`).

- A PDF written by 0.9.0 to 0.9.3 still carries `invoice.esj.json`. It is read as an attachment
  that is not the invoice, as a logo would be: `esj inspect` and `esj extract --list` list it
  (`not XML`, `application/json`, `Supplement`), `esj extract --attachment invoice.esj.json`
  hands out its bytes, and `esj validate` reports nothing about it. A PDF whose one attachment it
  is carries no invoice (exit code 2).
- `docs/java-api.md` names Saxon-HE 13.0 as the minimum: with 12.x the XML Schema, Schematron
  and XSLT path still run, and every HTML page of `esj-render`, the HTML report included, fails
  with `AbstractMethodError` (`UnparsedTextURIResolver`). `docs/install.md` notes that the jar
  carries Saxon-HE 13.0 unrelocated.

### Removed

- The ESJ document inside the hybrid PDF. `esj embed` and `esj render --embed cii` write one
  embedded file, the invoice XML. Gone with the second file `invoice.esj.json`: the rule that it
  and the XML are two accounts of one invoice, the option `--no-esj` and the line saying the
  attachment went in, the container row `ESJ document attached` of `esj validate` (lines, the
  JSON member `container.esj`, the HTML and the PDF report), the findings `PDF-ESJ-DISAGREES`,
  `PDF-ESJ-UNSOUND`, `PDF-ESJ-UNREADABLE`, `PDF-ESJ-UNCHECKED`, `PDF-EMBEDDED-SEVERAL-ESJ` and
  `PDF-EMBEDDED-ESJ-LABEL`, and section 15 of `SPEC.md` (informative). A receiver of two
  representations of one invoice has to parse and compare both; the XML is the invoice, and the
  ESJ document derives from it at any time ([`docs/design-decisions.md`](docs/design-decisions.md)).
- The API of that feature, which breaks callers of it: in `esj-pdf` the classes `EsjAgreement`
  and `EsjAttachment`, `EmbedOptions.withEsj` and the `esj` component of `EmbedOptions` (its
  constructors take one argument fewer), `EmbedResult.EsjOutcome`, `EmbedResult.esj()`,
  `esjAttached()` and `esjOmitted()` (its constructor takes the file and the report),
  `AttachmentKind.ESJ_DOCUMENT`, `ContainerFinding.Category.PDF_ESJ` and the three-argument
  `ContainerChecks.run`; in `esj-core` the phrases `Phrase.ROW_PDF_ESJ`, `ESJ_ATTACHMENT` and
  `ESJ_ATTACHMENT_PARTLY`.

### Fixed

- UBL Credit Notes keep the sub lines of the XRechnung extension. The extension's source binds
  them for UBL Invoice only, so the streaming reader dropped every `cac:SubCreditNoteLine`
  without an observation, and the writer had no place for BG-DEX-01. `ubl-creditnote.json` now
  binds BG-DEX-01 to BG-DEX-08 and the 36 core terms a sub line reuses below
  `cac:CreditNoteLine//cac:SubCreditNoteLine`, quantity from `cbc:CreditedQuantity` (two
  corrections, `model/bindings/README.md`). BG-DEX-09 and BT-DEX-001 to BT-DEX-003 stay unbound:
  UBL 2.1 gives the credit note no `cac:PrepaidPayment`. Measured on
  `conformance/creditnote/04.01a-CREDITNOTE_ubl.xml`, the KoSIT extension instance 04.01a as a
  credit note: read, written, read again and accepted by the pack, with the values of the
  invoice. The XSLT path (`--importer xslt`) still gives every sub credit note line the values
  of the first credit note line, a defect of the vendored KoSIT stylesheet
  (`conformance/creditnote/README.md`).
- `esj-bom` no longer hands on the versions the build of this project manages. The deployed POM
  is flattened: no parent, no properties, and only the modules of this project in
  `dependencyManagement`. Importing 0.9.0 to 0.9.3 also imported JUnit 6.1.3, Saxon-HE, PDFBox,
  Jackson and the PostgreSQL test binaries, and so decided the JUnit version of the importing
  build.

## [0.9.3] — 2026-09-29

### Changed

- The German display names of four invoice type codes (UNTDID 1001) in the letter layout now
  read as a German document writes them: 386 `Vorauszahlungsrechnung` (was
  `Abschlagsrechnung`), 875 `Abschlagsrechnung` (was `Bauabschlagsrechnung`), 876
  `Teilschlussrechnung` (was `Teilschlussrechnung Bau`), 877 `Schlussrechnung` (was
  `Schlussrechnung Bau`). 875–877 are the terms of § 16 VOB/B and § 14 (5) UStG, written
  without the trade qualifier; 386 is the invoice before the supply, whereas a partial
  payment invoice (875) presupposes a supplied part. The English names are unchanged.

### Fixed

- The deployment to Maven Central signs again under `actions/setup-java` v5 and later, which
  import the signing key into an isolated GPG home: the workflow allows the loopback pinentry in
  that home and signs a probe with the passphrase before the deployment, so a wrong secret is
  named by the probe and not by the Portal (the first deployment of 0.9.2 ended in "signing
  failed: No pinentry" and was repeated from `main`).

## [0.9.2] — 2026-09-26

### Added

- The business rule pack of EN 16931-1:2026, `rules/en16931-2026/0.1`: 252 rules, of which 199
  are those of clause 6.4 (194 implemented, 5 not decidable, each with its reason), the fraction
  digit rules of Table 28 and the code list rules. No official validation artefact is published
  for the edition, so every rule names in `oracle` what stands behind it — `downgrade` for the
  rules the edition leaves unchanged, measured against the Schematron of release 1.3.16 over the
  document written back with `esj upgrade`, `cases` for the rules it changed or adds — and a
  document of that edition validates `INVALID` or `INDETERMINATE`, never `VALID`, with the new
  cause `no-artefacts-for-edition` ([`conformance/rules-2026/coverage.md`](conformance/rules-2026/coverage.md),
  [`ledger.md`](conformance/rules-2026/ledger.md)). The pack is separable with the edition.
- `derive()` for the typed view of EN 16931-1:2026: `…typed.v2026.Totals.of(minorUnits)` writes
  the line net amounts, one VAT breakdown per category, rate, exemption reason and goods/services
  code, and the totals, with the third party charges (BG-34) added into the amount due.
  Each amount is rounded once, half up, to the minor unit of its currency; `MinorUnits` of
  `esj-core` holds those numbers and `En16931V2026.minorUnits()` reads them from the pack's
  currency snapshot. A currency the snapshot gives no minor unit is refused, never guessed; a
  rule of the pack that asks for one reports that it was not decided. The
  pack writes out `BR-CO-10`, `-11`, `-12` and `-15`, which round to the same minor unit.
- The rule language has three more operators — `minorUnit`, `unit` and `atRoot` — and the scale
  of `round` and of `decimals` may be an expression; `decimals` applies to every numeric term.
  A rule may name in `undecided` a case a document may state and the rule has no answer for;
  there it reports that it was not decided, at `info`, instead of holding silently — the 2026
  pack does so for a price base quantity of zero in `BR-CO-32` and `BR-67`.
  A pack manifest names its `edition`, which the engine checks against the registry, may take
  rules of another pack over by identifier (`shares`) and read a code list snapshot of another
  pack (`{"day", "from"}`). The TypeScript and C# bindings read all of it and run the 2026 pack;
  the fixture manifest carries its cases in the part of that edition.
- `esj validate` runs the pack of the edition a document names. The row, the JSON report
  (`rules.pack.edition`, `rules.pack.corroborated`) and the report file name the pack and, for
  the 2026 one, say it is not corroborated by an official artefact. `esj --list-packs` lists
  the rule packs with their edition and the count of rules per oracle. `esj upgrade --to 2026`
  evaluates a decimal bound over the minor unit of the currency a value is written in — BT-5,
  BT-6 for BT-111, BT-184 in a VAT breakdown — against the currency snapshot of that pack
  (`UpgradeOptions.minorUnits`) and reports a value beyond it, unrounded.
- The container image is published with every release at `ghcr.io/bsnsoft/esj`, for linux/amd64
  and linux/arm64, tagged with the version and `latest`
  ([`docs/install.md`](docs/install.md#container-image)).
- `esj convert --to cii|ubl --fail-on-loss`: where the target syntax has no place for part of the
  document, nothing is written — neither to `--out` nor to the standard output — and the run
  leaves with exit code 8. The exit code table did not grow: 8 was reserved for exactly this
  case and is now used, and every printing of the table says so. A value written by convention
  and a term left behind by design are not losses. Without the option a loss is warned about and
  the exit code stays 0 ([`docs/cli.md`](docs/cli.md#writing-ubl-and-cii)).
- The CI runs the TypeScript and C# bindings on every push, in the job `bindings`: `npm ci` and
  `npm test`, `dotnet test`, and the fixture runner over each binding.
- The fixture manifest pins division in the rule language for every implementation: the section
  `arithmetic` runs the pack `conformance/fixtures/arithmetic/pack.json`, whose quotients are
  worked out by hand, and a `rules` request of the runner may name that pack. The C# binding
  reads a pack from a stream with `RulePacks.Read`.

### Changed

- Every rule of a pack, and every entry of `javaRules`, which is now an object `{class, oracle}`,
  names its `oracle`; the rules of `en16931/1.3.16` say `artefact`. `verifiedAgainst` is optional.
  A pack manifest written for 0.9.x — without `edition`, with a rule that names no `oracle`, or
  with a `javaRules` entry written as a string — is refused by `RulePacks.read`.
  `no-pack-for-edition` now means only that this build carries no pack for the edition.
- The writer's report tells a term left behind by design from a loss. Handed the extension
  registries of a document (`WriterOptions.builder().extensions(...)`, and `esj convert` and
  `esj validate` hand it the ones `--extension` loads), the writer notes a value of a term whose
  registry declares `"transport": "none"` — the B2C extension's — as `TERM_BY_DESIGN` with the
  registry in `WriteNote.registry()`, and counts it neither as written nor as dropped;
  `WriteReport.byDesign()` gathers those terms by registry. `esj convert --extension b2c` names
  them on one information line instead of warning that ten values were not written, and the
  JSON report carries the registry beside each such note. `esj validate` reaches the same rows
  and exit codes as before.
- The letter layout is the default of `esj render` and of `PdfRenderer`
  (`RenderOptions.DEFAULT_LAYOUT`), for a template that names none as well; `--layout generic`,
  `Layout.GENERIC` or `"layout": "generic"` ask for the generic layout, in which the PDF
  validation report still draws the invoice it carries.
- Letter layout: a page after the first begins as far under the rule of its compact head as the
  first section of page one begins under the rule of the title, whatever opens the page.
- Letter layout: the seller's details in the foot of page one are written value first — an
  identifier followed by the code of its scheme, or by a short word where the document states
  none (`HRB 12345 (Registernummer)`), and the contact point without a label.
- Letter layout: the preceding invoices of BG-3 stand under the title, up to three, with their
  dates; a credit note (the types the display names call one) labels its number, its date and
  its closing amount as a credit note's; neither a credit note nor a self-billed invoice carries
  an EPC QR code, since its reader is not the one who pays ([`docs/letter-layout.md`](docs/letter-layout.md#document-types)).
- The libraries underneath moved on: Saxon-HE 13.0 runs the validation artefacts and the
  stylesheets, where 12.10 did, the tests run on JUnit 6, and the PostgreSQL that
  [`docs/storage.md`](docs/storage.md) is executed against is release 18 on every platform the
  build runs on, pinned through the bill of materials of its binaries rather than left to the
  default of the artefact that starts it. Nothing observable changed: the ledgers, the fixture
  manifest and the checked-in renderings hold as they are.

### Fixed

- Division in the TypeScript binding is exact where the quotient terminates, as `rules/README.md`
  says: `Decimal.divide` computed every quotient to 34 fraction digits and stripped the zeros, so
  a terminating quotient that needs more digits was rounded — `1E-35 / 1` came out as `0`. The
  Java and C# implementations were measured and already divided exactly.
- A row of a table that fits on a page no longer sends the lines hanging under it to the next
  page under a carry-over line: the room for that line is asked for only where the lines go over.
- The footer of the PDF validation report no longer runs into the page count for a long input
  path: the path is shortened in its middle, keeping its beginning and its file name.
- A hybrid PDF with two embedded files under one name is refused instead of validated on the one
  a map kept: both are listed, the name is reported (`PDF-EMBEDDED-DUPLICATE-NAME`), and files a
  page refers to count as attachments too ([`docs/pdf-input.md`](docs/pdf-input.md#where-the-invoice-may-lie-and-what-counts-as-one)).
- The output intent of a rendering carries the vendored sRGB profile byte for byte on every
  runtime. PDFBox was handed the profile as a stream, read it into a `java.awt.color.ICC_Profile`
  and embedded what that object gave back, and on a runtime whose colour management
  re-serializes a profile it was handed — the Ubuntu build of OpenJDK 21, for one — the header
  of the embedded profile named that engine as the preferred CMM, so the file was no longer the
  ICC's and the rendering no longer the checked-in one. The stream is now filled from the file
  itself; the checked-in renderings are unchanged.
- The checksum beside the platform-independent archive of a release, `esj-<version>.zip.sha256`,
  is the checksum of that archive. Each of the three packaging jobs of the release workflow
  uploaded the archive and its checksum under the same two names, and the release kept whichever
  copy of each came last — for 0.9.1 the archive of one job and the checksum of another, which
  does not match it; the six platform archives match theirs. The `linux-x64` job alone delivers
  it now, its entries carry fixed times, modes and order, so that the clock, the time zone and the
  umask of a build leave no trace in its bytes, and nothing is attached before every checksum has
  been checked against the archive beside it, no name comes from two jobs with different
  contents, and a tag finds the archive of the version it names.
- `esj embed` and `esj render --embed cii` hand the writer of the attachment the extension
  registries `--extension` loads, as `esj convert` does: a term whose registry declares
  `"transport": "none"` is named on one information line instead of being warned about as a value
  that was not written. `EmbedOptions.withExtensions(...)` hands them over in Java; the hybrid
  file is the same file.
- `conformance/fixtures/manifest.schema.json` describes the rule case file as it is written: it
  required a `part` of every file, and the rule case file names its pack, the directory of that
  pack and its cases instead. `FixtureManifestTest` validates every file of the manifest against
  the schema.
- `dist/package.sh --out <directory>` takes a relative directory: `zip` left with exit code 15,
  and `linux-native` and `smoke` looked for it under the repository rather than under the
  working directory.

## [0.9.1] — 2026-09-22

### Fixed

- The macOS native executable of 0.9.0 could not render: its archive shipped without the shared
  libraries of the Java runtime that a rendering loads (`Can't load library: awt`). The packaging
  now copies them from the GraalVM that built the image where `native-image` leaves them out and
  fails the build where any is missing; a smoke test whose cases differ from the jar fails the
  build again instead of being lost in a pipe. The GraalVM build the executables are made with is
  now pinned by release and SHA-256 (`dist/graalvm.sh`): the 25.0.x line of the community builds,
  which the release runner had picked, produces a macOS image that cannot load `libawt` even with
  the libraries beside it; the 25.3 line does.

## [0.9.0] — 2026-09-22

First version. What it carries is the "Works today" list of the README.

### Added

- The format: a path-based JSON binding of the semantic model, with a machine-readable term
  registry of 196 terms, a JSON Schema, examples and the specification
  (EN 16931-1:2017+A1:2019/AC:2020).
- A second edition beside the default one, where a build carries its registry: EN 16931-1:2026,
  with its own registry of 255 terms, its own JSON Schema, its own typed view and editor, the
  semantic data type `Time` and the finding code `ESJ-L2-TIME`. Every command knows the edition
  a document names and measures it against that registry alone; the writers, the HTML
  visualization and the rule pack are written for one edition and refuse a document of another
  with exit code 4 rather than losing values ([`docs/editions.md`](docs/editions.md)). The files
  of that edition are separable: `model/en16931/2026.paths` lists them and the Maven profile
  `without-edition-2026` builds without them.
- Java library: paths on the document, a typed view and editor, canonical bytes and the two
  digests, and the structural layers L1 to L3 against the registry.
- A constrained builder generated from the registry — the structure of the model as step
  interfaces — and a domain API over it (`esj-invoice`): invoice objects with enums generated
  from the code list snapshots, profile defaults, derived totals, and a missing term refused by
  name.
- Import: UBL 2.1, CII D16B and hybrid PDFs by their embedded invoice; nothing is read off the
  page of a PDF.
- The B2C extension (`model/b2c/0.1.json`, module `esj-b2c`): four terms for the gross figures a
  consumer was shown, beside the net ones of the standard, with an overlay view and editor
  generated from that registry, three policies that derive the net invoice from them with exact
  arithmetic, and a consistency check over the two sets of figures. `--extension b2c` loads the
  registry on the command line, and `--extension xrechnung,b2c` loads both
  ([`docs/b2c.md`](docs/b2c.md)).
- A registry member `transport`, whose one value is `none`: an extension registry declares with it
  that the terms it defines are bound by no transport syntax by design. `esj validate` then runs
  the official artefacts over the XML an ESJ document is written to, counts that check and names
  the terms that stayed in the ESJ document, instead of leaving the run `INDETERMINATE` with the
  cause `term-not-in-syntax`. `model/b2c/0.1.json` declares it: a gross-priced invoice travels as
  the net values of the core terms with the difference in BT-114, so the written XML is the whole
  invoice. `examples/b2c-gross.esj.json` is `VALID` with `--extension b2c`; a document carrying
  terms of a registry without the declaration is unchanged.
- Export: the cross industry invoice and the two UBL 2.1 documents, Invoice and Credit Note,
  written by one engine from the same binding tables the readers match against, with the
  document type taken from the invoice type code BT-3. Where a syntax requires an element the
  semantic model has no term for, the value is a documented convention of the binding table
  and a note of the write report; nothing is invented silently.
- The writer matrix: the 40 business cases the conformance corpus carries in both syntaxes,
  each written through the semantic core into the other one and compared with the file that
  was already there ([`conformance/writers/matrix.md`](conformance/writers/matrix.md)).
- Validation: the official XML Schema and Schematron of a document's profile executed as data
  (pack `xrechnung/3.0.2/2026-08-31`, CEN artefacts 1.3.16), and the EN 16931 business rules as
  a native pack over the business terms (`rules/en16931/1.3.16`), with the verdicts `VALID`,
  `INVALID` and `INDETERMINATE` and an exit code per outcome. An ESJ document that never was
  XML is written through a binding table in memory — `--via cii`, the default, or `--via ubl` —
  so that the official artefacts judge it too; that row is required for such an input, and
  where the two syntaxes cannot say the same thing the row is not applicable and the reason is
  named.
- Rendering: one self-contained HTML page, or a PDF/A-3b file, German or English, deterministic;
  plain, or branded from a render template with letterhead, logo, colours, fonts and margins.
- A second page layout for the PDF, `--layout letter`: the invoice as the letter a business
  posts — the address field where DIN 5008 puts it, a reference line across the text area, a
  line table whose rows stay whole, a narrow block of totals, and the payment block with the
  EPC QR code of a credit transfer, known in Germany as the GiroCode. Codes a reader does not
  read are written under their names, from checked-in tables, and listed once under the closing
  heading. Both layouts keep one rule: every term occurrence of the document reaches a page
  ([`docs/letter-layout.md`](docs/letter-layout.md)).
- Hybrid PDF output: `esj render --embed cii` draws the pages and attaches the invoice as
  Factur-X, `esj embed` writes an invoice into a PDF/A-3 file from somewhere else, and
  `--verapdf <installation>` checks the PDF/A claim with a veraPDF of your own instead of
  believing what a file declares about itself.
- The same invoice as an ESJ document beside the embedded XML: `invoice.esj.json`,
  `application/json`, relationship `Supplement`, written by default wherever this tool embeds an
  invoice, and only where the two name one semantic model, the document holds together under that
  model and the two are two accounts of one invoice. `--no-esj` leaves it out, `esj validate`
  checks the pair and reports the row `ESJ document attached`, and a container whose two
  machine-readable accounts disagree is `Container: INVALID`
  ([`docs/pdf-output.md`](docs/pdf-output.md), `SPEC.md` section 15).
- The validation report: `esj validate --report <file.html|file.pdf>` writes one run as one
  self-contained file — verdict, digests, packs, the check table, the findings of both engines
  and the rendered invoice — in German or English, deterministic, on A4 or the paper
  `--report-page` names, and changing none of the printed lines. One a run could not deliver —
  an unwritable destination, or the deadline met while it is drawn — leaves with exit code 6
  unless the verdict is invalid and keeps code 1; the verdict is printed either way.
- `esj upgrade --to <edition>`: writes an ESJ document as a document of another edition, in
  both directions, from the mapping `model/en16931/upgrade-2017-2026.json` as data. Nothing is
  repaired, rounded or invented; every open point is reported and a value the target edition
  has no address for makes the run refuse until its path is named.
- The `esj` command line — `convert`, `upgrade`, `validate`, `render`, `embed`, `inspect`,
  `extract`, `get`, `list`, `diff`, `canonicalize` — with a documented contract of streams,
  exit codes and resource limits for callers that spawn it as a process.
- Verdicts follow the profile the document names: the level table of its profile is applied to a
  native finding as it is to one of the official artefacts, so a document the official validator
  accepts is not called invalid here.
- Packaging: a native executable, a Java 25 runtime image, a self-contained jar, a container
  image, and the release archives with their checksums.
- The libraries on Maven Central under `de.bsnsoft.esj`, each with its source and Javadoc jar and
  a signature, and `esj-bom` so that a build names a module without a version. The command line
  tool stays a release asset ([`docs/releasing.md`](docs/releasing.md)).
- The fixture manifest ([`conformance/fixtures/`](conformance/fixtures/README.md)): every case an
  implementation of the format has to pass, written in no programming language, generated from the
  reference implementation and held to it on every build, with a runner that drives an
  implementation over a pipe. Two implementations are measured by it beside the Java library, each
  reading the registries and the rule pack of this repository as data rather than carrying its own
  copy of the model: TypeScript ([`docs/bindings-ts.md`](docs/bindings-ts.md)) and C#
  ([`docs/bindings-csharp.md`](docs/bindings-csharp.md)).
- [`examples/java/HybridInvoice.java`](examples/java/HybridInvoice.java): one runnable program
  from invoice data to a hybrid PDF and back, compiled and run by a test of the build.
- [`docs/faq.md`](docs/faq.md) and [`docs/faq-de.md`](docs/faq-de.md): 48 questions in six
  sections, each answered with one command line or one snippet. A test runs every `esj` line of
  both pages but the one that needs an installed veraPDF, holds it to the exit code the answer
  states, and compares every quoted block with the page it is taken from.

### Format

- Nothing yet: version 0.1 is the first.
