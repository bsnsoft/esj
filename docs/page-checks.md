# esj checks: does the PDF show the invoice?

*Part of [EN16931 Semantic JSON](../README.md).*

A hybrid PDF is one invoice twice: data a program books, and pages a person approves. Nothing in
the file keeps the two alike. ESJ looks for the IBAN, the invoice number, the dates, the totals and
the VAT of the data in the PDF, and names the page. Another account in the PDF makes the answer
*Betrug möglich* / *Possible fraud*; a missing amount is a point to check
([`answer.md`](answer.md)).

```console
$ esj validate dist/pages/differs.pdf
...
esj checks
  IBAN                       DE79 0000 0000 1234 5678 90: not in the PDF
    PAGE-IBAN-OTHER [warning] the IBAN of the invoice, DE79 0000 0000 1234 5678 90, is not in the text of the pages; the pages name another account, DE89 3704 0044 0532 0130 00
  invoice number             123456XX: page 1
  invoice date               2016-04-04: page 1
  total without VAT          314.86: not in the PDF
    PAGE-VALUE-MISSING [warning] the total without VAT 314.86 is not in the text of the pages
...
Container:        OK
Invoice:          VALID
Pages:            MISMATCH (not in the PDF: IBAN, total without VAT, total with VAT, amount due, VAT total)
$ echo $?
0
```

**The verdict does not change, and neither does the exit code.** The invoice is the XML. A page
that shows something else does not make it wrong; it means that somebody has to look before
somebody pays.

