# The conformance corpus and the litmus test

*Part of [EN16931 Semantic JSON](../README.md).*

Can you trust what ESJ reads out of an invoice? Here is how it is measured. The KoSIT test suite
writes 40 business cases twice, once as UBL and once as CII. ESJ reads both files of each case and
compares what it got:

| Of the 40 pairs | |
|---:|---|
| 18 | come out the same, to the byte |
| 22 | differ only where the two KoSIT files themselves say different things: `Dummywert` on one side, a typo on the other ([What a difference looks like](#what-a-difference-looks-like)) |
| 0 | differ because of the way ESJ reads them |

Written back out, the official validation artefacts accept 85 of the 86 invoices of the suite as
CII and 85 as UBL ([The same corpus, written back out](#the-same-corpus-written-back-out)). All of
it runs on every build, and every difference is named in a file that is checked in.

## In depth

The litmus test: import the UBL file and the CII file of one business case and compare their
semantic digests (`SPEC.md`, section 8.2). A pair that agrees agrees exactly. Where a pair
disagrees, you get a set of semantic paths, each with the value one side has and the other has
not.

### The corpus

`conformance/` holds the 86 invoice instances of the KoSIT XRechnung test suite
([`itplr-kosit/xrechnung-testsuite`](https://github.com/itplr-kosit/xrechnung-testsuite), tag
`v2026-08-31`, Apache-2.0), unmodified under `conformance/kosit/`. Beside them lie the ESJ
document this project builds from each, and the ledgers. All of it is checked in, and `mvn verify` checks it. The ESJ files are golden files for the whole
path from XML to canonical bytes, and the build asserts each ledger line by line. Over the whole
corpus neither reader leaves anything unplaced: no unknown term, no element without a position in
the semantic model, no content that spells no value.

40 of those business cases exist twice, once as UBL and once as UN/CEFACT CII, told apart only by
the file name suffix. The litmus test runs on them. `conformance/ledger/pairs.md` names every path
at which a pair disagrees, with both values and a cause. `conformance/ledger/pairs.json` is the
machine-readable form the tests recompute. `conformance/README.md` says what else the tests
assert, and `conformance/ledger/l3-findings.md` records the cardinality findings.

`conformance/syntax/ledger.json` is the second ledger of the same corpus: what the official
validation artefacts say about every instance, checked on every build.
`conformance/syntax/ledger.md` records the comparison that gives those answers their standing.
The 86 instances and 63 documents broken on purpose went through the validator KoSIT publishes,
and the two agree on every rule identifier and every flag of all 149.

### How it is run

Two readers of this repository read the corpus. `esj-bindings` matches a document against the
binding tables of `model/bindings/` one element at a time. It writes the documents under
`conformance/esj/`, which is what this project says each instance is. `esj-xr` runs the vendored
XRechnung visualization stylesheets and reads the same corpus on every build. It is the second
implementation the first is measured against ([`readers.md`](../conformance/readers.md)).
Neither states a binding of its own. The tables carry facts taken from the syntax bindings KoSIT
publishes as a model, and the stylesheets are an existing implementation of the same bindings.
This repository adds the semantic model the two arrive at.

On every `mvn verify`, `ConformancePairsTest` recomputes the whole comparison from the checked-in
documents and holds it against `conformance/ledger/pairs.json`. A pair that starts to differ fails
the build, and so does a pair that starts to agree: record an improvement in the ledger before it
counts.

### The numbers

| Pairs | Outcome |
|---:|---|
| 18 | the two syntaxes arrive at the same semantic digest |
| 22 | every difference is a difference between the two KoSIT files |
| 0 | at least one difference is a limitation of the way in |
| 0 | at least one difference is a defect of a reader |
| 40 | business cases the suite carries in both syntaxes |

For all 40 the import path adds no difference at all. 22 still differ because the two files of
one business case do not always say the same thing. One side writes `Dummywert` where the other
writes nothing, one side puts the postcode in the city element, one side spells an item
description with a typo. 3 limitations stood in this table in earlier releases, and all 3 are
closed:

- the note subject code BT-21, which `esj-xr` now splits as the named normalization
  `XrNormalization.UBL_NOTE_SUBJECT_CODE`, scoped as the CEN rule `BR-CL-08` is scoped;
- the scheme of the line object identifier BT-128;
- BT-122, for which the UBL tables now carry the document type condition the CII table has.

[`readers.md`](../conformance/readers.md) records the last two from the other side.

### The causes, by size

Reproduced from `conformance/ledger/pairs.md`, which the tests assert against. A *fixture*
difference is a difference between the two KoSIT files. A *limitation* is a place where the way in
does not carry something the source document holds, or carries something it should not. A
*defect* would be a fault of a reader.

| Cause | Kind | Pairs | Differing paths |
|---|---|---:|---:|
| `zero-total` | fixture | 13 | 15 |
| `item-attribute-order` | fixture | 1 | 12 |
| `seller-identifiers` | fixture | 3 | 9 |
| `buyer-name-and-trading-name` | fixture | 4 | 8 |
| `price-base-quantity` | fixture | 4 | 8 |
| `order-reference-placeholder` | fixture | 7 | 7 |
| `payee-legal-registration` | fixture | 6 | 6 |
| `address-city-postcode-swapped` | fixture | 1 | 4 |
| `address-placeholder-wording` | fixture | 1 | 2 |
| `preceding-invoice-references` | fixture | 1 | 2 |
| `seller-contact-point` | fixture | 2 | 2 |
| `buyer-trading-name-only-ubl` | fixture | 1 | 1 |
| `item-description-typo` | fixture | 1 | 1 |
| `payment-means-text` | fixture | 1 | 1 |
| `seller-vat-identifier` | fixture | 1 | 1 |
| `vat-exemption-reason` | fixture | 1 | 1 |

No limitation remains: all 80 differing paths are differences between the two KoSIT files.

### What a difference looks like

Take the UBL and the CII rendering of `business-cases/standard/01.08a-INVOICE`, two documents
of roughly 220 lines. This is their entire semantic difference:

```diff
     "/BT-12": "V876543210",
-    "/BT-13": "Dummywert",
     "/BT-14": "A123456789",
```

UBL requires `cbc:ID` inside `cac:OrderReference`. An instance that wants to carry only the
sales order reference BT-14 has to write something as BT-13, and the suite writes `Dummywert`.
The only other hunk of that diff is the `source` member. It records provenance and is
deliberately outside the semantic digest (`SPEC.md`, section 4.7).

### The same corpus, a second reader

[`readers.md`](../conformance/readers.md) records where the two readers agree: 74 instances to
the byte, and 12 with a difference over 13 paths and 3 causes. The causes are the scheme of a line
object identifier, an invoiced object identifier read as a supporting document, and a tax point
date code. Each is a limitation of the stylesheets that the tables do not have.

### The same corpus, written back out

The tables that say where a business term is read also say where it is written. The same module
therefore turns a semantic document into a cross industry invoice or a UBL document. Each writer
is measured in the 2 ways a writer can be wrong: do the official validation artefacts of the pack
`xrechnung/3.0.2/2026-10-12` accept the result, and does reading it back give the semantic
document it was written from?

| Over the 86 instances | CII writer | UBL writer |
|---|---:|---:|
| `accepted` — nothing fatal from the artefacts | 85 | 85 |
| `identical` — reading back gives the document written | 80 | 86 |

The two columns answer different questions; never add them. Each writer is refused for one
instance, which states no BT-110: both syntaxes require it, and the business rules fault it as
well. Where UBL requires an element EN 16931-1 has no term for, the `conventions` member of the
binding table says what is written there ([`bindings.md`](bindings.md)). A difference on reading
back is a value the target syntax has no place for. The 6 CII instances are the 4 that carry
extension sub invoice lines, the one that carries the extension terms, and the 2 that state more
than one preceding invoice.
[`writers/cii-roundtrip.md`](../conformance/writers/cii-roundtrip.md) and
[`ubl-roundtrip.md`](../conformance/writers/ubl-roundtrip.md) name every one of them.

### The matrix

[`writers/matrix.md`](../conformance/writers/matrix.md) puts the two writers against each other
over the 40 business cases the corpus carries in both syntaxes. It reads one file of the pair,
writes it as the other syntax and validates the result with the artefacts of the pack. Then it
reads the result back and compares it with the other file of the pair as read.

| Measure | UBL → CII | CII → UBL |
|---|---:|---:|
| `accepted` — nothing fatal from the artefacts | 40 | 39 |
| `refused` — at least one fatal finding | 0 | 1 |
| `equal` — the result says what the other file says | 18 | 18 |
| `differing` — at least one semantic path differs | 22 | 22 |
| `paths` — semantic paths that differ, over all pairs | 78 | 80 |

18 is the ceiling: the table above records 18 pairs as agreeing, and converting a document
cannot make two files agree that do not. Both directions reach it. Every one of the 158 differing
paths is a difference the pairs ledger already carries with the cause `fixture`. Not one is a
value a writer mislaid, and `WriterMatrixTest` fails on a path the ledger does not carry. The one
refusal is the UBL profile asking for a term the document does not state, the same cause as above.

One asymmetry is recorded, not counted as agreement. Take a case whose UBL file states 2 preceding
invoices and whose CII file states 1. It comes back agreeing at those 2 paths because the CII
schema admits one `ram:InvoiceReferencedDocument`, and the second reference was dropped. The
writer reports that loss, and `matrix.json` records it under `masked`. The test holds the
recorded set to the losses the writers actually report.

All of it runs on every build.

### What this is not

**Neither reader is an ESJ syntax binding.** ESJ defines no mapping from UBL or CII elements to
business terms; that mapping belongs to the syntax bindings of CEN/TS 16931-3. `esj-bindings`
takes the XPaths of an existing published model of those bindings as facts, `esj-xr` borrows an
existing implementation of them, and neither invents one. The limitations above are therefore
inherited, not designed. A third way in would move the numbers of this page without changing a
line of `SPEC.md`.

The note subject code is the one place where `esj-xr` reads a value instead of only moving it. It
is a named, switchable normalization with its own class in the public API. It follows a published
CEN rule that reads the same characters at the same place, and the ledger holds the rule, the
source and the scope.
