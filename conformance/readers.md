# Two readers, one corpus

*Part of [EN16931 Semantic JSON](../README.md).*

There are two ways into the semantic model in this repository, and they share no code but the
decisions of `esj-core` both have to make alike: which lines of a ZUGFeRD / Factur-X EXTENDED
document are no invoice lines, which due date of several payment terms is BT-9, which code of
UNTDID 2005 the UNTDID 2475 code of a CII tax point date (BT-8) stands for, which scheme a party
identifier keeps, which schemes tell a tax registration and go without a note, and what an
amount written with zeros beyond the second fraction digit is reported as.

The **streaming reader** (`esj-bindings`) pulls a document one element at a time and matches
each element against the binding tables of `model/bindings/`. It holds one element and the
values it has produced, so eighty megabytes cost seconds; what "one element" is bounded by is
at the end of this page. It is the default of the command line tool and the reader that writes
the ESJ documents under `esj/`.

The **XSLT path** (`esj-xr`) hands a document to the vendored XRechnung visualization
stylesheets and maps the business term identifiers of the XR tree they produce to semantic
paths. It does not scale — source tree, XR tree and mapping in memory, so eighty megabytes cost
minutes and gigabytes (`../docs/deployment-measurements.md`) — and it stays in the product as
the oracle; `esj convert --importer xslt` reads with it.

This page is the record of where the two disagree: every instance of the corpus read both ways,
every differing semantic path traced to a cause, every cause classified. The corpus is 41 cross
industry invoices and 45 UBL **Invoices**, so it measures `model/bindings/cii.json` and
`model/bindings/ubl-invoice.json`; the credit note table is measured by the hand-written
document of `creditnote/`, below. `readers.json` carries the same as data, and
`ReaderCorpusTest` recomputes it and fails if a difference is not one this page explains.

## Which registry each door starts from

`ReaderOptions` — the library door — starts from the core registry **with** the XRechnung
extension. `esj convert` and the other commands start from the **core** registry alone and take
`--extension xrechnung` to add it: the tool is the process boundary, where the smaller model is
the conservative default. Everything measured below, and every document under `esj/`, is the
registry with the extension; reading the four extension instances without it turns the sub
invoice lines into ten `UNKNOWN_TERM` observations. So:

```text
esj convert --extension xrechnung --to esj <instance>
```

## Summary

| Measure | Instances |
|---|---:|
| `identical` — the two readers produce the same canonical bytes | 80 |
| `differing` — at least one semantic path differs | 6 |
| `total` — instances in the corpus | 86 |

Six semantic paths differ over the whole corpus, in six instances.

## The causes

| Cause | Kind | Instances | Paths |
|---|---|---:|---:|
| `object-identifier-as-supporting-document` | overcome | 6 | 6 |

**Kind** says who is right. *Overcome* is a limitation of the XSLT path that the streaming
reader does not have. *Open* would be a difference neither reader can settle, its cause a fact
missing or wrong in the binding tables; the corpus reaches none in this release, and the two
that stood here until this release are corrections of the tables now. *Constrained* is a class of document the streaming reader
refuses and the XSLT path reads; the corpus reaches none of that either, and one is known, the
resource bound in "Where the streaming reader gives way". The corpus alone would read as though
the streaming reader were strictly the better of the two, and it is not: the differences a
broken document reaches go the other way.

### Closed in 1.7.0: `line-object-identifier-scheme`

Until 1.7.0 six CII instances differed at `/BG-25/*/BT-128`: CII writes the scheme of the
invoice line object identifier as the sibling element `ram:ReferenceTypeCode`, the stylesheet
writes a scheme only from an attribute of the identifier, and so the XSLT path lost `ABZ` where
the streaming reader, following the flag `scheme-as-sibling-element` of the table, kept it.
The XSLT path now finds the sibling by the source path the stylesheet writes into `xr:src` and
keeps the scheme too, for BT-128 and for the invoiced object identifier BT-18, which is written
the same way.

### `object-identifier-as-supporting-document`

*Overcome.* Six paths, one per UBL instance that carries an invoiced object identifier, all
of them `/BG-24/*/BT-122` and all of them read by the XSLT path alone.

