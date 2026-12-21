# The profiles BASIC and EXTENDED, written by hand

The conformance corpus under `conformance/kosit/` holds XRechnung documents. ZUGFeRD / Factur-X
has 2 more profiles whose rules differ from the ones the corpus exercises: BASIC, which carries
fewer terms than EN 16931, and EXTENDED, which relaxes rules of it and adds lines that are no
invoice lines. The 3 documents here are written for this repository and exercise the pack
`factur-x/1.10/2026-12-08` ([`packs/SOURCES.md`](../../packs/SOURCES.md)). Nothing in them comes
from another source; the publisher's own examples are not in this repository.

| File | What it is | `esj validate` |
|---|---|---|
| `basic.xml` | an invoice of 2 lines under BASIC | `VALID` |
| `extended-sub-lines.xml` | an invoice of 5 lines under EXTENDED, 3 of them invoiced | `VALID` |
| `extended-wrong-sum.xml` | the same, with the amount of the heading counted into the sum of the lines (BT-106) | `INVALID`, `BR-FXEXT-CO-10` |
| `extended-sub-lines.esj.json` | what both importers build from `extended-sub-lines.xml`, pretty form | `VALID` |

## The lines of `extended-sub-lines.xml`

| BT-126 | Status | What it is | In the ESJ document |
|---|---|---|---|
| `01` | `GROUP` | a heading over the 2 lines below it, with their sum | no |
| `0101` | `DETAIL` | a lamp | `/BG-25/0` |
| `0102` | `DETAIL` | a mat | `/BG-25/1` |
| `0103` | `INFORMATION` | a remark without a price | no |
| `02` | none | a returned box, with a net price below zero | `/BG-25/2` |

A line with the status `GROUP` or `INFORMATION` adds to no total of the invoice. Both importers
leave it out and name it in a note (`LINE_NOT_COUNTED`). The status is an element other profiles
write with another meaning, so a document of any other profile keeps every line. ESJ is the core
invoice model: which line stands below which is not in the document.

The price below zero is what EN 16931 forbids with `BR-27` and EXTENDED admits. The native rule
pack goes on listing the rule, at the level information.

## What is measured

- `FacturXPackTest` in `esj-syntax`: which document gets the pack, and what the pack says about
  the 3 documents.
- `ExtendedLinesTest` in `esj-bindings`: both importers over `extended-sub-lines.xml`, the
  checked-in document, the notes, and the same document under other profiles.
- `XrLinesTest` in `esj-xr`: what the XSLT importer takes out of the source tree.
- `FacturXVerdictTest` in `esj-cli`: the verdicts, and the documents written back and embedded.
- `FacturXLevelsTest` in `esj-cli`: the rules of the native pack that each profile does not
  assert, computed from the artefacts.