**ESJ takes no value from the page unless the page says what it is.** It holds the value of the XML
and asks whether the text of the page contains it. It does no optical character recognition and no
layout analysis, and it does not guess what a number means. Where a value is missing, it reports
what a person reads in its place, and only that: another IBAN, a date with a label right before it
or a column head right above it, an invoice number behind its label or joined to the number of the
XML, and the days of the terms of payment
([below](#what-the-page-names-instead)).

**The checks cannot cost a run its verdict.** They have a budget and a clock of their own, and they
look for room on the heap before they take it. Whatever a page does to them ends in *not compared*,
and the run goes on.

## Where you see it

| | |
|---|---|
| `esj validate <pdf>` | the block above; `--output json` has the same under [`checks`](#the-json-member), with the place of every value |
| `esj validate --marked <file.pdf>` | a copy of the pages with a green box around every value found |
| `esj validate --report` | the points in the answer at the top, and the section *Im PDF gefunden* / *Found in the PDF* with value, result and page in the technical report |
| [`esj view`](view.md) | the view *PDF* shows the marked copy; the card names what is missing; *Details* has the table *Im PDF gefunden* |
| [`esj embed`](cli.md#embed) | a warning per value that is not in the PDF, before the file goes out; the file is written |
| [`esj serve`, `esj mcp`](serve.md) | `checks` in the result of `validate` |
| Java | [`PageChecks`](java-api.md#does-the-page-show-the-invoice) |

`--no-page-check` leaves the checks out of `validate`, `view` and `embed`.

## What is looked for

| Value | Term | It is on the page as |
|---|---|---|
| IBAN | every BT-84 that is an IBAN: country, length, check digits | the same letters and digits, whatever spaces, table cells or line breaks stand between them, in capitals or not. One sign out of `-` `.` `/` `_` `·` may stand between two blocks of four |
| invoice number | BT-1 | the same characters, in capitals or not. Spaces do not count, a hyphen and a dash are one. Not inside a longer number, and not inside an account number. Where it has four digits or more, also with up to three letters joined to it by `/` `-` `_` `.`: `4711008/T`, `RE-4711008`; the place takes the whole of it. A number of the XML with such letters is found without them only behind a label: `Rechnungsnummer 4711008` |
| invoice date | BT-2 | `19.11.2025`, `19.11.25`, `2025-11-19`, `11/19/2025`, `19. November 2025`, `Nov 19, 2025` and their like, `19 11 2025` and `20251119` where no other number stands beside them; months in German and English |
| delivery date | BT-72 | a date, as the invoice date. Where it is the invoice date, one date on the page is both. Also its month with the year, or a range of dates it lies in; [below](#the-time-of-supply) |
| invoicing period | BT-73 and BT-74, each day on its own | a date, as the invoice date, and `01.12. – 31.12.2026` or `1.12. bis 31.12.2026`. A period of whole months also as the month: `Dezember 2026`, `Dez. 2026`, `December 2026`, `12/2026`, `12.2026`, `2026-12`, and over two months `November – Dezember 2026`. Any other period by the month of each day: the first day by its month, the last by its own, as in `03/2026 – 03/2027` for 1 March 2026 to 20 March 2027; [below](#the-time-of-supply) |
| due date | BT-9 | a date, or a payment period in days; [below](#the-due-date) |
| totals | BT-109, BT-112, BT-115 | an amount, below |
| VAT | BT-110, and per VAT breakdown BT-117 | an amount, below. One breakdown with the amount of the total is listed once, as the total |
| VAT rate | per VAT breakdown BT-119 | `19 %`, `19%`, `19,00 %`: the percent sign has to be there |

A zero is not looked for. Neither are names, lines, the periods of single lines (BT-134, BT-135) and
the account a direct debit is drawn from (BT-91).

**An amount** is found in every usual spelling and in no other. For 1190.00:

| Found | Not the amount |
|---|---|
| `1.190,00` `1,190.00` `1190,00` `1 190,00` `1'190.00` | `11.190,00` `1.190,001` `1.190,10` `1.190,00 %` |
| `1'190.–` `1190,-` `1190,--` | `1.190.00` (one sign for thousands and decimals) |
| `EUR 1.190,00` `1.190,00 €` `€1,190.00` | `1190 USD` |
| `€ 1.190` `1,190 Euro` `1190 EUR`: without decimals beside the currency of the invoice, where the amount has no cents | `RE-1190` |

Where 1190 stands alone it may be the amount, a quantity or a year, so the value is *not compared*.
Thousands may be grouped as in India: `1,00,000.00`.

A space sets thousands apart only where it is as narrow as a space between words: a quantity 1 in
the column before `119,00` does not make 1119.00. Where the space is that narrow, `1 119,00` is
1119.00, and 119.00 is *not compared*: it may be the amount behind a quantity. The sign does not
count, because a credit note may print −119,00 where the XML says 119.00, or the other way round.

**Another IBAN.** Where the IBAN of the invoice is not in the PDF and they carry another valid
one, the finding is `PAGE-IBAN-OTHER` and names it, also where not every page could be read. That is
the case to stop a payment for. Where the IBAN of the invoice is there, other accounts beside it are
normal: they are no finding, and the list names them in one line under the IBAN.

Nobody knows the other account beforehand, so it has to look like one in every respect:

- the letters and digits its country puts at each place, and check digits that are right;
- in one piece, in blocks of four, set apart as its country sets apart bank and account, or one sign to
  a box. A line or a cell may end where a block ends, or behind the country code;
- a word may stand right before it (`KontoDE89…`) and right behind it (`…00BIC`), a digit may not.

A VAT number and the digits of the next column are therefore no account. An account written in another
way goes unreported.

## The due date

A page seldom prints the due date. It says `Zahlbar innerhalb von 30 Tagen`, and the XML states the
invoice date and 30 days. So the due date is looked for in this order:

| | The page | Answer |
|---|---|---|
| 1 | shows the date | found |
| 2 | names a payment period of N days, the invoice date and N days on the calendar are the due date, and the same statement names no longer period without discount | found, as N days from the invoice date |
| 3 | grants a cash discount for N days and a longer period without it in the same statement, and the due date is the end of the discount | not in the PDF: `PAGE-DUE-DATE-DISCOUNT` |
| 4 | anything else | not compared, for information |

Case 3 is the one to look at. The XML says the invoice is due after 10 days, the page grants 30:

```text
  due date                   2026-12-11: not in the PDF
    in the PDF: 2026-12-31
    PAGE-DUE-DATE-DISCOUNT [info] the due date 2026-12-11 is the last day of the cash discount: the XML is due after 10 days, the pages grant 30 days without discount, until 2026-12-31
```

Case 4 weighs nothing: the file stays a match. A page may give its terms in words no check reads,
and a due date on the invoice date is not compared at all (`invoice-day`).

A period is N days where the page writes `30 Tage`, `30 Tagen`, `30 T.`, `30 Kalendertage`, `30 days`,
`30 calendar days` or `net 30`. It counts only in a statement about payment: a clause with a word such
as *Zahlung*, *zahlbar*, *Zahlungsziel*, *netto*, *ohne Abzug*, *Skonto*, *fällig*, *payment*,
*payable*, *net*, *discount* or *due*, and the clauses that stand next to it with nothing but numbers,
days and percentages, as `10 Tage 2 %` on a line of its own. A statement goes over commas and line
breaks; a clause about something else ends it. A clause that speaks of complaints, withdrawal, return,
warranty or delivery is never one about payment, so `Reklamationen innerhalb von 30 Tagen` beside
`10 Tage 2 % Skonto` raises no finding. A period grants a discount where a percent sign, *Skonto* or
*discount* belongs to it and *netto*, *net* or *ohne Abzug* does not.

With `10 Tage 3 %, 20 Tage 2 %, 30 Tage netto` a due date after 30 days is found, one after 10 or 20
days is case 3, and any other is case 4.

**Measured on the invoices of one program.** There the delivery date was on the page in 130 invoices
of 130, both days of the period in 110 of 110, and the due date as a date in 1. In the other 129 the due
date was the invoice date and the longest period the page names. Pages of other programs may word
their terms otherwise; then the due date is *not compared*.

## The time of supply

German law lets an invoice name the calendar month of the supply instead of a day (§ 31 Abs. 4
UStDV), and BT-72 has to be a day. So a program writes the first or the last day of the month into
the XML, or the day of the delivery note, and the page says `Leistung im Dezember 2026`. Many pages
say nothing of the time of supply at all: `Lieferdatum siehe Lieferschein`, `KW 50`. The delivery date
and the two days of the invoicing period are therefore looked for in this order:

| | The page | Answer |
|---|---|---|
| 1 | shows the date | found |
| 2 | names the month it lies in, with the year: `Dezember 2026`, `Dez. 2026`, `December 2026`, `12/2026`, `12.2026`, `2026-12` | found, as its month (`month`) |
| 3 | for a delivery date: prints a range of two dates it lies in, `01.12.2026 – 15.12.2026`, that is not the invoicing period of the XML | found, in a range (`in-a-range`) |
| 4 | was read in full and shows no complete date apart from those of the invoice | not compared, for information (`no-other-date`) |
| 5 | shows another complete date | not in the PDF |

Case 2 is for a delivery date, and for each day of a period that is not made of whole months: the first
day needs its month, the last day its own, wherever they stand, in one line or two. A
period of whole months is found as the month in case 1, because the month is the period. A month
in a date, as in `15. Dezember 2026` or `15.12.2026`, is that date and no month of its own, and a
month of another year is none.

**A complete date** is one in the spellings of the invoice date above, valid on the calendar, in the
years from two before to two after the invoice date, so that a phone number or an article number is
none. It belongs to the invoice where the XML states it anywhere: the invoice date, the tax point
date, the due date, the date of a preceding invoice, the delivery date, the days of the invoicing
period and of the periods of the lines (BT-2, BT-7, BT-9, BT-26, BT-72, BT-73, BT-74, BT-134, BT-135).
An order date or the date of a delivery note does not, and then the delivery date is missing, as
before. Where `03.04.2026` may be the 3rd of April or the 4th of March, it belongs to the invoice if
either is one of its dates. Text nobody sees names no date.

Case 4 weighs nothing, as a due date that was not compared. It needs all text of the pages read and
an invoice date to count the years from; without one the value is missing.
The invoice date itself is as strict as before: a page without it misses it.

## What the page names instead

Where a value is missing, `onPage` of the value says what the pages show in its place, and the
finding ends with it: `the delivery date 2026-05-14 is not in the text of the pages; the pages name 2026-05-15`.
`esj validate`, the report and `esj view` show it as *On the page: 15.05.2026*. ESJ names a value of
the page only where the page says what it is:

| Value | Named where |
|---|---|
| invoice number | a number stands right behind a label (`Rechnungsnummer`, `Rechnungs-Nr.`, `Belegnummer`, `Invoice no.`, `Invoice number`, or a word that ends in `rechnung` or `gutschrift` followed by `Nr.` or `Nummer`, such as `Sammelrechnung Nr.` or `Einkaufsgutschrift Nr:`) in the same line; or the number of the XML stands with more joined to it than three letters: `4711008/2`, `2026-4711008`, `4711008-01` |
| invoice date | a date stands right behind `Rechnungsdatum`, `Belegdatum`, `Datum der Rechnung`, `Invoice date`, or right below it as the head of a column |
| delivery date | the same with `Lieferdatum`, `Leistungsdatum`, `Liefertag`, `Datum der Lieferung`, `Datum der Leistung`, `geliefert am`, `Leistung vom`, `Delivery date`, `Date of supply`, `Delivered on` |
| invoicing period | a date behind `Leistungszeitraum`, `Abrechnungszeitraum`, `Lieferzeitraum`, `Billing period`, `Service period` is its first day, and the date behind it after `bis`, `to` or a dash its last: `Leistungszeitraum 01.03.2026 bis 31.03.2027` names 2027-03-31 for a last day of 2027-03-20 |
| due date | the same with `fällig am`, `Fälligkeitsdatum`, `zahlbar bis`, `Zahlungsziel`, `Due date`, `Payable by` |
| due date, cash discount | the last day of the discount the page grants: the invoice date and the days of the page |

*Lfd.*, *Lfs.-Nr.* and *Lieferschein vom* are no label of a delivery date. A head of a column counts
where it stands right above the date, over it, and at most two and a half lines away. A date that may
be read two ways (`05/06/2026`) is named only with dots, day first. Up to three values are named, the
first in the order of the pages. A value that was found names nothing.

For a due date, `days` is the payment period the XML states (the due date less the invoice date),
and `pageDays` the days the page grants without discount, or for a payment period it was found as.
`onPage` of a due date that ends a cash discount names the last day of the discount the page
grants, with the days on the page as its place.

An invoice number that is a part of an IBAN or of a longer number, or an article number behind
another label, is never named.

## What the answers mean

| Answer | When |
|---|---|
| on page n | the text of the page contains the value, where a reader sees it |
| not in the PDF | every page was read, and none contains it |
| not compared | the pages do not let that be said; the reason is beside it |

ESJ never guesses, and a false alarm is worse than none. What is not found on the pages is *not
compared* where

- a page is a picture: a scan without text, or one with a stamp on it and hidden text behind it;
- the file leaves it to the viewer to draw its form fields, or a note on the page;
- the fonts do not say which characters they draw;
- a bound was reached before all pages were read, or the file takes more memory than the run has left.

A single value is not compared where

- the IBAN is missing, the text names no account at all, and the pages carry pictures or drawings: a
  letterhead often is one, and the account stands in it. Where the text names another account, of the
  invoice or not, the IBAN is missing. So is an amount, a number or a date, whatever pictures there are;
- the number of a VAT rate stands on the page without a percent sign (a column headed *VAT %*), a
  whole amount without a currency, or an amount right behind another number;
- the month of the date is a word in another language;
- a delivery date or a day of the invoicing period is not on pages that name no other date;
- BT-84 is no IBAN, or the XML states something that is no amount or date.

What was found counts in every case, also on a page that was not read to its end.

**The answer for the file** is `mismatch` where a value is missing. Otherwise it is `not-compared` where
a value may stand on what was not read of the pages, and always where something a payment depends on was
not compared, whatever the reason: an account, the total with VAT or the amount due. A due date that
was not compared never counts, and neither does a time of supply on pages that name no other date. The last lines of
`esj validate`, the report and the header of `esj view` name it and say why. In every other case it is
`match`, also where a rate has no percent sign beside it.

If the page reads `1 336,90 EUR` and the XML states 336.90, the page may mean one item for 336.90 or a
total of 1,336.90. ESJ does not guess, and the file is no match.

Text that nobody sees does not count as found: invisible text, text outside the visible part of the
page or outside the box of its form, on a hidden layer, fully transparent, or lower or narrower than
one point. On a page smaller than A4 the point shrinks with the page. If a value stands only there,
the finding says so. Text of form fields, stamps and notes that show on the page counts. A form field
does not count where the file tells the viewer to draw its fields anew (`/NeedAppearances`), and
neither do the words on a button.

| Code | Severity | |
|---|---|---|
| `PAGE-IBAN-OTHER` | warning | the pages name another account |
| `PAGE-IBAN-MISSING` | warning | the pages name no valid account, or another one of the invoice, which the message names |
| `PAGE-VALUE-MISSING` | warning | an amount or the invoice number is not in the PDF |
| `PAGE-VALUE-MISSING` | info | a date or a VAT rate is not in the PDF |
| `PAGE-DUE-DATE-DISCOUNT` | info | the due date ends the cash discount, and the pages grant longer without it |
| `PAGE-NOT-COMPARED` | info | a value was not compared, and why; one finding for all of them where none was |

A date or a rate that differs is a small difference for the [answer](answer.md#how-much-a-difference-between-page-and-data-weighs):
it is shown, and it makes no point. An account on the page in another country than the account of
the data makes the answer *Betrug möglich* / *Possible fraud*.

## What it does not notice

**The checks find mistakes. They are no protection against fraud.** Who wrote the XML is another
question, and the [domain signature](signature.md) answers it. It does not cover the pages either.

- A value counts wherever it stands. If the total of the XML is on the page as the price of an
  item, it is found, and the wrong total beside it goes unnoticed.
- Some text counts as visible that nobody sees: white on white paper, under a picture or a filled
  area, cut off by a clipping path, faded out by a soft mask, used as a clipping path nothing fills, on
  a layer that is switched off for the screen only.
- A payment code (QR code) on the page is a picture and is not read. It may name another account than
  the text beside it.
- Text set on a curve is read letter by letter, not as a number.
- What a viewer writes into a form field, and the words of a note without a picture of them, are not
  read. The values the pages lack are then *not compared*. If a field holds another value than the file
  shows for it, or the file brings an XFA form that some viewers show in place of the pages, ESJ reads
  what the pages show.
- If the XML names no account and the page does, nothing is said: there is nothing to compare it with.
- A font can say that it draws a 7 where it draws a 1. ESJ reads what the font says.
- Cents set as a superscript (119⁹⁰) are not read as cents: the total counts as missing.
- Everything the table above does not list: names, addresses, line items, the amount of a discount.
- A due date that ends a cash discount the page does not mention, or terms of payment written in
  other words than a date or days.
- A wrong time of supply on a page that names it in other words than a date, a month or a range,
  such as `KW 50` or `4. Quartal 2026`: the value is *not compared*. A month counts wherever it
  stands, also in `Kontoauszug Dezember 2026`.
- A number that is also a valid date of those years, such as the article number `20261203`, counts as
  another date, and a delivery date the page does not show stays missing.
- A mismatch does not say which of the two is right.

## The marked copy

`--marked <file.pdf>` writes the pages with a thin green box around each value that was found, up to
20 places a value. It is made for a person to look at, and so that nobody takes it for the invoice:
no attachment, no Factur-X and no PDF/A metadata, no script, no link, no form field, no signature,
and the title *Marked copy, not the invoice*. The same file gives the same bytes. Boxes are right
on turned and cropped pages. `esj view` writes the copy beside its page and leaves the received file
as it came.

It shows what the received file shows, and of the objects behind a page it keeps only the entries a
viewer needs to draw them. Three things are missing that a viewer draws by itself: the frame of a link,
the icon of a note that brings no picture of itself, and a highlight or an underline without one.

No copy is written where the file leaves the text of form fields or notes to the viewer to draw, where
it would be longer than twice the file and 16 MiB, hold more than 100,000 objects, which refer to
each other in more than 20 million ways, or take more than 10 s or more memory than is left.
`esj view` then shows the received file and says so.

`--marked` needs a file, not `-`, and refuses the input itself, the file of `--report` and
`--no-page-check` (exit code 2). Two names that differ in capitals only are one file. If the copy cannot
be written, or the input is no PDF, the run ends with exit code 6 unless the verdict is INVALID, as with
`--report`.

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
      "otherIbans": [],
      "onPage": [],
      "days": null,
      "pageDays": null
    },
    {
      "kind": "delivery-date",
      "path": "/BG-13/BT-72",
      "value": "2026-05-14",
      "status": "missing",
      "reason": null,
      "count": 0,
      "occurrences": [],
      "otherIbans": [],
      "onPage": [
        {
          "value": "2026-05-15",
          "text": "15.05.2026",
          "page": 1,
          "boxes": [
            { "left": 402.11, "bottom": 612.40, "right": 446.02, "top": 620.24 }
          ]
        }
      ],
      "days": null,
      "pageDays": null
    }
  ],
  "findings": [
    {
      "code": "PAGE-VALUE-MISSING",
      "severity": "info",
      "path": "/BG-13/BT-72",
      "message": "the delivery date 2026-05-14 is not in the text of the pages; the pages name 2026-05-15"
    }
  ]
}
```

| Member | |
|---|---|
| `status` | `match`, `mismatch` or `not-compared`; of a value `found`, `missing` or `not-compared` |
| `reason` | why not compared: `no-text`, `in-a-picture`, `form-fields`, `unreadable-text`, `bound`, `failed`, `no-values`, and `not-an-iban` where only that kept an account from being compared; of a value also `not-an-iban`, `not-a-value`, `no-percent-sign`, `no-currency`, `number-before`, `unknown-month`, and `invisible` for a missing one. Of a due date: `payment-period` where it was found as days, `cash-discount` where it is missing, `no-payment-period` and `invoice-day` where it was not compared. Of a delivery date and a day of the invoicing period: `month` and, of a delivery date only, `in-a-range` where it was found so, `no-other-date` where it was not compared; else `null` |
| `detail` | the reason in words about this file, or `null` |
| `kind` | `iban`, `invoice-number`, `invoice-date`, `delivery-date`, `period-start`, `period-end`, `due-date`, `net-total`, `gross-total`, `amount-due`, `vat-total`, `vat-amount`, `vat-rate`, in this order |
| `count`, `occurrences` | how often the pages show the value (counting stops at 1000) and the first 20 places; `text` is the value as printed, at most 160 characters; for a due date found as days the words of the period, such as `30 Tagen`; for a value found as its month or in a range the month or the range, such as `Dezember 2026` |
| `boxes` | in points of the PDF user space of that page, before any `/Rotate`; more than one where the value goes over a line break or several cells, at most 40 |
| `otherIbans` | of an IBAN, the other valid ones on the pages, at most 10, whether or not its own is there |
| `onPage` | of a value that was not found, what the pages name in its place, at most 3: `value` in the form of the XML (`2026-05-15`), `text` as printed, `page` and `boxes`; [above](#what-the-page-names-instead) |
| `days`, `pageDays` | of a due date, the days of the XML from the invoice date, and the days the page grants without discount; `null` elsewhere |

## Limits

A page is a program written by whoever made the file, so the reader is written for a hostile one.
ESJ interprets the text operators of the content streams itself. It opens no font program, decodes
no picture, runs no JavaScript and looks up no font of the system, so the answer does not depend on
the machine. The file is opened once more for the check, with a budget of its own, and whatever goes
wrong ends in *not compared*.

| Bound | Default | `PageCheckOptions` |
|---|---|---|
| pages read, from the front and from the back, because totals stand at the end | 100 | `withMaxPages` |
| characters on all pages, and as many again that nobody sees | 1,000,000 | `withMaxGlyphs` |
| operators of the page descriptions | 5,000,000 | `withMaxOperators` |
| bytes the content and the font maps decode to | 32 MiB | `withMaxContentBytes` |
| time of the comparison | 5 s | `withMaxDuration` |
| places reported per value | 20 | `withMaxOccurrences` |

On the command line the whole step, with opening the file, takes at most 10 s and at most half of what
is left of `--max-runtime`; the comparison gets at most half of that. In Java the first bound is
the only one, and nothing interrupts the opening of the file. When a bound is reached, what was read
until then is still compared, for less than half a second.

A file of a few kilobytes can come to gigabytes of objects once it is opened. Before the library
builds them, the checks and the marked copy look whether the heap has room for the most they can take,
160 bytes for one of the file, and for 24 MiB beside them. They look again while the streams of a page
are decoded and its characters are collected. A small invoice is compared from `-Xmx64m` on.

One page holds at most 100,000 glyphs a person sees, as many again that nobody sees, and 200,000
characters. One glyph says at most 8, one content stream has 4 MiB, one font map 1 MiB, and forms nest at
most 16 deep. The bounds of the container ([`pdf-input.md`](pdf-input.md#limits)) hold as well. An
invoice of a few pages takes some milliseconds.