UBL writes BT-18 into `cac:AdditionalDocumentReference` with the document type code `130`, the
element BG-24 stands on. The source model states that condition on BT-18 and leaves it off
BG-24 and its four terms, and the stylesheet has the same gap, so a document that states an
invoiced object identifier gains a supporting document group whose only value is that
identifier read a second time as BT-122. `model/bindings/ubl-invoice.json` and
`ubl-creditnote.json` carry the exclusion as a correction, with the CEN validation artefact of
`packs/` as its reason, so **the streaming reader is right here** and the six documents under
`esj/` lost one BT-122 each; `bindings/crosscheck.md` names the difference against the
stylesheet.

## What the readers report over the corpus

Nothing, on either path, and `ReaderCorpusTest` holds that. Until 1.7.0 the XSLT path reported
89 dropped supplementary components — the schemes `VA`, `FC` and `VAT` that tell a tax
registration (BT-31, BT-32, BT-48, BT-63) and `SEPA` at the bank assigned creditor identifier
(BT-90), on nearly every invoice — and the streaming reader reported 34 `DUPLICATE_PATH` at
`/BG-16/BT-81` and `/BG-16/BT-83`, where an invoice repeats its payment means. The first said
nothing about any document; every well-formed invoice writes those schemes, so both readers
drop them without a note now, and report any other scheme at those terms. The second said
less than it seemed: the repeated elements carry the same code and the same reference, which
is one value and no loss. Both readers now take the same value said twice as one, at any path,
and report a second value that differs — the XSLT path too, which until then merged repeated
payment means before the mapper saw them.

## The same gap in the cross industry invoice

The cross industry invoice writes four references into `ram:AdditionalReferencedDocument` and
tells them apart by `ram:TypeCode`: `50` is BT-17, `130` is BT-18, `916` is BG-24. The source
model states that condition for BT-17, BT-18 and BT-122 and leaves it off BG-24, BT-123,
BT-124 and BT-125; the stylesheet has the same gap. `model/bindings/cii.json` carries the
condition as a correction, so the two readers part here as well. Every instance of this corpus
writes its supporting document before any other reference, so nothing above shows it; a
document that writes a tender reference first has the supporting document at `/BG-24/0/…` for
the streaming reader, where the standard puts it, and at `/BG-24/1/…` for the XSLT path. An
occurrence index is part of a semantic path, so that is a wrong document and not a spare
group. `StreamingReaderTest` holds the corrected behaviour.

## One difference beyond the corpus

UBL requires `cac:OrderReference/cbc:ID` as soon as the sales order reference BT-14 is
written, and the `conventions` member of `model/bindings/ubl-invoice.json` says what stands
there where a document states no purchase order reference. The streaming reader knows that
value and leaves BT-13 out, with a `CONVENTION_NOT_READ` note; the vendored stylesheets read
it as BT-13, which is a reference nobody made.

| Cause | Kind | Paths |
|---|---|---:|
| `order-reference-convention` | overcome | 1 |

No instance of the corpus carries it — the suite writes a placeholder of its own at that
element — so `readers.json` records it under `beyondTheCorpus` and `ReaderCorpusTest` runs both
readers over a document written for it. `../writers/ubl-roundtrip.md` says what the writer
writes there.

## What a broken document reaches

No instance of this corpus reaches one of these. Each is a term the source carries and one
reader does not; both readers hold to the rule that nothing the source carries is dropped in
silence.

An **identifier without the identification scheme its term requires** — BT-34, BT-49, BT-157,
BT-158 — is kept by both readers, which report `COMPONENT_MISSING` at its path. The model layer
reports `ESJ-L2-COMPONENT-MISSING` there and `BR-62` to `BR-65` fire over the document either
reader builds. Until this release the streaming reader dropped the value instead, and
`rules/ledger.md` recorded the four rules as differences against the official artefacts; it
records them as agreeing now.

