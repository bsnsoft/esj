# esj checks: does the page show the invoice?

*Part of [EN16931 Semantic JSON](../README.md).*

A hybrid PDF is one invoice twice: an XML document a program books, and pages a person approves.
Nothing in the file keeps the two alike. The esj checks ask whether the page shows what the XML
says: the IBAN, the invoice number, the date, the totals and the VAT, and on which page.

```console
$ esj validate dist/pages/differs.pdf
...
esj checks
  IBAN                       DE79 0000 0000 1234 5678 90: not on the page
    PAGE-IBAN-OTHER [warning] the IBAN of the invoice, DE79 0000 0000 1234 5678 90, is not in the text of the pages; the pages name another account, DE89 3704 0044 0532 0130 00
  invoice number             123456XX: page 1
  invoice date               2016-04-04: page 1
  total without VAT          314.86: not on the page
    PAGE-VALUE-MISSING [warning] the total without VAT 314.86 is not in the text of the pages
...
Container:        OK
Invoice:          VALID
Pages:            MISMATCH (not on the page: IBAN, total without VAT, total with VAT, amount due, VAT total, VAT amount)
$ echo $?
0
```

**The verdict does not change, and neither does the exit code.** The invoice is the XML. A page
that shows something else does not make it wrong; it means that somebody has to look before
somebody pays.

**ESJ takes no value from the page.** It holds the value of the XML and asks whether the text of
the page contains it. It does no optical character recognition and no layout analysis, and it does
not guess what a number means. The one thing it reports from a page is another IBAN.

## Where you see it

