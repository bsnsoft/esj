# The esj command line

*Part of [EN16931 Semantic JSON](../README.md).*

One command for every e-invoice file: `esj` shows it, checks it, hands you one value out of it or
writes it in another form. It reads UBL, CII and a PDF with the invoice inside alike, so your
script does not need to know which of them arrived.

What you have to pay, taken from a UBL invoice:

```console
$ esj get conformance/kosit/business-cases/standard/01.01a-INVOICE_ubl.xml /BG-22/BT-115
336.9
```

`/BG-22/BT-115` is where EN 16931 keeps the amount due. The same line reads the CII file of that
invoice, or a PDF with the invoice inside.

| You want to | Type | Read on |
|---|---|---|
| see the invoice in a file | `esj view invoice.pdf` | [view](#view) |
| know whether it is fine | `esj validate invoice.xml` | [validate](#validate) |
| take one value for a script | `esj get invoice.pdf /BG-22/BT-115` | [get and list](#get-and-list) |
| store it as JSON | `esj convert invoice.xml --out invoice.esj.json` | [convert](#convert) |
| send it as CII | `esj convert invoice.xml --to cii --out invoice.cii.xml` | [Writing UBL and CII](#writing-ubl-and-cii) |
| send a PDF with the e-invoice inside | `esj render invoice.esj.json --template examples/templates/letter.json --embed cii --out invoice.pdf` | [render](#render) |

Everything below is the reference, command by command.

`esj` reads an invoice and answers on three channels. The document goes to the standard output,
diagnostics to the standard error stream, and the outcome is the exit code. It recognizes which of
the three syntaxes the bytes are in. `esj-cli` is the same libraries behind a Unix tool, and this
page is its complete reference.
`esj-cli/src/test/java/de/bsnsoft/esj/cli/ReadmeCliExamplesTest.java` runs every fenced `console`
block here. A line of three dots stands for output left out.

## Building and running it

Build the self-contained `esj-cli/target/esj.jar`:

```text
mvn -B verify
```

Run it with `bin/esj`, or with `bin\esj.cmd` on Windows:

```text
bin/esj --help
```

The wrapper finds the jar relative to itself, so a checkout runs without installing anything. It
starts the virtual machine with `-Xms32m -Xmx512m -XX:+ExitOnOutOfMemoryError`, the command line
[`deployment.md`](deployment.md) prescribes. `ESJ_JAVA_OPTS` replaces that list: for a larger heap,
run `ESJ_JAVA_OPTS='-Xmx2g -XX:+ExitOnOutOfMemoryError' bin/esj …`. Without a JDK, install one of
the artefacts of [`install.md`](install.md); they answer as this jar does. The examples below call
`esj` and name files of this repository, so you can paste them at its root.

| Command | What it does |
|---|---|
| `convert` | read UBL, CII or ESJ and write ESJ, in pretty form or `--canonical` |
| `validate` | run the official artefacts of the profile, the structural layers L1 to L3 and the business rules |
| `render` | write the invoice as a PDF, or with `--html` as one self-contained page |
| `embed` | write the invoice into a PDF/A-3 file, so that pages and invoice are one file |
| `view` | open one page about a file in the browser: as received, as read, and with `--report` the report ([`view.md`](view.md)) |
| `inspect` | one page: what the document is, who it is between, what it comes to |
| `extract` | write the electronic invoice of a PDF out, or list what the PDF carries |
| `get` | the value at one semantic path |
| `list` | every path with its type and its value, one per line |
| `diff` | the paths at which two documents differ, across syntaxes |
| `canonicalize` | the canonical bytes, or the two digests taken over them |
| `upgrade` | write an ESJ document as a document of another edition of the semantic model |
| `sign` | sign a UBL or CII file in the name of a domain ([below](#sign-and-keys), preview) |
| `keys` | make a key to sign with, or show its DNS records (preview) |
| `packs` | list the validation packs a run chooses among, or make one from a recipe ([below](#packs)) |
| `serve` | the tools over HTTP: a REST API with its OpenAPI description, and an MCP server |
| `mcp` | the tools as an MCP server over the standard streams, for an agent on this machine |

For `upgrade` and editions, read [`editions.md`](editions.md): its option table, what every other
command does with a document of a non-default edition, and the refusals. A component written for one
edition refuses a document of another with exit code 4 and names both. For `serve` and `mcp`, a
preview, read [`serve.md`](serve.md). Every call they take runs `esj` again as a child process with
a heap ceiling and a deadline.

Every command reads a file name, or `-` for the standard input; `diff` reads two. An input may be an
ESJ document, a UBL invoice or credit note, a cross industry invoice, or a PDF carrying one of the
three ([Hybrid invoices (PDF)](#hybrid-invoices-pdf)). Every command takes `--from` to name the
syntax instead of recognizing it, `--importer` to choose the reader, and:

- `--extension xrechnung`, `b2c` or `xrechnung,b2c` to load an extension registry;
- `--attachment <name>` to name the attachment of a PDF to read, and `--attachment-index <position>`
  to name it by the position the tool prints where two attachments carry one name;
- `--strict` to refuse, not recode, a document whose bytes do not match its declared encoding;
- `--verbose`, `--debug` and the limit switches of [Limits](#limits).

`esj --version` prints the versions of the tool, the format, the default semantic model and the
registries. `esj --list-packs` prints the validation packs (origin, components, documents, licence,
rules each profile levels), the recipes of [`esj packs fetch`](#packs) and the rule packs (edition,
rules per oracle). Neither takes an input.

## convert

`esj convert` reads a UBL invoice and writes an ESJ document, in the pretty form of `SPEC.md`
section 7.7:

```console
$ esj convert conformance/kosit/business-cases/standard/01.01a-INVOICE_ubl.xml
{
  "format": "EN16931-Semantic-JSON",
  "version": "1.0",
  "semanticModel": "EN16931-1:2017+A1:2019/AC:2020",
  "values": {
    "/BT-1": "123456XX",
    "/BT-2": "2016-04-04",
    "/BT-3": "380",
    "/BT-5": "EUR",
...
```

`-` reads the standard input. The document ends with its provenance: `source` carries the syntax of
the bytes and their SHA-256. It is not part of the semantic identity (`SPEC.md` section 4.7).

```console
$ cat conformance/kosit/business-cases/standard/01.01a-INVOICE_uncefact.xml | esj convert -
...
  "source": {
    "syntax": "CII",
    "sha256": "727b51982a84c9b406599a7384783570910440ed405c9bb6d918b22442636886"
  }
}
```

`--canonical` writes the canonical bytes of `SPEC.md` section 7 instead: no insignificant
whitespace, no trailing line feed, and the same bytes from any conformant implementation. `--pretty`
is the default, and asking for both is refused.

### Writing UBL and CII

`--to cii` writes a UN/CEFACT CII D16B invoice. The writer uses the binding tables the reader
matches documents against. The input may be UBL, CII or ESJ, so one command takes a UBL invoice over
to CII, through the semantic model.

```console
$ esj convert --to cii --out invoice.cii.xml \
    conformance/kosit/business-cases/standard/01.01a-INVOICE_ubl.xml
$ esj validate invoice.cii.xml
...
VALID
$ echo $?
0
```

A syntax has no place for some of what a semantic document may hold. Every value the writer could
not place becomes a warning on the error stream. Equal sentences collapse into one line with a
count, and `--verbose` prints every one:

```console
$ esj convert --to cii --extension xrechnung --out extension.cii.xml \
    conformance/kosit/business-cases/extension/04.01a-INVOICE_ubl.xml
info: the profile this document names levels BR-CO-16 more strictly for a cross industry invoice than for a UBL invoice, so the file written here can be refused where the source was not; esj validate of it says whether this invoice trips it
warning: 130 values of the document have no place in this syntax and were not written
  TERM_NOT_BOUND: a business group above BT-126 has no place in this syntax, so neither has the term (13 times)
...
```

These are the sub invoice lines of the XRechnung extension, which it binds for UBL alone. The
`info:` line is the other half of a conversion. A core invoice usage specification states its levels
per scenario, and a scenario is a profile *and* a syntax. So the table of the target syntax judges
the file written here
([`validation.md`](validation.md#a-native-finding-is-levelled-by-the-profile-as-an-artefacts-is)).

A syntax may also require an element that no business term of the document states. The binding table
then says what to write there. Each such value gets an `info:` line of its own on the error stream,
collapsed the same way. Nothing was lost, so it is no warning and the exit code stays 0.
[`bindings.md`](bindings.md) names the three of this release.

A term whose registry declares that its terms belong to no transport syntax is no loss either. The
B2C extension records the figures a customer was shown, and the invoice travels as the net values of
the core terms ([`b2c.md`](b2c.md)). With the registry loaded, one `info:` line per registry names
the terms that stay in the ESJ document:

```console
$ esj convert --to cii --extension b2c --out b2c.cii.xml examples/b2c-gross.esj.json
info: 4 terms of ESJ-B2C 0.1 stay in the ESJ document by design: BT-B2C-010, BT-B2C-001, BT-B2C-002, BT-B2C-003
```

A loss gets a warning and the exit code stays 0, because a person converting a document wants the
file and the list. **An automated caller that must not lose a value passes `--fail-on-loss`.** Where
the writer leaves part of the document behind (a value, a supplementary component, the `extensions`
member or a character XML cannot hold), it writes nothing, neither to `--out` nor to the standard
output. The run leaves with exit code 8. A value written by convention and a term left behind by
design are no losses and do not stop the conversion:

```console
$ esj convert --to cii --extension xrechnung --fail-on-loss --out extension.cii.xml \
    conformance/kosit/business-cases/extension/04.01a-INVOICE_ubl.xml
...
error: nothing was written: part of the document has no place in a cross industry invoice, and --fail-on-loss refuses such a conversion
$ echo $?
8
```

`--output json` carries the same list as data. The report goes to the standard output, so the
invoice needs another place, and `--out` becomes required:

```console
$ esj convert --to cii --out invoice.cii.xml --output json \
    conformance/kosit/business-cases/standard/01.01a-INVOICE_ubl.xml
{
  "input": "conformance/kosit/business-cases/standard/01.01a-INVOICE_ubl.xml",
  "detected": "ubl",
  "importer": "streaming",
  "to": "cii",
  "wrote": "a cross industry invoice",
  "out": "invoice.cii.xml",
  "bytes": 8267,
  "values": 64,
  "complete": true,
  "dropped": 0,
  "notPlaced": []
}
```

A note about a term left behind by design names its registry in a `registry` member. A conversion
that `--fail-on-loss` refused reports `"wrote": "nothing"`, `"out": null` and `"bytes": 0` beside
the list of what it would have lost, and leaves with 8.

[`cii-roundtrip.md`](../conformance/writers/cii-roundtrip.md) and
[`ubl-roundtrip.md`](../conformance/writers/ubl-roundtrip.md) measure the two writers.

| Option | What it does |
|---|---|
| `--out <file>` | write the result to this file; without it, the invoice goes to the standard output |
| `--to cii\|ubl` | write a cross industry invoice, or an OASIS UBL 2.1 Invoice or Credit Note |
| `--fail-on-loss` | write nothing and leave with exit code 8 where the target syntax has no place for part of the document |
| `--no-origin-comment` | leave out the XML comment that names ESJ at the top of the written document ([`bindings.md`](bindings.md)) |
| `--sign-key <file>`, `--sign-domain <domain>`, `--sign-selector <name>` | sign the written document in the name of a domain, as the last step; the three go together ([`signature.md`](signature.md), preview) |
| `--ubl-document invoice\|creditnote\|auto` | which UBL document to write; `auto` is the default and takes it from the invoice type code BT-3, and the run says which it wrote |

```console
$ esj convert examples/credit-note.esj.json --to ubl --out credit-note.xml --verbose
...
info: converted examples/credit-note.esj.json (ESJ, 46 values) to a UBL credit note
...
```

## Which reader reads the XML

Two readers ship, and `--importer` chooses one for every command that takes an XML input.

| Token | What it is |
|---|---|
| `streaming` | **The default.** The document is matched against the binding tables of `model/bindings/` one element at a time. The reader holds one element and the values it has produced, so an invoice of tens of megabytes costs seconds. The one element it holds is held within `--max-buffered-bytes` and `--max-buffered-elements`; `conformance/readers.md` names the one class of document that reaches them and the other reader does not. |
| `xslt` | The vendored XRechnung visualization stylesheets, whose output is mapped to semantic paths. It builds three trees of the document; `docs/deployment-measurements.md` has what that costs at size. |

They share no code. Every build measures the first against the second as its oracle. Over the 86
instances of the conformance corpus they produce the same document for 74. For the other 12 they
differ at three business terms, all three limitations of the XSLT path; `conformance/readers.md`
records them with the counts. Neither reads an ESJ input, and `esj inspect` says so on its
`Read with` line.

## validate

`esj validate` runs three checks over one input and gives one verdict.

The **syntax engine** runs the official artefacts of the profile BT-24 names over the XML exactly as
it arrived. These are the XML Schema modules of its syntax, the EN 16931 Schematron of CEN/TC 434
and the Schematron of the core invoice usage specification. They sit unmodified under `packs/` and
run as data (`esj --list-packs`, `packs/SOURCES.md`). The **semantic engine** runs the structural
layers of SPEC section 9: L1 for an ESJ input, L2 and L3 for both. Then it checks the business rules
of EN 16931-1, clause 6.4 over the business terms. [`validation.md`](validation.md) says what each
finding category means and what their answers were measured against.

The run prints both blocks, each names what it did not run, and the last line is the verdict:

```console
$ esj validate conformance/kosit/business-cases/standard/01.01a-INVOICE_ubl.xml
Answer:                    Valid e-invoice

Input:            conformance/kosit/business-cases/standard/01.01a-INVOICE_ubl.xml
Detected syntax:  UBL Invoice
Semantic model:   EN16931-1:2017+A1:2019/AC:2020
Profile:          urn:cen.eu:en16931:2017#compliant#urn:xeinkauf.de:kosit:xrechnung_3.0 (pack xrechnung/3.0.2/2026-10-12)

Syntax
  XML:                       OK
  UBL 2.1 XSD:               OK
  EN 16931 UBL Schematron:   OK
...
Semantic
  ESJ format (L1):           not checked
  Model (L2):                OK
  Cardinality (L3):          OK
  EN 16931 business rules (native, pack en16931/1.3.17): OK

EN 16931 core rules:       met
Profile rules:             met — XRechnung 3.0 (urn:cen.eu:en16931:2017#compliant#urn:xeinkauf.de:kosit:xrechnung_3.0)

VALID
$ echo $?
0
```

The two lines before the verdict say which rules the invoice meets: those of the core model of
EN 16931, and those of the profile it names. They never change the verdict or the exit code
([`validation.md`](validation.md#core-rules-and-profile-rules)).

The `Profile` line names what the document says about itself in BT-24 and the pack chosen for that
claim. The rows of the syntax block are the components of that pack, in the order of its manifest
and under the pack's own names, such as `en16931-ubl-schematron`. The components of the other syntax
go unused; `--verbose` and the JSON report print them.

A severity in the syntax block is the artefact's flag or the level the document's profile gives that
rule, never a judgement of this tool. Where the two differ, the line names both
([`validation.md`](validation.md#two-publishers-two-levels)):

```text
BR-CL-13 [information, flagged fatal by the artefact] …
```

The levels are data of the pack, from the configuration the specification publishes with its
artefacts ([`packs/SOURCES.md`](../packs/SOURCES.md), and
[`conformance/syntax/ledger.md`](../conformance/syntax/ledger.md) for what they come to).

An ESJ document was never XML, so no artefact can look at it as it stands. `esj validate` therefore
writes it into a syntax binding in memory, a cross industry invoice or, with `--via ubl`, a UBL
document, and runs the artefacts of its profile over the result. Nothing goes to disk, and the
document under test stays the ESJ one. The row names the binding it was read through:

```console
$ esj validate examples/standard-invoice.esj.json
Answer:                    Valid e-invoice

Input:            examples/standard-invoice.esj.json
Detected syntax:  ESJ
Semantic model:   EN16931-1:2017+A1:2019/AC:2020

Syntax
  not applicable (no XML)
  official artefacts over the written CII:
    CII D16B XSD:              OK
    EN 16931 CII Schematron:   OK
...
VALID
$ echo $?
0
```

Where the writer had to leave something out, the XML is not the document you handed over. The row is
then not applicable, the cause is `term-not-in-syntax`, `term-not-stated` or `element-not-in-model`,
and the run ends `INDETERMINATE`. The row runs in two cases: where the binding table states a value
for the element, and where everything left out belongs to an extension registry declaring
`"transport": "none"`. The row names that registry, and `written.byDesign` carries it
([b2c.md](b2c.md)).

A document the registry rejects leaves with exit code 1. The layer below the failure is reported as
not checked, never as passed:

```console
$ esj validate examples/invalid/unknown-term.esj.json
Answer:                    Correction needed
  - Entry missing or wrong.

Input:            examples/invalid/unknown-term.esj.json
Detected syntax:  ESJ
Semantic model:   EN16931-1:2017+A1:2019/AC:2020

Syntax
  not applicable (no XML)
  official artefacts over the written CII:
    not run (a structural layer rejected the document)

Semantic
  ESJ format (L1):           OK
  Model (L2):                1 error
    ESJ-L2-UNKNOWN-TERM [error] /BT-999: the registry of EN 16931-1:2017+A1:2019/AC:2020 does not contain BT-999
  Cardinality (L3):          not checked
  EN 16931 business rules (native, pack en16931/1.3.17): not run (a structural layer rejected the document)

EN 16931 core rules:       not decided
Profile rules:             none; the invoice names EN 16931 alone

INVALID
$ echo $?
1
```

### The business rules, checked here

The third engine checks the business rules of EN 16931-1, clause 6.4: `BR-*`, `BR-CO-*`, `BR-DEC-*`
and the code list rules `BR-CL-*`. It reads the business terms of the semantic model, not the XPath
of a syntax. So one rule decides a UBL invoice, a CII invoice and a document that was never XML
alike. [`../rules/README.md`](../rules/README.md) describes the engine and the rule language,
[`../conformance/rules/coverage.md`](../conformance/rules/coverage.md) what the pack covers, and
[`../conformance/rules/ledger.md`](../conformance/rules/ledger.md) what it was measured against.

**For an ESJ document this is the only engine that checks the business rules**: there is no XML and
no artefact. `examples/invalid/arithmetic-mismatch.esj.json` shows it, with exit code 1.

| Option | What it does |
|---|---|
| `--rules en16931` | check the EN 16931 pack this build carries — the default |
| `--rules none` | leave the business rules out |

For a very large document, `--rules none --no-syntax` is the fast path: the structural layers alone.
`--no-syntax` alone adds the business rules, linear in the number of invoice lines.

Over an XML input both engines check those rules, so one rule identifier can appear twice in one
report: once against the XML tree, once against the imported document. Neither is merged into the
other. The text form names the overlap under the native findings, and `--output json` keeps
`syntax.findings` and `rules.findings` apart. Where the core invoice usage specification levels a
rule down, the native finding of that rule is levelled the same way. The line reads
`info, fatal by the standard, levelled by the profile <identifier>`, the JSON report carries both,
and the pack itself knows no profile
([`validation.md`](validation.md#a-native-finding-is-levelled-by-the-profile-as-an-artefacts-is)).

### Choosing, replacing and leaving out the pack

| Option | What it does |
|---|---|
| `--pack <directory>` | run a pack from a directory holding a `pack.json` — the way a release newer than this build reaches the engine |
| `--pack <id>` | run one of the bundled packs, or of the pack directories, by its identity, `id/version/release` |
| `--packs <directory>` | add a pack directory, repeatable: every `<id>/<version>/<release>/pack.json` below it joins the bundled packs and is chosen by the profile of the document; also on `inspect` |
| `--no-syntax` | leave the official artefacts out and run the structural layers alone |
| `--schema-only` | run the schema of the syntax and no rule set of the official artefacts; the native rules and the layers run as always. Not with `--no-syntax` (exit 2) |
| `--as-published` | keep every finding of the artefacts at the level the artefact gives it, known defects of a pack included ([Known defects](validation.md#known-defects-of-published-rules)) |
| `--via cii\|ubl` | which syntax an ESJ input is written to for the artefacts to read; `cii` is the default |
| `--max-runtime <duration>` | how long the whole command may take over the document: `500ms`, `90s`, `5m`, or a bare number of seconds — a global switch, described under [Limits](#limits) |

A manifest writes its own identity, so a directory can call itself the release this build carries.
The `Profile:` line then reads `supplied with --pack`, and `syntax.pack.source` says `supplied`. A
pack of a pack directory is named with the directory it was read from, as in
`(pack peppol-bis-billing/3.0/3.0.22, from /home/me/esj-packs/peppol-bis-billing/3.0/3.0.22)`. Its
`syntax.pack.source` says `directory`, with the directory in `syntax.pack.location`.

`ESJ_PACKS` names pack directories as a path list, `:` between entries (`;` on Windows), before
those of `--packs`. Nothing is fetched at run time. The run refuses three cases with exit code 2 and
names what collides ([`validation.md`](validation.md#packs-made-on-this-machine)): a directory that
does not exist, a pack there with the identity of a bundled one, or a document whose profile a pack
there and another pack both recognize. Releases of one pack, same id and version, do not collide:
the newest release wins (3.1.0 before 3.0.22, 3.0.10 after 3.0.9), and
`--pack <id/version/release>` takes another.

`--no-syntax` leaves a component of the complete check out, so the run reaches no verdict: exit code
9, and `syntax-binding (skipped-by-caller)` in the last line and in `reasons`. `--schema-only`
leaves the rules of the profile out: exit code 9 and `profile-rules (skipped-by-caller)`, or exit
code 1 where the schema refuses the document
([`validation.md`](validation.md#--no-syntax---schema-only-and---rules)).

`--max-runtime` is one number over the whole command. The clock starts before anything is opened,
and each step runs inside what is left. A run that reaches it while it is still deciding leaves with
**exit code 7 and no report at all**, never with a verdict of invalid. A document the tool gave up
on is not a document it rejected. The message names the step the time ran out in. Where that step is
the official artefacts, it names both numbers: the whole command's, and what was left once the
document had been read. A deadline met while the `--report` file is drawn gives up the file only
([The report](#the-report)).

```console
$ esj validate --max-runtime 1ms conformance/kosit/business-cases/standard/01.01a-INVOICE_ubl.xml
...
$ echo $?
7
```

#### When a profile brings no rules with it

BT-24 chooses the pack. Under the rows, the run prints which of three outcomes it met, and a
pipeline has to tell them apart:

```text
  the profile names EN 16931 alone: the EN 16931 artefacts ran, and they hold all of its rules
```

```text
  this pack has no rules for the specification the profile names beyond EN 16931: the EN 16931
  artefacts ran, the rules of that specification did not
```

```text
  no rule set of this pack applies to this profile: schema validation only
```

Where a recipe of this build brings the rules of the profile, one more line says how to get them:

```text
  the rules of this profile are published under terms that allow no redistribution; esj packs
  fetch peppol-bis-billing-3.0.22 --into <directory> makes their pack on this machine, and
  --packs <directory> or ESJ_PACKS adds it
```

The first is `VALID` with exit 0. The second and the third are `INDETERMINATE` with exit 9 and the
cause `no-rules-for-profile`. The second holds for a specification that restricts EN 16931
(`#compliant#`) and for one that extends it (`#conformant#`). All three set `syntax.profileRulesSkipped` and put `profile-rules` in
`notChecked` ([`validation.md`](validation.md#when-a-profile-brings-no-rules-with-it)).

Where BT-24 names an extension (`#conformant#`) and no pack of this run carries its rules, one more
line follows, and the findings against the core model are listed as warnings:

```text
  this build has no rules for the extension the invoice names in BT-24, so the verdict is open: the
  findings against the core model are listed as warnings and do not decide
```

The verdict is `INDETERMINATE` with exit 9, whatever the core rules found. The last line adds how
many findings do not decide. An extension may relax rules of the standard, and this build cannot
tell which. A document that does not parse or that its schema refuses is still `INVALID`. To ask
strictly for the core model, name the pack: `esj validate --pack xrechnung/3.0.2/2026-10-12
invoice.xml` decides as before. To have the extension judged, bring a pack with its rules through
`--packs` ([`validation.md`](validation.md#when-a-profile-brings-no-rules-with-it)).

An XML invoice that names another edition of the standard (`urn:cen.eu:en16931:2026`) gets the same
verdict and a line of its own. Its schema is that of another release, so a schema error is a warning
there too.

### The JSON report

`--output json` writes the same report as an object for a program:

```console
$ esj validate examples/invalid/unknown-term.esj.json --output json
{
  "input": "examples/invalid/unknown-term.esj.json",
  "detected": "esj",
  "semanticModel": "EN16931-1:2017+A1:2019/AC:2020",
  "container": null,
  "checks": null,
  "invoice": {
    "checked": true,
    "ok": false,
    "reason": "layer-error"
  },
  "xml": null,
  "syntax": {
    "checked": false,
    "ok": null,
    "reason": "not applicable (no XML)",
    "customizationId": null,
    "pack": null,
    "profileNote": null,
    "profileRulesSkipped": false,
    "ran": [],
    "skipped": [],
    "findings": []
  },
  "written": {
    "required": true,
    "checked": false,
    "target": "CII",
    "reason": "not run (a structural layer rejected the document)",
...
  "layers": {
    "l1": {
      "checked": true,
      "ok": true,
      "findings": []
    },
    "l2": {
      "checked": true,
      "ok": false,
      "findings": [
        {
          "path": "/BT-999",
          "subject": "BT-999",
          "code": "ESJ-L2-UNKNOWN-TERM",
          "severity": "error",
          "message": "the registry of EN 16931-1:2017+A1:2019/AC:2020 does not contain BT-999"
        }
      ]
    },
    "l3": {
      "checked": false,
      "ok": null,
      "findings": []
    }
  },
  "rules": {
    "checked": false,
    "ok": null,
    "reason": "not run (a structural layer rejected the document)",
    "pack": null,
    "findings": []
  },
  "notChecked": [
    "cardinality-l3",
    "business-rules",
    "written-syntax"
  ],
  "reasons": [],
  "warnings": [],
  "information": [],
  "conformance": {
    "core": "not-decided",
    "profile": {
      "id": "urn:cen.eu:en16931:2017",
      "name": null,
      "status": "none"
    }
  },
  "verdict": "INVALID",
  "answer": {
    "kind": "correction",
    "headline": {
      "de": "Berichtigung nötig",
      "en": "Correction needed"
    },
...
  }
}
```

`answer` is the answer for the person who received the invoice, with its points and their texts
in German and English ([`answer.md`](answer.md)). It follows from the report and does not change
the verdict.

`conformance` says which rules the invoice meets, beside the verdict and without changing it
([`validation.md`](validation.md#core-rules-and-profile-rules)). `core` is `met`, `violated` or
`not-decided` for the rules of the core model of EN 16931. `profile.status` is `met`, `violated`,
`not-decided`, or `none` where BT-24 names EN 16931 alone; `profile.id` is BT-24, `profile.name`
the name a pack gives it or `null`. A run a limit stopped writes `"conformance": null`.

`invoice` is the verdict on the document, apart from `container`:

- `checked` says whether the rules of EN 16931 were the question asked of it.
- `ok` is the answer, and `null` where they were not. It is `null` as well for a run that found
  nothing fatal and did not perform the whole check, the `INDETERMINATE` line. `ok: true` means
  completely checked, nothing fatal found.
- `reason` names, where the answer is no, which of `profile-not-en16931`, `xml-encoding`,
  `layer-error`, `syntax-finding` and `rule-finding` it was. `rule-finding` is a business rule of EN
  16931 the native pack faulted at the level the verdict counts it at.

A container that is wrong about the invoice it carries says nothing about the invoice. `syntax`,
`written.syntax`, `rules`, `layers.l1`, `layers.l2` and `layers.l3` each carry `checked`, whether
that check ran, and `ok`, with three answers: `true`, `false`, and `null` where the check did not
run. `ok` is `null` again where a layer ran over less than the whole document; the text form writes
that row as `no verdict`. In that second case `reasons` names the cause, not the layer's own
findings. An extension path no loaded registry describes leaves the finding on `l2` and leaves `l3`
nothing to count, so both are `null` while only one says why. For an XML input, `l2` or `l3` may be
`false` beside a verdict of `VALID`: the layer says what the ESJ document lacks, and the official
check of the profile accepted the invoice
([`validation.md`](validation.md#the-complete-check)).

Each finding of a layer carries `path`, `code`, `severity`, `message` and `subject`. `subject` is
always a string, and `""` where the finding names nothing beyond its path. It names:

- for layer L1, the member access the reader met the problem at;
- for a model finding, the identifier of the segment that is unknown or breaks the index rule, the
  term whose group chain is wrong, or the component that is missing or not allowed;
- for a cardinality finding, the term or group it is about. A missing mandatory term is reported at
  the path of the instance that lacks it, so `subject` names the term (specification, section 9.5).

`notChecked` lists the same as stable tokens:

- `format-l1` for an XML input, which the importer reads instead of ESJ bytes;
- `model-l2` and `cardinality-l3` where the layer above ended the run before them, and where they
  ran and could not measure what they were asked to;
- `business-rules` where the native rule engine did not run: `--rules none`, a document a structural
  layer rejected, or a model layer that measured nothing. The token is about that engine alone:
  where `syntax.ran` names an EN 16931 Schematron component that did not stop, the artefact checked
  those rules;
- `profile-rules` where the profile the document names left a rule set of the pack out ([When a
  profile brings no rules with it](#when-a-profile-brings-no-rules-with-it));
- `syntax-binding` for an XML input whose binding was not checked: `--no-syntax` or `esj inspect`;
- `written-syntax` for an ESJ input the artefacts did not reach.

`written` is that last row as data, present whatever the input was. `required` says whether this
input needed it, `target` names the binding the document was written through, and `syntax` is the
object described above, read from different bytes.

`reasons` is the sharper list, and the verdict turns on it. It names the components of the
**complete check** for this kind of input that did not run or did not complete. Each carries a
`component` token and a `cause` from the closed vocabulary of
[`validation.md`](validation.md#verdict-and-exit-code). It is non-empty where `verdict` is
`INDETERMINATE`. `notChecked` is the longer list: everything this run did not look at or could not
measure, including what there was nothing to look at. It says nothing about why.

Where the native rule engine ran, `rules` carries the pack it ran (`id` and `version`) and
`findings`, one entry per thing a rule of this project said:

```json
{
  "engine": "native",
  "category": "EN-BR",
  "severity": "fatal",
  "flag": "fatal",
  "code": "BR-CO-10",
  "message": "The sum of the invoice line net amounts (BT-131) is 314.86, and the sum of invoice line net amount (BT-106) at /BG-22/BT-106 carries 315.86.",
  "paths": ["/BG-22/BT-106", "/BG-25/*/BT-131"],
  "packId": "en16931",
  "packVersion": "1.3.17"
}
```

`paths` lists where the rule looked, in the order it looked. A value read once appears as its own
path; a value read as an aggregate appears as the pattern it was summed over. The message is this
project's own English, never a translation of a published assertion. `flag` is the level the rule
declares, `severity` the one the verdict is made on.

Where the syntax engine ran, `syntax` carries:

- the customization identifier the document named;
- the pack chosen for it, with `source` (`bundled`, `supplied` for `--pack <directory>`, or
  `directory` for a pack directory) and `location`, the directory it was read from, `null` for a
  bundled pack;
- `profileNote` and `profileRulesSkipped`: the sentence for a person, the same fact for a program;
- `coreFindingsOpen`, at the top level and only where it is `true`: BT-24 names an extension or an
  edition of EN 16931 this run has no rules for, so the findings against the core model are listed as warnings and do not
  decide ([`validation.md`](validation.md#when-a-profile-brings-no-rules-with-it)). A missing member
  means `false`;
- `ran` and `skipped`: every component of the pack with the reason each one did not run, and whether
  a component that ran `stopped` over the document;
- `findings`, one entry per thing an artefact said:

```json
{
  "engine": "schematron",
  "category": "EN-BR",
  "severity": "fatal",
  "flag": "fatal",
  "code": "BR-CO-16",
  "message": "[BR-CO-16]-Amount due for payment (BT-115) = …",
  "location": "/*:Invoice[namespace-uri()='urn:oasis:names:specification:ubl:schema:xsd:Invoice-2'][1]/*:LegalMonetaryTotal[namespace-uri()='urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2'][1]",
  "line": null,
  "column": null,
  "packId": "xrechnung",
  "packVersion": "3.0.2",
  "packRelease": "2026-10-12",
  "component": "en16931-ubl-schematron"
}
```

`severity` is the level the profile of the document gives that rule, and the verdict is made on it.
`flag` is the level the artefact itself set; compare it with another tool running the same artefact.
A finding the pack names as a known defect of the published rule carries one more member, and its
`severity` is `warning` unless `--as-published` was given
([`validation.md`](validation.md#known-defects-of-published-rules)):

```json
"knownDefect": {
  "issue": "https://github.com/ConnectingEurope/eInvoicing-EN16931/issues/532",
  "note": "EN 16931-1 lets Greece use the prefix EL, and this release of the rule refuses it",
  "text": "The published rule is wrong here: EN 16931-1 lets Greece use the prefix EL, and this release of the rule refuses it (https://github.com/ConnectingEurope/eInvoicing-EN16931/issues/532). A validator that runs it unchanged refuses this invoice."
}
```

`message` and `location` are the artefact's own text, normalized in whitespace and otherwise
untouched. `code` is the rule identifier its publisher gave it. This page shortens the message
above, because a rule set's words travel under its own licence; a run prints them in full. The
`pack*` and `component` fields travel with every finding, so a report still means something after
the pack is replaced. `line` and `column` are `null` where the artefact reported none.

Two codes are not a publisher's. `XSD-INVALID` stands for a schema message that named no validity
constraint. `ARTEFACT-STOPPED` stands for a rule set that stopped over the document instead of
finishing; an amount no arithmetic of the artefact can carry is the case that happens. It is fatal:
a rule set that did not finish has checked nothing, and its component is in `syntax.ran` with
`stopped` set to `true`. The native rule engine still answers over such a document, so the two
blocks can read very differently. A pack that will not *compile* leaves with exit code 2.

The sentence of a schema finding is the platform's, in the language the process runs in. The `esj`
command fixes that to English; a program that embeds the library sets the locale of its own process.
No form carries a duration. You compare, diff and check in a report of this tool, so it says what
the document decides and never what the machine was doing at the time. `--verbose` prints what each
artefact cost on the error stream.

`warnings` carries the content that could not be brought into the document, one entry per distinct
note with the number of times it was made. The distance between the source syntax and EN 16931
itself is an information-level note in `information`, an array of the same shape. Such a distance is
a supplementary component the standard does not give that term, or an element that was empty to
begin with. The printed lines say the same in a `Conversion:` line, and print none where there is
nothing to report. Notes are counted instead of values, because one note can stand for a whole
subtree the importer skipped. An empty note list is the absence of an observation, not a claim that
everything reached the document.

Each layer gates the next. An L1 error ends the run, and the later layers are reported as not
checked, never as passed. L2 gates L3 the same way; `--level l2` asks for the model layer alone. The
rule sets do not run over a document that fails the schema of its syntax; their rows say `skipped`
with the reason. Every check cuts its own list of findings at 20 lines and says how many it left
out. The count on the row above is never cut, and `--output json` carries every finding.

`--verbose` does five things on the error stream, in every command and not only in `esj convert`. It
says what was detected and how long the run took. It shows the importer's information-level notes,
which are otherwise silent. It lists every warning and every finding instead of the first 20 of
each. It prints what each artefact of the pack cost to compile and to run. For a PDF, it prints the
records the PDF library writes about a damaged object structure, which go nowhere without it
(`docs/pdf-input.md`).

### The report

`--report` writes the whole run as one file to keep. It opens with the answer for the person who
received the invoice and all its points, one line of what the invoice is, and what was checked.
The invoice follows. The technical report comes last: what was judged with its digests, the packs
that judged it, the check table and the findings. In the HTML form it is folded under *Technischer
Prüfbericht*; in the PDF form it starts on a page of its own, *Technischer Anhang*
([`answer.md`](answer.md)). Both forms open with the same card: the symbol and the headline of
the answer on a panel in its colour, the points under it. The foot of every page of the PDF, and
the title of the HTML page, name the file without its folders; the technical part names the input
whole.

```console
$ esj validate conformance/pdf/factur-x.pdf --report report.html
...
Container:        OK
Invoice:          VALID
Pages:            NOT COMPARED (the pages carry no text)
$ echo $?
0
$ esj validate examples/standard-invoice.esj.json --report-lang en \
    --report-time 2026-09-21T08:00:00Z --report proof.pdf
...
VALID
```

| Option | What it does |
|---|---|
| `--report <file.html\|file.pdf>` | write the report; the name says the form. A [`--max-runtime`](#limits) met while the file is being drawn gives up the file and not the verdict, with a line that says so |
| `--report -` | write it to the standard output; the lines a person reads then go to the error stream, and `--output json` is refused |
| `--report-format <html\|pdf>` | the form where no name says it, as for `--report -`; where the name says one, this must say the same or the run is refused with exit 2 — a file called `.html` never holds a PDF |
| `--report-lang <de\|en>` | the language of this report's own words and of the invoice in it; what a check, a pack or a rule of somebody else's is called travels from the run and is printed as it stands. Default: `de` |
| `--report-page <A4\|LETTER>` | the paper the PDF report is laid out for, its own pages and the invoice pages after them alike. Default: `A4` |
| `--report-time <moment>` | print this moment, exactly as written; without it the report names none |
| `--no-invoice` | leave the rendered invoice out |

The printed lines are the same with and without `--report`. The exit code is not, where the report
was not delivered. A destination that cannot be written and a report given up on the deadline both
leave with exit code 6, the output that was not written in full. An invalid verdict keeps code 1,
because code 0 says the caller received everything it asked for. The HTML form carries the invoice
in a sandboxed `iframe` written with `srcdoc`, which keeps the vendored KoSIT style sheet and script
off the report around it ([`rendering.md`](rendering.md)). Printing it cuts the invoice off at the
frame. The PDF form sets the invoice after the report as pages of the same file instead, in the
generic layout: a report is a proof, not a letter. Attachments of the invoice travel inside either
file. [`validation.md`](validation.md#the-report) says what the report commits to, row by row.

The file is bounded. It holds at most 200 findings per block, the heaviest first, so a cut never
hides an error behind warnings. Any one text holds at most 2000 characters, with the remainder
counted. The HTML form writes the whole rendering into one attribute. So it leaves out a rendering
that would run past 2 million characters, measured on the document before anything is rendered. A
rendering that does not fit in the page does not fit in the heap either. A report that lost the
verdict to a heap exhaustion is worse than one without a picture. The PDF form has pages and carries
the rendering. `--output json` carries every finding in full.

### The signature of the file

`--check-signature` also asks which domain signed the XML, whether a byte of it was changed since, and
where it is not signed, whether the seller's domain says that every invoice is. The answer stands
under the verdict, in `--output json` as the member `signature`, and in the report. The verdict stays
as it is. A doubt turns exit code 0 into 10; every other code wins over it. This is the one option of
`esj validate` that asks a network, and it asks only the DNS. [`signature.md`](signature.md) says how
to read the answer. The check is a preview.

| Option | What it does |
|---|---|
| `--check-signature` | check the domain signature; an ESJ document carries none and is refused with exit code 2 |
| `--received <day>` | the day the invoice arrived, for example `2027-02-01`, which decides whether it should be signed. Default: today |
| `--dns-server <ip[:port]>` | ask this DNS server instead of those of `/etc/resolv.conf` |

## Hybrid invoices (PDF)

Every command that takes an input takes a ZUGFeRD or Factur-X invoice, a PDF with the electronic
invoice attached to it. The tool recognizes the file by its `%PDF-` header and takes out the
attachment whose bytes spell an invoice. From there the run is the one it would have been if that
XML had been the file. The run reports what the container had to say beside it and never mixes the
two:

```console
$ esj validate conformance/pdf/factur-x.pdf
Answer:                    Valid e-invoice
  No readable text in the PDF, values not compared.

Input:            conformance/pdf/factur-x.pdf
Detected:         PDF (hybrid invoice container)
Embedded invoice: "factur-x.xml" (CII, 9622 bytes declared), position 1
Profile:          XRECHNUNG (the XMP packet declares "XRECHNUNG")

Container
  PDF structure              OK
  PDF/A-3 declared           yes, PDF/A-3B — declared, not validated
  Associated file (/AF)      OK (AFRelationship "Alternative")
  Factur-X XMP metadata      OK
  Embedded file params       OK

esj checks
  not compared: the pages carry no text

Detected syntax:  CII
Semantic model:   EN16931-1:2017+A1:2019/AC:2020
Profile:          urn:cen.eu:en16931:2017#compliant#urn:xeinkauf.de:kosit:xrechnung_3.0 (pack xrechnung/3.0.2/2026-10-12)

Syntax
  XML:                       OK
  CII D16B XSD:              OK
  EN 16931 CII Schematron:   OK
...

Semantic
  ESJ format (L1):           not checked
  Model (L2):                OK
  Cardinality (L3):          OK
  EN 16931 business rules (native, pack en16931/1.3.17): OK

EN 16931 core rules:       met
Profile rules:             met — XRechnung 3.0 (urn:cen.eu:en16931:2017#compliant#urn:xeinkauf.de:kosit:xrechnung_3.0)

VALID

Container:        OK
Invoice:          VALID
Pages:            NOT COMPARED (the pages carry no text)
$ echo $?
0
```

The page of this example is empty, so the esj checks have nothing to compare
([below](#does-the-page-show-the-invoice)).

The checks of the container are structural. They cover the embedded files name tree, the associated
files array, the embedded file dictionary, and the XMP packet with the Factur-X extension schema,
including whether it agrees with the attachment and with BT-24. **PDF/A conformance is none of
them**; only [`--verapdf`](#validating-the-pdfa-claim) validates it, with a validator you name.

The two verdicts stay apart, and either one failing is exit code 1. `--output json` carries them as
`container.ok` and `invoice.checked` with `invoice.ok`. A layer that did not run has not failed:
`invoice.reason` says what kept it from running or made it fail ([above](#the-json-report)).

**No invoice is read off the page.** A PDF whose invoice exists only as printed text carries no
structured invoice; the run says so, with exit code 2.

| What the file is | What happens | Code |
|---|---|---|
| one attachment whose bytes spell an invoice | it is read | 0, 1, 7 or 9 |
| that invoice is a MINIMUM or BASIC WL profile | read, and not checked against EN 16931 | 1 |
| several that could be the invoice, and none named | refused, with the list and the two switches that name one | 2 |
| several that could be the invoice, one named | read, with `PDF-EMBEDDED-SEVERAL` naming the others | 0, 1, 7 or 9 |
| two attachments of one name, named with `--attachment` | refused; `--attachment-index <position>` names one | 2 |
| a name that leads to two files — a key the name tree lists twice, or a file specification holding two streams — and one of them could be the invoice, none named | refused like several candidates, both listed with the name they share | 2 |
| the same, one named with `--attachment-index` | read, with `PDF-EMBEDDED-DUPLICATE-NAME` (an error): `Container: INVALID` | 1 or 7 |
| a name that leads to two files, neither of which could be the invoice (two enclosures) | the invoice is read, with `PDF-EMBEDDED-DUPLICATE-NAME` (an error): `Container: INVALID` | 1 or 7 |
| an invoice a page refers to — a file attachment annotation, the associated files array of the page or of an annotation — beside the one the name tree lists | counted among the candidates, its place named, with `PDF-EMBEDDED-NOT-IN-TREE` | 2 |
| `--attachment` and `--attachment-index` naming two different attachments | refused | 2 |
| an XML attachment whose root element is beyond the window, declared `/Alternative`, `/Data`, `/Source` or nothing | counted among the candidates, with `PDF-EMBEDDED-UNDETERMINED` | 2 |
| the same, declared `/Supplement` or `/Unspecified`, beside exactly one invoice | left alone, with `PDF-EMBEDDED-UNDETERMINED` | 0, 1, 7 or 9 |
| the only attachment, and its root element beyond the window | refused as not established, naming the two switches that read it anyway | 2 |
| an attachment this reader cannot decode, declared `/Supplement` or `/Unspecified` | left alone, with `PDF-EMBEDDED-UNREADABLE` | 0, 1, 7 or 9 |
| an attachment this reader cannot decode, declared `/Alternative`, `/Data`, `/Source` or nothing | counted among the candidates, with `PDF-EMBEDDED-UNREADABLE` | 2 |
| an object stream or a cross-reference stream that decodes past `--max-pdf-bytes`, that this reader cannot measure, or that declares with the others more objects than the container may | refused before the library decodes it, with no verdict | 7 |
| none | `the PDF contains no structured invoice representation` | 2 |
| a ZUGFeRD 1.0 invoice, root `CrossIndustryDocument` | refused as unsupported; `esj extract` hands out its XML (exit 0) | 4 |
| encrypted | refused wherever the parse sees the declaration; this tool never decrypts and takes no password, so a file that hides it is read as an ordinary container whose streams stay ciphertext and are reported as unreadable | 2 |
| broken, truncated, or a `/Predictor` stage declaring values this format does not define | refused as malformed, before the row length is computed | 2 |
| larger than a bound of this run | refused, naming the bound and the switch | 7 |

`esj diff` applies `--attachment <name>` to both of its inputs. Nothing in a PDF makes a name
unique. So `--attachment` refuses a name that two attachments carry: the name a file specification
gives, or a key under which the name tree lists two files. `extract --list` ends the line of such an
attachment with `one of 2 files the name tree lists under "…"`. `--attachment-index <position>`
names one by the position the listing prints, counted from one. It is the one selector the file
cannot influence. Given both, the position selects and the name is checked against it. The listing
names a file a page refers to, instead of the name tree, with its place:
`not in the name tree: a file attachment annotation on page 1`
([`pdf-input.md`](pdf-input.md#where-the-invoice-may-lie-and-what-counts-as-one)). Where several
attachments could be the invoice and you named one, `PDF-EMBEDDED-SEVERAL` names the others at
warning level. The `Embedded invoice:` line, `container.attachmentIndex` and `"selected": true` say
which one the verdict is about. Where the *only* attachment is undetermined, the refusal says that
what the file holds was not established; either selector reads it anyway.

**MINIMUM and BASIC WL are not EN 16931 invoices**: they carry no invoice line. `esj validate` reads
such a file, reports the container and says
`profile MINIMUM: not an EN 16931 invoice — EN 16931 validation not applicable`. It writes
`Invoice: NOT CHECKED (profile MINIMUM)` instead of `INVALID` and **leaves with exit code 1**. In
`--output json` that is `invoice.checked: false` and `invoice.ok: null` with
`invoice.reason: "profile-not-en16931"`. BASIC, EN 16931, EXTENDED and XRECHNUNG go down the
ordinary path; the rules of each are in [`validation.md`](validation.md#zugferd-and-factur-x).
ZUGFeRD 1.0 is refused, not read: its root element is `CrossIndustryDocument` and it is no binding
of EN 16931. Exit code 4 keeps that apart from the codes that say something about the document.
Only `esj extract` takes it: it hands out the XML as it is.

### Does the page show the invoice

The block `esj checks` looks for the IBAN, the number, the dates, the totals and the VAT of the
embedded invoice in the text of the pages:

```console
$ esj validate dist/pages/differs.pdf
...
esj checks
  IBAN                       DE79 0000 0000 1234 5678 90: not in the PDF
    PAGE-IBAN-OTHER [warning] the IBAN of the invoice, DE79 0000 0000 1234 5678 90, is not in the text of the pages; the pages name another account, DE89 3704 0044 0532 0130 00
  invoice number             123456XX: page 1
  invoice date               2016-04-04: page 1
...
VALID

Container:        OK
Invoice:          VALID
Pages:            MISMATCH (not in the PDF: IBAN, total without VAT, total with VAT, amount due, VAT total)
$ echo $?
0
```

The dates are the invoice date, the delivery date, both days of the invoicing period and the due date.
A page seldom prints the due date; where it names a payment period in days instead, the row reads
`page 1, as 30 days from the invoice date`. A due date at the end of a cash discount the page extends
is `PAGE-DUE-DATE-DISCOUNT` ([`page-checks.md`](page-checks.md#the-due-date)). A delivery date the page
names by its month reads `page 1, as its month`, one in a range of dates `page 1, in a range of dates`.
On pages that name no other date, the delivery date and the period are `not compared` and weigh
nothing ([`page-checks.md`](page-checks.md#the-time-of-supply)). Where a value is missing and the
page says what stands in its place — a date behind its label or below a column head, an invoice
number behind its label — a line `in the PDF: 2026-05-15` follows the row, and the finding names it
([`page-checks.md`](page-checks.md#what-the-page-names-instead)).

A missing account, amount or invoice number is a warning; a missing date or VAT rate is
information, a small difference for the answer. **The verdict, the container and the exit code
stay.** The line `Pages:`
stands there on a mismatch, and where the IBAN, the total with VAT or the amount due was not compared:
`NOT COMPARED (IBAN: …)` with the reason. Without that line the pages match.

| Option | |
|---|---|
| `--no-page-check` | leave the checks out, and the pages unread; for `validate`, `view` and `embed` |
| `--marked <file.pdf>` | also write a copy of the pages with a green box around every value found; it carries no invoice and no attachment. It needs a name of its own, not the one of the invoice or of `--report`. A copy that was not written leaves exit code 6 unless the verdict is INVALID |

`--output json` has them as `checks`, with the place of every value, and `null` for an input that is
no PDF. [`page-checks.md`](page-checks.md) is the reference: every spelling a value is found in,
what stays unnoticed, the JSON, the bounds.

### The answer for the person who received the invoice

Every run also gives one of six answers: *Valid e-invoice*, *Check n points*, *Correction
needed*, *Possible fraud*, *No e-invoice* or *Partly checked*. It is derived from the verdict and
the other checks and changes neither the verdict nor the exit code. The text output starts with
it, with its points and each small difference between PDF and data under it, before `Input:`;
the verdict stays the last line:

```text
Answer:                    Valid e-invoice
  small difference: Different delivery date. PDF: 2026-01-31. Data: 2026-01-30.

Input:            invoice.pdf
...
VALID
```

`--output json` has it as `answer`, with its points, its small differences as `remarks` and every
text in `de` and `en`
([`answer.md`](answer.md) has the table and the members). A file that is refused (exit code 2, 4 or 7)
prints one object with `answer` and `error`, the message that also goes to the error stream.

| Option | |
|---|---|
| `--badge <file.svg>` | also write the answer as a small SVG picture. It is written whatever the verdict, and also for a file without an e-invoice. It needs a name of its own, not `-` and not the one of the invoice, of `--report` or of `--marked`. A picture that was not written leaves exit code 6 unless the verdict is INVALID |
| `--badge-lang de\|en` | the language of the badge. Default: the language of `--report-lang` |
| `--badge-dark` | draw the badge for a dark ground |

The answer is a preview.

### Validating the PDF/A claim

`PDF/A-3 declared` is read out of the XMP packet, and nothing in this build checks it. `--verapdf`
closes that gap with a veraPDF installation of your own, which this project never bundles or
downloads: the directory it was installed into, or its executable.

```text
$ esj validate invoice.pdf --verapdf /opt/verapdf
  PDF/A-3 declared           yes, PDF/A-3B — veraPDF 1.30.2, "PDF/A-3B validation profile": PASS
```

The validator runs as a process of its own inside `--max-runtime`. The row carries its version, the
profile it ran and its verdict; `--output json` carries the same under `pdfaValidator`, beside
`pdfa.validated`. A file it rejects is a container that is wrong about itself: `Container: INVALID`,
exit code 1. A validator you asked for that could not run leaves with 2, or with 7 where the clock
ran out, and never with `VALID`. Without the switch the row reads `declared, not validated` and has
no part in the verdict. veraPDF reads the input as it came. Use veraPDF 1.30.2 or later, 1.31.71 or
later on its development line
([advisories](https://github.com/veraPDF/veraPDF-validation/security/advisories) of earlier
releases). Cap its heap with `JAVA_OPTS`, which it inherits (`JAVA_OPTS=-Xmx1g`). The switch is also
on [`embed`](#embed) and `render --embed cii`.

### The container in `--output json`

The JSON report carries the container under `container`, which is `null` for every input that was
not a PDF. `detected` still names the syntax of the invoice that was read:

```console
$ esj validate conformance/pdf/factur-x.pdf --output json
{
  "input": "conformance/pdf/factur-x.pdf",
  "detected": "cii",
  "semanticModel": "EN16931-1:2017+A1:2019/AC:2020",
  "container": {
    "ok": true,
    "attachment": "factur-x.xml",
    "attachmentIndex": 1,
    "kind": "CII",
    "profile": "XRECHNUNG",
    "en16931Invoice": true,
    "pdfa": {
      "declared": "PDF/A-3B",
      "part": 3,
      "conformance": "B",
      "validated": false
    },
    "pdfaValidator": null,
    "facturX": {
      "namespace": "urn:factur-x:pdfa:CrossIndustryDocument:invoice:1p0#",
      "documentType": "INVOICE",
      "documentFileName": "factur-x.xml",
      "version": "1.0",
      "conformanceLevel": "XRECHNUNG"
    },
    "findings": [
      {
        "category": "PDF-STRUCTURE",
        "code": "PDF-STRUCTURE-PDFA",
        "severity": "info",
        "message": "the file declares PDF/A-3B; this is the declaration as the file writes it, and conformance to it was not validated"
      }
    ],
    "attachments": [
      {
        "position": 1,
        "selected": true,
        "name": "factur-x.xml",
        "kind": "CII",
        "invoice": true,
        "root": "{urn:un:unece:uncefact:data:standard:CrossIndustryInvoice:100}CrossIndustryInvoice",
        "mediaType": "text/xml",
        "declaredSize": 9622,
        "relationship": "Alternative",
        "associated": true
      }
    ]
  },
...
```

`ok` is the container verdict and nothing else. It is `false` where a `PDF-*` finding of error
severity was made, and silent about the invoice, which `invoice` answers on its own. `attachment`,
`attachmentIndex` and `kind` name the attachment the run was about. They are `null` where a command
reported a container without reading an invoice out of it. `profile` is the profile as the report
settled it, and `en16931Invoice` says whether the rules of the standard apply.

`pdfa` is what the file declares about itself, with `validated: false` in the object. `facturX` is
the extension schema of the XMP packet, property by property; its namespace says whether the file
was written as Factur-X or as ZUGFeRD 2.0. `findings` carries the `PDF-*` codes of
[`pdf-input.md`](pdf-input.md). `attachments` lists everything the container carries. `selected`
marks the one the verdict is about, and `kind` and `root` say what its bytes were. `name`,
`mediaType`, `declaredSize` and `relationship` say what the file claims, never believed.

### extract

`esj extract` hands back the bytes of the attachment, unchanged. `--list` says what the container
carries instead:

```console
$ esj extract conformance/pdf/factur-x.pdf --list
Input:        conformance/pdf/factur-x.pdf
Attachments:  1
  1  "factur-x.xml" (CII, 9622 bytes declared), media type "text/xml", AFRelationship "Alternative", in /AF
```

The first bytes of each attachment decide its classification, and nothing else does. An attachment
called `factur-x.xml` that holds a UBL invoice is listed as a UBL invoice, and the disagreement is a
finding. The declared size is what the file claims, not what was measured.

Without `--list` the attachment goes to the standard output, or to the file `--out` names:

```console
$ esj extract conformance/pdf/factur-x.pdf
<?xml version="1.0" encoding="UTF-8"?>
...
```

**The name of an attachment is never used as a file name.** An attacker controls it: path
separators, `..`, a misleading double extension, control characters (`SPEC.md`, section 12.5). So
`esj extract` writes to the standard output or to the path `--out` names, and nowhere else. That
path is yours, and the tool writes it like any other file: it follows a symbolic link there.

`esj inspect` shows the same facts about the container as part of its page, before the usual summary
of the invoice. Where several attachments could be the invoice and none was named, it prints that
block and nothing else, leaves with exit code 2 and puts the refusal on the error stream.
`esj extract --list` lists the same attachments with exit code 0.

## Encoding: repair is not validation

An XML document declares the encoding of its own bytes, and the two sometimes disagree.
`esj validate` is always strict: its verdict is about the bytes it was handed. Bytes not written in
the encoding they declare are a fatal syntax finding, category `XML`, code `XML-ENCODING`, naming
what was declared and what the bytes are. The layers below are reported as not checked. The syntax
block opens with the row `XML bytes` and the finding under it, the row below it is `XML`, and the
exit code is 1. `--output json` carries the first as `xml.ok` and `xml.findings` and the second
under `syntax`.

`--after-repair` runs the checks a second time on the recoded bytes, under a heading of its own. The
verdict line and the exit code stay those of the original bytes. Every other command recodes,
whichever reader `--importer` chose, from UTF-8, UTF-16, ISO-8859-1 and Windows-1252 only. It prints
one line on the error stream and records the note `ENCODING_REPAIRED`, which `esj inspect` and
`--output json` show:

```text
warning: invoice.xml: encoding repaired: declared UTF-8, read as ISO-8859-1; esj validate is strict about this and --strict makes every command so
```

A repair is not a loss and is not counted as one. `--strict` turns it off for every command, which
then leaves with exit code 2 and the reason. No command, in either mode, reads bytes that decode
neither in the declared charset nor in one of the four: exit code 2 naming the charset,
`XML-ENCODING` under `esj validate`.

## render

`esj render` writes an invoice as a PDF, with `--html` as one self-contained HTML page, or with
`--text` as plain text for a terminal. The input is any of the three syntaxes, or a PDF carrying
one.

| Option | |
|---|---|
| `--out <file\|->` | where the rendering goes; required |
| `--html` | one self-contained HTML page instead of a PDF |
| `--text` | plain text instead of a PDF ([below](#the-invoice-as-text)) |
| `--width <columns>` | with `--text`, how many characters a line takes, 40 to 1000. Default: `COLUMNS` where it is 60 or more, otherwise 100 |
| `--lang de\|en` | language of the labels, the date picture and the decimal separator, not of the invoice. Default `de` |
| `--page A4\|LETTER` | the paper the PDF is laid out for; the HTML page has none. Default `A4` |
| `--layout generic\|letter` | the page layout of the PDF ([`rendering.md`](rendering.md#two-layouts)); without it the template decides, and where it says nothing, or there is none, the PDF is the letter. PDF only |
| `--template <file>` | a branded template: letterhead, logo, colours, fonts, margins, and the places it gives to terms of a model extension ([`templates.md`](templates.md)). PDF only |
| `--no-payment-code` | leave out the EPC QR code the letter layout draws where the invoice states a credit transfer ([`letter-layout.md`](letter-layout.md#the-payment-code)). Letter layout only |
| `--details none\|all` | whether the letter, or the text of `--text`, closes with *Further details*. `none` leaves out a closed list of terms ([the list](letter-layout.md#what-the-letter-leaves-out)) and names the ones this document carries on the error stream; `all` prints every value and every code the letter writes by name. Without it the template decides, and where it says nothing it is `none` |
| `--mark framed\|plain\|none` | with `--embed cii`, how the first page says that the PDF carries the invoice: *EN 16931:2017 via ESJ* beside the title, in a frame, without one, or not at all ([below](#the-mark-of-a-hybrid-invoice)). Without it the template decides, and where it says nothing the mark is framed |
| `--embed cii` | attach the invoice to the PDF as a cross industry invoice, so that one command writes the hybrid file ([`embed`](#embed)). PDF only |
| `--no-origin-comment` | with `--embed cii`, leave out the XML comment that names ESJ at the top of the attached invoice ([`bindings.md`](bindings.md)) |
| `--sign-key <file>`, `--sign-domain <domain>`, `--sign-selector <name>` | sign the attached invoice, with `--embed cii`, in the name of a domain, as the last step; the three go together ([`signature.md`](signature.md), preview) |
| `--verapdf <path>` | with `--embed cii`, validate the rendering with a veraPDF of your own before writing into it ([below](#validating-the-pdfa-claim)) |
| `--from`, `--extension` | as for every other command |

```console
$ esj render examples/standard-invoice.esj.json --out invoice.pdf
info: 5 values are not on the pages: BT-24, BT-49, BT-56, BT-57, BT-58 (--details all prints them)
$ echo $?
0
```

That PDF is the invoice as the letter a business sends ([`letter-layout.md`](letter-layout.md)).
`--layout generic` draws the shape of the semantic model instead. A template may name either layout;
`letterhead.json` names the generic one:

```console
$ esj render examples/standard-invoice.esj.json --layout generic --out generic.pdf
$ esj render examples/standard-invoice.esj.json \
             --template examples/templates/letterhead.json --out branded.pdf
$ echo $?
0
```

The lead use case is that line with `--embed cii` on it.

```console
$ esj render examples/standard-invoice.esj.json \
             --template examples/templates/letterhead.json --embed cii --out hybrid.pdf
$ esj validate hybrid.pdf
...
Container:        OK
Invoice:          VALID
$ echo $?
0
```

```console
$ esj render conformance/kosit/business-cases/standard/01.01a-INVOICE_ubl.xml \
             --html --lang en --out invoice.html
warning: this page carries the content of a document somebody else wrote; open it as you would any file from a stranger. See docs/rendering.md
```

An HTML run that also names `--page` or `--template` is told that the option took no effect; it is
not refused:

```console
$ esj render examples/minimal.esj.json --html --page LETTER --out invoice.html
warning: --page is the paper of the PDF; the HTML page has none, so the rendering is the same with and without it
warning: this page carries the content of a document somebody else wrote; open it as you would any file from a stranger. See docs/rendering.md
```

Every rendering is net and derives nothing. The same document twice gives the same bytes, and the
PDF is PDF/A-3b ([`pdf-output.md`](pdf-output.md)). **An HTML rendering is a page built from a
document somebody else wrote.** [`rendering.md`](rendering.md) says what each one shows.

### The mark of a hybrid invoice

With `--embed cii` the first page carries a small mark at the right end of the title row: a page
symbol and *EN 16931:2017 via ESJ*. It tells the reader of the page that the file holds the invoice
as structured data, and it is a statement of the sender, not a certificate and not the result of a
check by any body. `--mark` wins over the `"mark"` of a template, and
[`letter-layout.md`](letter-layout.md#the-mark-of-a-hybrid-invoice) describes both looks.

```console
$ esj render examples/standard-invoice.esj.json --embed cii --mark plain --out hybrid.pdf
info: 5 values are not on the pages: BT-24, BT-49, BT-56, BT-57, BT-58 (--details all prints them)
$ echo $?
0
```

**The mark stands only on a file `esj validate` calls `VALID`.** Before it draws the pages, the run
writes the cross industry invoice it is about to attach and checks it as [`validate`](#validate)
does: the XML Schema, the Schematron of the profile BT-24 names, the structural layers and the
native rules. The attachment also has to carry all of the document, apart from the terms their
registry keeps out of every syntax; two preceding invoices BG-3, for example, are one more than it
holds. Where one of the two fails, the mark is left out and nothing else: the invoice is drawn,
embedded and written as before, the exit code stays, and one line names the reason.

```console
$ esj render examples/invalid/arithmetic-mismatch.esj.json --embed cii --out hybrid.pdf
warning: the mark of a hybrid invoice was left out, because the attached invoice is not valid: BR-48, BR-CO-16, BR-CO-25, BR-CO-26, BR-Z-02 and 1 more; esj validate over the written file says more
info: 1 value is not on the pages: BT-24 (--details all prints it)
$ echo $?
0
```

**The check costs what `esj validate` costs, less the start of the process.** On an Apple M5 with the
jar, `examples/standard-invoice.esj.json` takes 0.7 seconds and 175 MiB without it, and 1.5 seconds
and 295 MiB with it. For an invoice of 1000 lines, it adds one to three seconds to seven. Give the
run the heap `validate` needs ([`deployment.md`](deployment.md)). The check may use half of the time
the run has left; one that reaches a limit costs the mark and not the rendering. `--mark none`, or a
template that says so, checks nothing. Without `--embed` there is no mark, and `--mark` is told it
took no effect.

### The invoice as text

`--text` writes the letter without its paper, top to bottom. First come the seller, the buyer, the
title with the number, the dates and the references. Then come the lines as a table (number, item
with its wrapped description, quantity and unit, unit price, VAT rate, net amount), the allowances
and charges, the totals, the payment details, the notes and the attachments. What the letter leaves
out, the text leaves out too, and `--details all` adds it at the end. The facts, names and number
formats are the letter's, in the language of `--lang`.

```console
$ esj render examples/standard-invoice.esj.json --text --lang en --width 80 --out -
Seller
------
Example GmbH
...
Invoice lines
-------------
                                                                      Net amount
No.  Item                   Quantity  Unit price, net (EUR)  VAT           (EUR)
---  --------------------  ---------  ---------------------  ----  -------------
1    Sensor module SM-100  10 pieces                  25.00  19 %         250.00
...
```

It is plain text: rules of `-` and `=`, UTF-8 values as the document wrote them, no colour, no
box-drawing character, and no control character of the document. No line is longer than the width,
and nothing is cut: a table whose columns do not fit is written row by row. A PDF input prints the
invoice embedded in it. `--html`, `--embed` and `--text` exclude each other; `--page`, `--layout`
and `--template` are told they took no effect. `--max-output-bytes` bounds the text.

Exit codes are those of every other command. 2 is a document that could not be read, recognized or
rendered, or a template that is not one. 7 is a bound of this run the rendering outgrew, with
nothing written. 6 is a destination that could not be written. The cost of `render` is the drawing.
The PDF is built whole in memory before its first byte is written, so a document inside every bound
can still have a rendering that is not. `--max-pages` is the bound here, and `--max-output-bytes`
bounds the HTML page. `--max-runtime` defaults to 5m, and a heap that runs out ends the process with
code 3. [`deployment-measurements.md`](deployment-measurements.md) says how much heap to give it.

## embed

`esj embed` writes an invoice into a PDF/A-3 file. The pages stay what they were. The command
attaches the cross industry invoice as an associated file, names it in the embedded files name tree,
and declares it in the XMP packet through the Factur-X extension schema. `esj render --embed cii` is
the same step where the pages are this tool's own. What the cross industry invoice had no place for
goes to the error stream, as under `convert --to cii`. The invoice XML is the one file the command
embeds.

| Option | |
|---|---|
| `--out <file\|->` | where the hybrid invoice goes; required |
| `--profile <profile>` | what the container declares: `EN16931`, `BASIC`, `EXTENDED` or `XRECHNUNG`. Default: the profile BT-24 of the document names |
| `--name <name>` | the container specification the file declares itself under, named by its attachment: `factur-x.xml` (Factur-X 1.0, ZUGFeRD 2.1 and later) or `zugferd-invoice.xml` (ZUGFeRD 2.0). It decides the XMP namespace and `Version` with the name. Default: `factur-x.xml` |
| `--no-origin-comment` | leave out the XML comment that names ESJ at the top of the attached invoice ([`bindings.md`](bindings.md)) |
| `--sign-key <file>`, `--sign-domain <domain>`, `--sign-selector <name>` | sign the attached invoice in the name of a domain, as the last step; the three go together ([`signature.md`](signature.md), preview) |
| `--verapdf <path>` | validate the input PDF with a veraPDF of your own instead of believing its own declaration; a file it rejects is refused |
| `--no-page-check` | do not compare the invoice with the pages |
| `--output <text\|json>` | `json` prints an object on the standard output: `pdf`, `input`, `detected`, `out`, `bytes`, `values`, what the attachment has no place for (`complete`, `dropped`, `notPlaced`, as under [`convert`](#convert)) and `checks`. It needs a file for `--out` |
| `--from`, `--extension` | as for every other command |

```console
$ esj render examples/standard-invoice.esj.json --out pages.pdf
info: 5 values are not on the pages: BT-24, BT-49, BT-56, BT-57, BT-58 (--details all prints them)
$ esj embed pages.pdf examples/standard-invoice.esj.json --out invoice.pdf
$ esj validate invoice.pdf
...
Container:        OK
Invoice:          VALID
$ echo $?
0
```

**The command warns you before the invoice goes out.** It looks for the values of the invoice in the
text of the pages. An account, an amount or the invoice number that is not there is a warning on
the error stream, a date or a VAT rate a line of information, with `--output json` as well. The file is written and the exit code stays 0 ([`page-checks.md`](page-checks.md)):

```console
$ esj render examples/standard-invoice.esj.json --out pages.pdf
...
$ esj embed pages.pdf examples/multiple-lines.esj.json --out invoice.pdf
warning: pages.pdf: PAGE-VALUE-MISSING: the invoice number RE-2026-0107 is not in the text of the pages
...
$ echo $?
0
```

**Nothing is converted and nothing is overwritten.** The command refuses a PDF/A-1 or PDF/A-2 input
instead of lifting it to part 3. It refuses a file that already carries something that could be the
invoice instead of giving it a second one. Every refusal leaves with exit code 2.
[`pdf-output.md`](pdf-output.md) has the complete list, what is written into the file, and where the
facts about the format were taken from.

## view

`esj view` shows an invoice in the browser. The page carries the answer at the top: *Gültige
E-Rechnung*, *2 Punkte prüfen*, *Betrug möglich* and the others of [`answer.md`](answer.md).
Below it, it has a view each for the PDF with the values of the invoice marked, the letter
`render` draws from its data and the KoSIT rendering, and *Details* with the rest; with
`--report`, the report of `validate` too. With `--text` it shows the invoice in the terminal. [`view.md`](view.md) is the
reference: the page, the outcomes, the files, the directory and the entries that offer it under
*Open with*.

| Option | |
|---|---|
| `--report` | also write the report of `esj validate`: it is folded into *Details* and lies beside the page as `.report.html` and `.report.pdf`, and the exit code is the verdict's. The page checks the invoice without it too |
| `--text` | print the invoice as `render --text` does, and with `--report` the lines of `validate` under a rule; no page is written and nothing is opened. Not with `--output json` |
| `--width <columns>` | with `--text`, as under `render` |
| `--lang de\|en` | language of the page, the letter, the KoSIT rendering and the report. Default: German where `LC_ALL`, `LC_MESSAGES` or `LANG` (on Windows the user's locale) says so, English otherwise |
| `--template <file>` | the letter on a branded template, as under `render` |
| `--no-payment-code` | the letter without the EPC QR code, as under `render` |
| `--details none\|all` | the letter, and the text of `--text`, without or with every value it has no place for, as under `render` |
| `--no-page-check` | show a copy of the PDF, unmarked and not compared |
| `--out <dir>` | write into this directory and open nothing. Default: a new directory below `esj-view` in the downloads on Linux, in the temporary directory elsewhere |
| `--output text\|json` | the path of the page, or an object with the page, the directory, whether it was opened, the answer, the state, the files, the message, the esj checks and the validation |
| `--pack`, `--packs` | as for `validate` |
| `--check-signature`, `--dns-server`, `--received` | say on the page which domain signed the invoice, as for [`validate`](#the-signature-of-the-file); a doubt turns exit code 0 into 10. Asks the DNS, and nothing is asked without it. Preview |
| `--from`, `--extension`, `--attachment`, `--attachment-index` | as for every other command |

```console
$ esj view examples/standard-invoice.esj.json --lang en --out page
page/index.html
$ echo $?
0
```

Every outcome is a page, a PDF without an invoice and a file that is not read included, because a
file manager shows no error stream. A refusal of the read leaves with the code `render` leaves with
for the same file, and a page that shows the invoice with 0. With `--report` the code is the one of
`validate`. With `--text` a refusal prints the line the page would show. Only four cases answer on
the error stream alone: a name that is no readable file, the standard input, a command line that
does not parse or asks for the signature of an ESJ document, and a template that is not one. Limits and `--max-runtime` are those of `render`.
The directory is never deleted, because the browser reads it after the command ends.

## inspect

`esj inspect` is the quickest way to see what a file says. The page has the same lines for every
document, and shows an absent term as absent, so you can compare two of these pages with `diff`:

```console
$ esj inspect examples/standard-invoice.esj.json
Input:                      examples/standard-invoice.esj.json
Detected syntax:            ESJ
Read with:                  (none — the input is already ESJ)
Semantic model:             EN16931-1:2017+A1:2019/AC:2020
Profile (BT-24):            urn:cen.eu:en16931:2017
Type code (BT-3):           380
Invoice number (BT-1):      RE-2026-0042
Issue date (BT-2):          2026-02-03
Currency (BT-5):            EUR
Seller (BT-27):             Example GmbH
Buyer (BT-44):              Muster AG
Invoice lines:              3
Line net total (BT-106):    2450
Total without VAT (BT-109): 2450
Total VAT (BT-110):         465.5
Total with VAT (BT-112):    2915.5
Amount due (BT-115):        2915.5
Validation pack:            not applicable (no XML)
Semantic digest:            6007ca07a940291633dd24e20a1b815532aa8be0cb24c5cca50c04ffe2ec8d2a
Document digest:            0c8521c18f12bfdc90713cda4dafd8e0f171094c63c5d2201b82a4be9fa8ba94

Syntax
  not run (esj validate runs the official artefacts)
  official artefacts over the written CII:
    not run (esj validate runs the official artefacts over the written document)

Semantic
  ESJ format (L1):           OK
  Model (L2):                OK
  Cardinality (L3):          OK
  EN 16931 business rules (native, pack en16931/1.3.17): not run (esj validate runs the business rules)

EN 16931 core rules:       not decided
Profile rules:             none; the invoice names EN 16931 alone

INDETERMINATE — nothing fatal found; missing from the check: written-syntax (not-run-by-this-command), business-rules (not-run-by-this-command)
```

The last line of this page is never `VALID`, and that is deliberate. This command runs the
structural layers and neither the official artefacts nor the rule pack, so a component of the
complete check is always missing. It says which, in the same three words `esj validate` uses. A file
this page found nothing wrong with can still be rejected by `esj validate`, and the exit code, 9 and
not 0, says so without anybody reading the line.

The `Validation pack` line names the pack `esj validate` would run, as the syntax and the
customization identifier of BT-24 decide it; `--pack` names a different one, and `--packs` and
`ESJ_PACKS` add pack directories as they do for `validate`. Where the document names a profile that
pack carries no rule set for, the line says so.

## get and list

`esj get` writes one canonical value string and nothing else:

```console
$ esj get examples/standard-invoice.esj.json /BG-22/BT-112
2915.5
```

That string leaves out the supplementary components of a value. `--json` writes the whole value
object instead, in the canonical form of `SPEC.md` section 7:

```console
$ esj get examples/standard-invoice.esj.json /BT-1 --json
"RE-2026-0042"
```

A path the document carries no value at is no error of the input. The message goes to the error
stream and the exit code is 1, the shape `grep` gives it:

```console
$ esj get examples/standard-invoice.esj.json /BG-3/0/BT-25
examples/standard-invoice.esj.json carries no value at /BG-3/0/BT-25
$ echo $?
1
```

Where the reason is a property of the path and not of this document, the message says so in the
words the validator would use:

```console
$ esj get examples/standard-invoice.esj.json /BT-9999
examples/standard-invoice.esj.json carries no value at /BT-9999: the registry of EN 16931-1:2017+A1:2019/AC:2020 does not contain BT-9999
```

`esj list` writes the whole document as lines of path, type and canonical value, separated by tabs
and in canonical path order. A value carrying a line break stays on one line, with the escape `\n`.
`--format json` writes the same three fields as an array of objects. Every text line and JSON report
escapes the C0 and C1 controls, DEL, U+2028, U+2029 and the bidirectional controls (U+061C, U+200E,
U+200F, U+202A–E, U+2066–9). They appear as `\uXXXX`; `esj get` is raw.

```console
$ esj list examples/standard-invoice.esj.json
/BT-1	Identifier	RE-2026-0042
/BT-2	Date	2026-02-03
/BT-3	Code	380
/BT-5	Code	EUR
/BT-9	Date	2026-03-05
/BT-10	Text	KOST-4711
/BT-12	DocumentReference	RV-2025-118
/BT-13	DocumentReference	BE-2026-0091
/BT-19	Text	Cost centre 4711
/BT-20	Text	Payable within 30 days without deduction.
/BG-1/0/BT-22	Text	Delivery and performance according to contract RV-2025-118.\nPlease quote the invoice number with the payment.
/BG-2/BT-24	Identifier	urn:cen.eu:en16931:2017
...
```

## diff

`esj diff` compares two documents in the semantic model, not in a syntax, so the two files may be
written in different ones. The KoSIT test suite carries 40 business cases twice, once in UBL and
once in CII. Here is a pair whose two renderings agree: the command prints nothing, leaves with 0
and writes the two semantic digests on the error stream:

```console
$ esj diff conformance/kosit/business-cases/standard/01.01a-INVOICE_ubl.xml \
           conformance/kosit/business-cases/standard/01.01a-INVOICE_uncefact.xml
semantic digest a: 93c410bd2be4e613ca102876cfcbb5c9e1cdc9c905667d99bc74b1b4cdca577c
semantic digest b: 93c410bd2be4e613ca102876cfcbb5c9e1cdc9c905667d99bc74b1b4cdca577c
$ echo $?
0
```

Equal semantic digests over two files written in different syntaxes are what the litmus test of
[`conformance.md`](conformance.md) claims over the whole corpus. Where a pair does not agree, the
command names the difference by semantic path; `--summary` counts the differing paths instead. In
the pair below the city and the postcode of both parties stand in the opposite fields, a property of
the test instances and not of a reader:

```console
$ esj diff conformance/kosit/business-cases/standard/03.06a-INVOICE_ubl.xml \
           conformance/kosit/business-cases/standard/03.06a-INVOICE_uncefact.xml
--- conformance/kosit/business-cases/standard/03.06a-INVOICE_ubl.xml
+++ conformance/kosit/business-cases/standard/03.06a-INVOICE_uncefact.xml
-/BG-4/BG-5/BT-37 = 12345
+/BG-4/BG-5/BT-37 = Testhausen
-/BG-4/BG-5/BT-38 = Testhausen
+/BG-4/BG-5/BT-38 = 12345
-/BG-7/BG-8/BT-52 = 12345
+/BG-7/BG-8/BT-52 = Testhausen
-/BG-7/BG-8/BT-53 = Testhausen
+/BG-7/BG-8/BT-53 = 12345
semantic digest a: 63451759fa50dd78ef99667c4467448d9bb5839ee71b317af2c1ba54ad5866bc
semantic digest b: 229091c51378e8ec85f3854c38fb6d1f14bbc9b07d49224b674d8b8b35e76162
$ echo $?
1
```

## canonicalize

Without an option the command writes the canonical bytes of `SPEC.md` section 7, which end without a
line feed. `--digest` writes the two digests of section 8, taken over them, instead:

```console
$ esj canonicalize examples/standard-invoice.esj.json --digest
semantic: 6007ca07a940291633dd24e20a1b815532aa8be0cb24c5cca50c04ffe2ec8d2a
document: 0c8521c18f12bfdc90713cda4dafd8e0f171094c63c5d2201b82a4be9fa8ba94
```

The semantic digest covers the semantic model and the `values` object and answers *did the invoice
change*. The document digest covers the whole document and answers *is this the file I received*.
Two extractions of the same invoice differ in `source`, and therefore in their document digests,
while their semantic digests agree.

## sign and keys

Both are a preview. [`signature.md`](signature.md) has the set-up in three steps, what a signature
shows and what it does not, and the format.

`esj keys new` makes a key, writes it to a file only you can read and prints the two DNS records of
the domain. It never overwrites a file. `esj keys show` prints the records of a key that is there:

```console
$ esj keys show conformance/signature/throwaway-key.pem --domain example.de --selector 2027a
1. Publish the key, then sign with --domain example.de --selector 2027a:

2027a._esj.example.de. IN TXT "v=ESJ1; k=ed25519; p=11qYAYKxCrfVS/7TyWQHOg7hcvPapiMlrwIaaPcHURo="

2. Only once every invoice of example.de is signed, publish the day from which that holds,
   in place of YYYY-MM-DD. From that day on an unsigned one is reported as suspicious:

_esj.example.de. IN TXT "v=ESJ1; all=YYYY-MM-DD"
```

| Option of `keys` | What it does |
|---|---|
| `--out <file>` | `new`: where the private key goes, PKCS#8 in PEM, not encrypted, mode 600; required. `show` takes the file as its argument |
| `--domain <domain>`, `--selector <name>` | the domain that signs, and the name it publishes the key under; required |
| `--from <day>`, `--to <day>` | the first and the last day a signature with this key counts, in UTC |

`esj sign` puts the signature into a UBL or CII file in UTF-8. It is one comment in front of the root
element; no other byte changes.

```console
$ esj sign conformance/signature/invoice-ubl.xml --key conformance/signature/throwaway-key.pem \
    --domain example.de --selector 2027a --time 2027-01-04T09:12:33Z --out signed.xml
$ esj validate signed.xml
...
VALID
```

| Option of `sign` | What it does |
|---|---|
| `--key <file>` | the private key: a file of `esj keys new`, or an unencrypted Ed25519 key of `openssl`; required |
| `--domain <domain>`, `--selector <name>` | who signs, and which key the recipient looks up; required |
| `--time <moment>` | the time of signing to write, in UTC to the second. Default: now. The same file, key and time give the same bytes |
| `--out <file\|->` | where the signed file goes. Default: the standard output |

It refuses with exit code 2 a file that is signed already, is not UTF-8, is not well-formed or is an
ESJ document, and with 4 a PDF: the invoice in a PDF is signed before it goes in, with `--sign-key`,
`--sign-domain` and `--sign-selector` of `esj render --embed cii` and `esj embed`. The key is the name
of a file and never its text, and `--out` may not name that file. No output and no message holds
anything of the private key.

## packs

`esj packs` works on the validation packs themselves, not on a document. `esj packs list` prints
what `esj --list-packs` prints and takes `--packs <directory>`, which a top-level switch cannot:

```console
$ esj packs list
factur-x/1.10/2026-12-08
  Factur-X 1.10 / ZUGFeRD 2.6 validation pack, release 2026-12-08: the profiles BASIC and EXTENDED
  origin bundled
...
xrechnung/3.0.2/2026-10-12
  XRechnung 3.0.2 validation pack, release 2026-10-12: CEN 1.3.17 with the KoSIT configuration of 2026-08-31
  origin bundled
...
Recipes, for artefacts that may be used but not redistributed (esj packs fetch <recipe> --into <directory>):
peppol-bis-billing-3.1.0
  Peppol BIS Billing 3.0 validation artefacts, as published by OpenPeppol, release 3.1.0
  mandatory from 2027-02-22, as its publisher states
  makes peppol-bis-billing/3.0/3.1.0 from https://github.com/OpenPEPPOL/peppol-bis-invoice-3 at commit 35f81dfd97a01043af84e4c546686fd6ff824877 (tag 3.1.0); not fetched into any pack directory of this run
peppol-bis-billing-3.0.22 (esj packs fetch peppol-bis-billing follows it)
  Peppol BIS Billing 3.0 validation artefacts, as published by OpenPeppol, release 3.0.22
  makes peppol-bis-billing/3.0/3.0.22 from https://github.com/OpenPEPPOL/peppol-bis-invoice-3 at commit 38d693d71d28d813781323a6ca97324edcc4d239 (tag 3.0.22); not fetched into any pack directory of this run
...
```

`origin` is `bundled` or the directory a pack was read from. A pack of a pack directory adds the
note of its manifest. For every rule set compiled on this machine it adds the file it was compiled
from and the SHA-256 of the stylesheet. The engine weighs that digest before it runs the stylesheet.
A recipe shows the day its release becomes mandatory where the publisher states one. ESJ prints that
day and never compares it with today's.

`esj packs fetch <recipe> --into <directory>` makes the pack of a recipe this build carries, for
artefacts whose publisher permits their use and not their redistribution
([`validation.md`](validation.md#packs-made-on-this-machine)). It opens a network connection, and only
to the base URL of that recipe. Beside it only `esj validate --check-signature` uses a network, for the
DNS.

| Option | What it does |
|---|---|
| `<recipe>` | the name of the recipe, as `esj packs list` prints it — `peppol-bis-billing-3.1.0` —, or the identifier of its pack, `peppol-bis-billing`, which names the release that was in force when this build was made (3.0.22) |
| `--into <directory>` | the pack directory the pack is written into, as `<id>/<version>/<release>`; made where it is not there |
| `--replace` | replace a different pack of the same identity there; only files its own manifest lists are removed, and a pack with a file it does not list is refused |

```text
$ esj packs fetch peppol-bis-billing --into ~/esj-packs
peppol-bis-billing/3.0/3.0.22 written to /home/me/esj-packs/peppol-bis-billing/3.0/3.0.22
  4 files fetched from https://raw.githubusercontent.com/OpenPEPPOL/peppol-bis-invoice-3/38d693d71d28d813781323a6ca97324edcc4d239/, each with the SHA-256 the recipe pins
  4 Schematron files compiled to XSLT on this machine
  copied from the bundled pack xrechnung/3.0.2/2026-08-31 ubl-2.1-xsd
  copied from the bundled pack xrechnung/3.0.2/2026-08-31 cii-d16b-xsd
  Fetched from the publisher and compiled on this machine by esj packs fetch; the Peppol files carry no open-source licence and OpenPeppol AISBL permits no redistribution without its consent.
  this build also carries a later release, fetched by its own name: peppol-bis-billing-3.1.0, mandatory from 2027-02-22
esj validate <file> --packs /home/me/esj-packs runs it, as does ESJ_PACKS=/home/me/esj-packs
```

The command fetches every file over https, follows no redirect, allows 60 seconds each, and weighs
each against the size and the SHA-256 the recipe pins. A file that differs is named, with both
digests, and nothing is written. The command compiles the Schematron in process with the ISO
Schematron skeleton this build carries. It refuses a schema that would include a file the recipe
does not name. It assembles the pack in a directory of the pack directory whose name begins with a
dot, which no run reads packs from. Then it moves the pack into place in one step and reads it back,
weighing every file against its manifest. A target that already holds the same files is left alone
(`is already, unchanged, in`). A target that holds a different pack is refused unless you pass
`--replace`, and one that holds anything else is refused. The proxy comes from the Java system
properties `https.proxyHost` and `https.proxyPort`. The command leaves with 0 when the pack is
there. It leaves with 2 when a recipe is unknown, a file cannot be fetched or is not the one pinned,
or the target holds what the command does not overwrite. `--verbose` adds how long fetching and
compiling took.

## Limits

Reading an invoice costs memory and time before anything is known about it. So a run reads and
writes within the bounds of the table below. They are the limits of `SPEC.md` section 12.2, and they
are **policy of the reading party, not conformance** (section 3.1). Two profiles ship, and
`--limits` chooses between them:

| Bound | `--limits default` | `--limits large` | Switch |
|---|---|---|---|
| XML input | 4 MiB | 256 MiB | `--max-input-bytes` |
| XML output, HTML page | 64 MiB | 1 GiB | `--max-output-bytes` |
| ESJ document | 64 MiB | 512 MiB | `--max-document-bytes` |
| PDF file | 64 MiB | 512 MiB | `--max-pdf-bytes` |
| attachments of a PDF enumerated | 64 | 64 | `--max-attachments` |
| pages of one rendering | 2 000 | 200 000 | `--max-pages` |
| members of `values` | 100 000 | 8 000 000 | `--max-values` |
| one string, member name or number | 1 MiB | 1 MiB | `--max-string-bytes` |
| one binary value | 32 MiB | 32 MiB | `--max-binary-bytes` |
| segments of one path | 16 | 16 | `--max-path-segments` |
| nodes inside `extensions` | 100 000 | 8 000 000 | `--max-extension-nodes` |
| characters held of one element | 33 MiB | 33 MiB | `--max-buffered-bytes` |
| elements held of one element | 100 000 | 100 000 | `--max-buffered-elements` |

The XML output bound limits what a writer may produce; it is not the input bound read backwards. A
cross industry invoice runs to about three times the UBL invoice it was converted from. The bound
also limits the page of `render --html`, measured while it is written: 10 000 lines are about 130 MB
of HTML. The last two bounds belong to the streaming reader alone. A condition that asks about a
child element is decided only once that element has been read, so the reader holds the element it
stands on whole. A refusal says which of the two was met.

A bound is a promise that an input of that size will be read, so a profile needs the heap its bounds
imply. Measured as the smallest `-Xmx` at which an input **at** the bound is read and judged:
everything the default profile accepts is read within `-Xmx256m`, which is why `bin/esj` runs
`-Xmx512m`. `large` needs about `-Xmx1g` from a file argument and `-Xmx1536m` from the standard
input, and about `-Xmx3g` for XML at its 256 MiB bound under `--importer xslt`
([`deployment-measurements.md`](deployment-measurements.md)).

A PDF is read within two bounds of its own and shares a third. `--max-pdf-bytes` bounds the file,
`--max-attachments` how many attachments are enumerated, and `--max-input-bytes` the attachment
carrying the invoice. A stream that inflates past that bound is cut off and reported, not buffered
whole. A library bound no switch moves limits the XMP packet.

`--max-pdf-bytes` bounds a second thing: **everything one container decodes**. A PDF keeps its
objects in compressed streams that the library decodes while it opens the file. This reader measures
each as the library reaches it, against one budget for the file; spending it leaves with exit code 7
and no verdict. The budget is raised where the attachment bounds of a run are larger than the file
bound. In the same proportion it bounds how many objects the object streams may declare together,
and how many objects the reader walks on the pages to find the files they refer to. Two refusals
behind no switch complete it: a structural stream whose filter chain this reader does not run, and a
`/Predictor` row wider than a mebibyte ([`pdf-input.md`](pdf-input.md)).

`large` moves seven bounds and no more: the XML input, the XML output, the document, the PDF, the
number of values, the nodes inside `extensions` and the pages of a rendering. The size of one value,
the length of a path and the depth of `extensions` stay where the default profile puts them.
`--max-string-bytes` and `--max-binary-bytes` move those, and a refusal names which case it is.

**Refusing at `large`'s own bounds costs nothing from a file and about twice the bound from a
stream.** A file argument is refused on the length the file system reports. The standard input is
collected until one byte past the bound, so a refusal there needs a heap that can hold about twice
it. A process that cannot exhausts the heap first, which the JVM answers with its own exit code 3. A
switch takes a plain number of bytes, or one with a `k`, `M` or `G` suffix for multiples of 1024. It
applies on top of the profile in whichever order you write the two, so
`--limits large --max-values 250000` is a large profile with one bound moved down.
[`deployment-measurements.md`](deployment-measurements.md) has both bounds in both forms.

Reaching a bound is exit code 7, not code 2, and the message names the bound and the switch that
raises it:

```console
$ esj convert examples/standard-invoice.esj.json --max-values 5
error: examples/standard-invoice.esj.json reached a limit of this run rather than a defect of the document: values carries more than 5 members, at byte 253 (at values["/BT-10"]); --max-values raises that bound, and --limits large raises it with the other bounds of that profile
$ echo $?
7
```

`esj validate` answers the same way. A document that outgrew a bound leaves with 7 instead of 1. A
bound a reader ran into leaves with 7 and names the switch that would have kept the value; the tool
does not write a document with a term missing. `--max-runtime <duration>` bounds the time instead of
the bytes: `500ms`, `90s`, `5m` or a bare number of seconds, one number over the whole run. Every
command that reads a document gets 5 minutes where you give none. `esj validate` spends it step by
step and names the step it ran out in. Behind it, and for every other command, a watchdog ends the
process half a second later with one line on the error stream and code 7:

```text
esj: runtime limit of 30 s reached; no verdict on the document
```

It is a second layer. `timeout 30 esj validate - < invoice.xml`, or a `destroyForcibly()` on the
caller's side, stays the primary guard; a heap that runs out first ends the process with code 3.
`conformance/scale/README.md` describes the synthetic instances the large profile was sized against,
and [`deployment.md`](deployment.md) shows where these switches belong in a service.

## Exit codes

Write your scripts against the exit codes; their meanings do not change:

| Code | Meaning |
|---|---|
| 0 | success |
| 1 | a validation found an error, the profile of a container puts the rules of EN 16931 out of scope, two documents differ, or `esj get` found no value |
| 2 | the input could not be read, recognized or parsed, a validation pack could not be read or fetched, or the command line could not be parsed |
| 3 | not this tool's: the out-of-memory abort under `-XX:+ExitOnOutOfMemoryError`; its notice goes to the standard output, or to the error stream from the native executable, so it is a crash and no verdict |
| 4 | a feature this version does not implement, such as a ZUGFeRD 1.0 attachment |
| 5 | an internal error |
| 6 | the output could not be written in full: a full disk, or a `--report`, `--marked` or `--badge` the run could not deliver |
| 7 | a resource or time limit of this run was reached; no verdict on the document |
| 8 | the conversion cannot be completed as constrained: `esj convert --fail-on-loss` found part of the document the target syntax has no place for, and nothing was written |
| 9 | nothing fatal was found and a component of the complete check did not run or did not complete: no verdict, and the report names which and why |
| 10 | the code would be 0, and the check of the signature that `--check-signature` of `esj validate` or `esj view` asked for did not come out clean ([`signature.md`](signature.md#checking-an-invoice)); never without that option |

**Code 0 is a claim about coverage** ([`validation.md`](validation.md#the-complete-check)): a run
that left part of the check out leaves with 9, which is why `esj inspect` never leaves with 0.
**Code 7 is no verdict**: the last line reads `NO VERDICT — a limit of this run was reached …`,
`verdict` is `null`, and `reasons` names `limit-reached` under each component the limit cut short.

A consumer that closes the pipe is not a failure. `esj list x | head -1` means "I have seen enough",
so the tool stops writing, says nothing, and leaves with the code the command reached. What the
standard output is attached to decides which of the two a refused write is. A pipe, a socket or a
terminal has a reader that can walk away; a file or a device does not.

## What it does not do

It does not present **its own rule engine as the standard**. The artefacts their publishers released
check the business rules of EN 16931-1, clause 6.4; this tool runs them and does not reimplement
them. The native pack of `--rules en16931` checks the same clause over the business terms. Its
findings are a layer of their own and never ESJ conformance. Where the two part company,
[`../conformance/rules/ledger.md`](../conformance/rules/ledger.md) says so rule by rule, and
`esj --list-packs` names the release this build carries.

It reads **no invoice off the page of a PDF**: no optical character recognition, no layout analysis,
no heuristic extraction, none planned ([Hybrid invoices](#hybrid-invoices-pdf)).

It reads **extension terms only when you ask for them**. Without `--extension` such an element
becomes a warning on the error stream, and such a path leaves the run `INDETERMINATE`.