A **term the binding selects by the scheme its identifier states** is the reverse: a CII tax
registration is BT-31 or BT-32 by the scheme on it, and one that states neither is neither.
Both readers report it — from the binding table in the streaming reader, from `XrCoverage` in
the XSLT path — and write no value, because no term of the model would hold one. The CII
global identifier of a party goes the other way: a document that states one without a scheme
is conformant, so `model/bindings/cii.json` binds it without the condition and both readers
keep it as BT-29, BT-46, BT-60 or BT-71. Until 1.7.0 the stylesheet's condition made the XSLT
path lose it; that path now reads the identifiers of the parties from the source document, in
the order of the document, as the streaming reader does.

A **CII tax representative's tax registration** is bound by the VAT scheme, as the CEN syntax
binding binds it, so the streaming reader reads BT-63 from that registration and reports any
other. The stylesheet reads the registration whatever its scheme, so the XSLT path states a
BT-63 that is not a value added tax identifier and `BR-56` cannot be raised on it. This one
cannot be corrected here: the choice is made inside the vendored, unmodified stylesheet.

A **CII direct debit without payment means** — a mandate reference (BT-89) in the payment
terms and a creditor identifier (BT-90) in the settlement, with no
`ram:SpecifiedTradeSettlementPaymentMeans` — reaches both readers at `/BG-16/BG-19/…`. The
stylesheet builds the direct debit only inside the payment instructions, one per payment means,
so until 1.7.0 the XSLT path lost both terms without a note, and the remittance information
BT-83 in the settlement with them; it now reads the three elements from the source document and
places them as the streaming reader does, wherever no payment means states a type code. A
payment means without a type code is still selected by nothing on that path, and `XrCoverage`
reports the payment instructions below it as lost.

A UBL **bank assigned creditor identifier without a payment mandate** — a party
identification with the scheme `SEPA` and no `cac:PaymentMandate` — was lost the same way,
because the stylesheet builds the direct debit only for a mandate; the XSLT path places it now
as well.

A **term written in both of its spellings, with two different values** — a CII party with a
`ram:ID` and a `ram:GlobalID`, a payment account with a `ram:IBANID` and a `ram:ProprietaryID` —
keeps one value on each path. For the identifier of a party both paths keep the same one since
1.7.0: the first in the order of the document, unless a later one carries a scheme and the first
does not, and both report the other as `DUPLICATE_PATH`. For the payment account the stylesheet
reads the proprietary identifier first, so the XSLT path keeps that one and reports the IBAN,
where the streaming reader keeps the IBAN; which should win the standard does not say. The same
value in both spellings is one value on both paths.

A **scheme on a party's `ram:ID`** in CII — the element the binding gives no scheme — is read
the same way by both readers since 1.7.0. A code of ISO/IEC 6523 is kept: business rule `BR-CL-10`
asks exactly that of the scheme of a party identifier, so keeping it cannot turn a valid invoice
into an invalid one, and it is what the document meant. Any other scheme is dropped, the
identifier kept, and the report says so (`COMPONENT_DROPPED`). The official CII artefacts
reject such a document anyway — their `BR-CL-11` checks every `ram:ID` with a scheme, tax
registrations aside, against the same list — so the verdict does not hang on the choice, and
the semantic document carries no scheme the standard refuses. Until 1.7.0 the streaming reader dropped every such scheme without a note
and the XSLT path kept every one.

A **CII date whose format qualifier is not the eight-digit one** the binding names reaches
neither reader, and the streaming reader reports it while the XSLT path does not.

One difference here is between the two **syntaxes**. CII binds BT-31 and BT-32 by the scheme
each states, so a registration under a third scheme is neither and is reported; UBL binds
BT-31 by the value added tax scheme and BT-32 by the negation of it, as the source model and
the CEN binding state, so the same registration is BT-32 there. Both readers agree within each
syntax. `rules/mutations/mutations.json` measures the shape as
`near-tax-registration-without-scheme-{cii,ubl}`.

An **amount whose source notation carries more fraction digits than its semantic data type**
— `319.860` against a type of two decimals — is reported as `SCALE_REDUCED` by both readers
since 1.7.0; until then only the XSLT path said so.

A **tax category without its tax type** — a CII `ram:ApplicableTradeTax` or
`ram:CategoryTradeTax` without `ram:TypeCode`, a UBL tax category without its tax scheme — is
read by the stylesheet, which does not look, and not by the binding, which selects the category
code by `VAT`. The streaming reader keeps the rate and reports the code it leaves out
(`UNPLACEABLE`); until 1.7.0 it left it out without a note, because another part of the same
element was read. The documents differ, and the difference stays; it is in the table below.

