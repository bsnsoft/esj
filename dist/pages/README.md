# Pages of the packaging smoke test

*Part of [EN16931 Semantic JSON](../../README.md).*

Hybrid invoices for the cases `pages-*` of [`../cases.sh`](../cases.sh). Each carries the corpus
invoice `01.01a` in CII. The esj checks ([`docs/page-checks.md`](../../docs/page-checks.md)) look
for its values in the text of the pages, and the pages are what differs:

| File | Its pages | What the jar answers |
|---|---|---|
| `fonts.pdf` | the same six lines on six pages, each in another kind of font | every value on pages 1 to 6 |
| `differs.pdf` | a tenth of the amounts, and another account | `MISMATCH`: four amounts and the IBAN are not on the page, the other IBAN is named |
| `no-unicode.pdf` | the six lines in a font that does not say which characters it draws | not compared |
| `scan.pdf` | one picture and no text | not compared |

All four are VALID, exit 0: the checks take no part in the verdict.

The fonts of `fonts.pdf`, page by page:

| Page | Font | What says which characters its codes are |
|---|---|---|
| 1 | TrueType, not embedded | `WinAnsiEncoding` |
| 2 | a subset in the compact font format (CFF) | a `ToUnicode` map |
| 3 | Type 1 | the names of the glyphs, in `/Differences` |
| 4 | Type 0 with `Identity-H`, two bytes a code | a `ToUnicode` map |
| 5 | Type 3, whose glyphs are drawings | a `ToUnicode` map |
| 6 | Helvetica, one of the fourteen standard fonts, not embedded and without its widths | `WinAnsiEncoding`, and the widths the PDF library carries |

`no-unicode.pdf` has the font of page 4 without the map. The checks read the dictionary of a font
and never its program, so no page here needs one: the CFF font carries a stream that is no program,
and a PDF viewer draws pages 2 to 4 in a font of its own. The rendering of `esj render` is in the
cases as well, with a subset of a real TrueType font.

The files are written by [`Make.java`](Make.java), from the root of the repository:

```console
$ java dist/pages/Make.java
```

The invoice is from the KoSIT test suite ([`conformance/kosit/`](../../conformance/kosit/README.md),
Apache License, Version 2.0). The XMP packet is that of the example hybrid invoice
[`conformance/pdf/factur-x.pdf`](../../conformance/pdf/README.md). JDK 17, 21 and 25 wrote the same
bytes.