| | |
|---|---|
| `esj validate <pdf>` | the block above; `--output json` has the same under [`checks`](#the-json-member), with the place of every value |
| `esj validate --marked <file.pdf>` | a copy of the pages with a green box around every value found |
| `esj validate --report` | a section *esj checks*: value, result, page |
| [`esj view`](view.md) | the PDF tab shows the marked copy with the list beside it, the header names a mismatch |
| [`esj embed`](cli.md#embed) | a warning per value that is not on the page, before the file goes out; the file is written |
| [`esj serve`, `esj mcp`](serve.md) | `checks` in the result of `validate` |
| Java | [`PageChecks`](java-api.md#does-the-page-show-the-invoice) |

`--no-page-check` leaves the checks out of `validate`, `view` and `embed`.

## What is looked for

| Value | Term | It is on the page as |
|---|---|---|
| IBAN | every BT-84 that is an IBAN: country, length, check digits | the same letters and digits, whatever spaces, table cells or line breaks stand between them, in capitals or not |
| invoice number | BT-1 | the same characters. Spaces do not count, a hyphen and a dash are one. Not inside a longer number |
| invoice date | BT-2 | `19.11.2025`, `19.11.25`, `2025-11-19`, `11/19/2025`, `19. November 2025`, `Nov 19, 2025` and their like; months in German and English |
| totals | BT-109, BT-112, BT-115 | an amount, below |
| VAT | BT-110, and per VAT breakdown BT-117 | an amount, below |
| VAT rate | per VAT breakdown BT-119 | `19 %`, `19%`, `19,00 %`: the percent sign has to be there |

A zero is not looked for. Neither are the due date (pages say "14 days"), names, lines, and the
account a direct debit is drawn from (BT-91).

**An amount** is found in every usual spelling and in no other. For 1190.00:

| Found | Not the amount |
|---|---|
| `1.190,00` `1,190.00` `1190,00` `1 190,00` `1'190.00` | `11.190,00` `1.190,001` `1.190,10` `1.190,00 %` |
| `1'190.–` `1190,-` `1190,--` | `1.190.00` (one sign for thousands and decimals) |
| `EUR 1.190,00` `1.190,00 €` `€1,190.00` | |
| `€ 1.190` `1,190 Euro` `1190 EUR`: without decimals only beside the currency of the invoice, and only where the amount has no cents | `1190` `1.190` `1190 USD` |

A space sets thousands apart only where it is as narrow as a space between words: a quantity 1 in
the column before `119,00` does not make 1119.00. The sign does not count, because a credit note
may print −119,00 where the XML says 119.00, or the other way round.

**Another IBAN.** Where the IBAN of the invoice is not on the pages and they carry another valid
one, the finding is `PAGE-IBAN-OTHER` and names it. That is the case to stop a payment for. Where
the IBAN of the invoice is there, other accounts beside it are normal and not mentioned.

## What the answers mean

| Answer | When |
|---|---|
| on page n | the text of the page contains the value, where a reader sees it |
| not on the page | every page was read, and none contains it |
| not compared | the pages do not let that be said; the reason is beside it |

ESJ never guesses. Nothing is compared where a page is a picture without text (a scan), where the
fonts do not say which characters they draw, and where a bound was reached before all pages were
read. A single value is not compared where BT-84 is no IBAN, where the number of a VAT rate stands
on the page without a percent sign (a column headed *VAT %*), and where the month of the date is a
word in another language. What was found counts in every case.

Text that nobody sees does not count as found: invisible text, text outside the visible part of the
page, on a hidden layer, fully transparent or smaller than one point. If a value stands only there,
the finding says so. Text of form fields, stamps and notes that show on the page counts.

| Code | Severity | |
|---|---|---|
| `PAGE-IBAN-OTHER` | warning | the pages name another account |
| `PAGE-IBAN-MISSING` | warning | the pages name no valid account |
| `PAGE-VALUE-MISSING` | warning | another value is not on the pages |
| `PAGE-NOT-COMPARED` | info | all or some values were not compared, and why |

## What it does not notice

**The checks find mistakes. They are no protection against fraud.**

- A value counts wherever it stands. If the total of the XML is on the page as the price of an
  item, it is found, and the wrong total beside it goes unnoticed.
- White text on white paper, text under a picture and text cut off by a clipping path are taken for
  visible.
- Everything the table above does not list: names, addresses, line items, the due date, discounts.
- A mismatch does not say which of the two is right.

## The marked copy

`--marked <file.pdf>` writes the pages with a thin green box around each value that was found, up to
20 places a value. It is made for a person to look at, and so that nobody takes it for the invoice:
no attachment, no Factur-X and no PDF/A metadata, no script, no link, no form field, no signature,
and the title *Marked copy, not the invoice*. The same file gives the same bytes. Boxes are right
on turned and cropped pages. `esj view` writes the copy beside its page and leaves the received file
as it came.

`--marked` needs a file, not `-`, and refuses the input itself and `--no-page-check` (exit code 2).
If the copy cannot be written, or the input is no PDF, the run ends with exit code 6 unless the
verdict is INVALID, as with `--report`.

## The JSON member

`checks` is `null` where the input is no PDF, where the invoice in it could not be read and with
`--no-page-check`. Otherwise:

```json
{
  "status": "mismatch",
  "reason": null,
  "detail": null,
  "pages": 1,
  "pagesRead": 1,
  "values": [
    {
      "kind": "invoice-number",
      "path": "/BT-1",
      "value": "RE-2026-0042",
      "status": "found",
      "reason": null,
      "count": 4,
      "occurrences": [
        {
          "page": 1,
          "text": "RE-2026-0042",
          "boxes": [
            { "left": 56.69, "bottom": 546.53, "right": 108.72, "top": 554.37 }
          ]
        }
      ],
      "otherIbans": []
    }
  ],
  "findings": []
}
```

| Member | |
|---|---|
| `status` | `match`, `mismatch` or `not-compared`; of a value `found`, `missing` or `not-compared` |
| `reason` | why not compared: `no-text`, `unreadable-text`, `bound`, `failed`, `no-values`; of a value also `not-an-iban`, `no-percent-sign`, `unknown-month`, and `invisible` for a missing one; else `null` |
| `detail` | the reason in words about this file, or `null` |
| `kind` | `iban`, `invoice-number`, `invoice-date`, `net-total`, `gross-total`, `amount-due`, `vat-total`, `vat-amount`, `vat-rate` |
| `count`, `occurrences` | how often the pages show the value (counting stops at 1000) and the first 20 places; `text` is the value as printed |
| `boxes` | in points of the PDF user space of that page, before any `/Rotate`; more than one where the value goes over a line break or several cells |
| `otherIbans` | for a missing IBAN, the valid ones the pages name instead |

## Limits

A page is a program written by whoever made the file, so the reader is written for a hostile one.
ESJ interprets the text operators of the content streams itself. It opens no font program, decodes
no picture, runs no JavaScript and looks up no font of the system, so the answer does not depend on
the machine. The file is opened once more for the check, with a budget of its own, and whatever goes
wrong ends in *not compared*.

| Bound | Default | `PageCheckOptions` |
|---|---|---|
| pages read, from the front and from the back, because totals stand at the end | 100 | `withMaxPages` |
| characters on all pages | 1,000,000 | `withMaxGlyphs` |
| operators of the page descriptions | 5,000,000 | `withMaxOperators` |
| bytes the content and the font maps decode to | 32 MiB | `withMaxContentBytes` |
| time | 5 s, and never more than a quarter of what is left of `--max-runtime` | `withMaxDuration` |
| places reported per value | 20 | `withMaxOccurrences` |

One page holds at most 100,000 characters, one content stream 4 MiB, one font map 1 MiB, and forms
nest at most 16 deep. The bounds of the container ([`pdf-input.md`](pdf-input.md#limits)) hold as
well. An invoice of a few pages takes some milliseconds.