## Differences that stay

`ReaderVariantsTest` runs both readers over every XML document of `conformance/` and over
variants of the two comprehensive instances `01.02` with one element of the settlement, of a
party or of the first line removed at a time, where the result is still valid against the XML
schema of its syntax — about four hundred documents, in seconds. Every document must read to
the same values and the same semantic digest on both paths, except for these differences, which
the test carries in the same table and fails on if one is no longer reached:

| Difference | Where | Paths | Who is right |
|---|---|---|---|
| object-identifier-as-supporting-document | a UBL document stating BT-18 | `/BG-24/*/BT-122`… | the streaming reader, see above |
| sub-credit-note-line | a UBL credit note with sub lines | `/BG-25/*/BG-DEX-01/…` | the streaming reader, see below |
| tax-category-without-type | a tax category without its tax type | BT-95, BT-102, BT-118, BT-151 | the binding; the streaming reader reports it |
| payment-means-without-code | a payment means without its type code | `/BG-16/…` | the streaming reader; both report it |
| tax-registration-without-scheme | a UBL tax registration without its tax scheme | BT-31, BT-32, BT-48, BT-63 | open: the streaming reader reads it as BT-32, the stylesheet not at all; both report it |

The stylesheet writes BT-24 of a UBL document whether or not the document states one; the XSLT
path no longer reports such an element as empty, because the document has none.

## The credit note

The corpus holds no UBL credit note, so `model/bindings/ubl-creditnote.json` — 195 bindings —
would otherwise be exercised by nothing here. `creditnote/credit-note_ubl.xml` is written for
it, `creditnote/README.md` says what is in it, and `CreditNoteReaderTest` reads it both ways as
this page does the corpus. Four defects of that table were found the moment the document
existed, all four in its `corrections` member now: BT-11 bound to every additional document
reference, BT-18 bound with a document type code that is not in the code list of the element,
the buyer and tax representative VAT identifiers bound without the condition that tells value
added tax from another tax, and BG-24 bound to every additional document reference.

One difference remains between the two readers on that document, the credit note's share of the
cause above:

| Cause | Kind | Paths |
|---|---|---:|
| `supporting-document-type-130` | overcome | 4 |

The table keeps BG-24 off the `cac:AdditionalDocumentReference` whose document type code is
130 or 50, because those two carry BT-18 and BT-11; the stylesheet leaves out only the one
whose code is 50. The stylesheet therefore reads the invoiced object identifier as a
supporting document as well, and the index of the real one moves by one.
`creditnote/README.md` prints the four paths.

`creditnote/04.01a-CREDITNOTE_ubl.xml`, the extension instance 04.01a written as a credit note,
adds a second cause, `sub-credit-note-line` (overcome, 114 paths): the stylesheet reads the terms
of a `cac:SubCreditNoteLine` from absolute paths of the credit note line, so every sub line
carries the values of the first line of the document, and it reads no nested sub line. The
streaming reader reads the sub lines from the table, and the document it builds differs from the
invoice instance at `/BT-3` alone. `creditnote/README.md` says more; `CreditNoteExtensionTest`
holds it.

## Where the streaming reader gives way

One class of document this reader refuses and the XSLT path reads; no instance of the corpus
is of that class.

An element the reader holds whole to decide a condition over it is held within
`--max-buffered-bytes` and `--max-buffered-elements`, and both refuse the **document** rather
than one term. The embedded attachment BT-125 sits inside such an element, so the byte bound
leaves room for a binary value of the size the limits admit: 33 MiB against the 32 MiB the
default limits give one binary value. The element bound has no equivalent in the XSLT path: a
document reference with more than a hundred thousand children is refused here and read there,
because those elements cost heap without costing a byte of content. `StreamingReaderTest`
holds both bounds.

## Reproducing this

```text
mvn -B -q -pl esj-bindings test
```

`ReaderCorpusTest` reads all 86 instances both ways on every build, so this page cannot drift
away from the code without the build saying so.
