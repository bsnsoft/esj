# The letter layout

*Part of [EN16931 Semantic JSON](../README.md).*

**Your invoice as the letter a business sends**: the customer's address in the window of the
envelope, your number and dates in a reference line under it, the lines, the totals, and for a
transfer a QR code their banking app reads. Put it on your own letterhead with a template.

```shell
esj render invoice.xml --out invoice.pdf
```

That is the letter; you need no option. Here is the middle of one, printed as text with
`esj render examples/standard-invoice.esj.json --text --lang en --width 80 --out -`, the same
content the PDF shows:

```text
Invoice RE-2026-0042
====================

Invoice number              RE-2026-0042
Invoice issue date          2026-02-03
Actual delivery date        2026-01-30
Payment due date            2026-03-05
Buyer reference             KOST-4711
Purchase order reference    BE-2026-0091
Contract reference          RV-2025-118
Buyer accounting reference  Cost centre 4711
Customer number             4399902000024 (0088)
Customer VAT ID             DE987654321
Seller VAT ID               DE123456789

Invoice lines
-------------
                                                                      Net amount
No.  Item                   Quantity  Unit price, net (EUR)  VAT           (EUR)
---  --------------------  ---------  ---------------------  ----  -------------
1    Sensor module SM-100  10 pieces                  25.00  19 %         250.00
     Sensor module, housing grey
     Referenced purchase order line reference: 10
     Item Seller's identifier: SM-100

2    On-site installation     3 days                 480.00  19 %       1,440.00
     Referenced purchase order line reference: 20

3    Training                8 hours                  95.00  19 %         760.00
     Invoice line note: Two sessions of four hours.
---  --------------------  ---------  ---------------------  ----  -------------
                                   Sum of Invoice line net amount       2,450.00

Document totals
---------------
                            Invoice total amount without VAT        2,450.00 EUR
                            VAT 19 %                                  465.50 EUR
                            Invoice total amount with VAT           2,915.50 EUR
                            ====================================================
                            Amount due for payment                  2,915.50 EUR
```

`H87` reads *pieces*, and the VAT is one row. The letter leaves out what only software reads,
such as the specification identifier BT-24, and tells you so on the error stream.

What people do here:

| You want | Write |
|---|---|
| the letter on your letterhead | `--template letterhead.json` ([`templates.md`](templates.md)) |
| no QR code for the transfer | `--no-payment-code`, or `"paymentCode": false` ([below](#the-payment-code)) |
| every value of the file in the PDF, codes included | `--details all` ([below](#what-the-letter-leaves-out)) |
| the codes beside their names, small | `"codes": "shown"` ([below](#codes-under-their-names)) |
| your letterhead prints your register and contact details | `"sellerDetails": "none"` ([below](#the-sellers-details)) |
| the e-invoice inside the PDF, with the mark *EN 16931:2017 via ESJ* | `--embed cii` ([below](#the-mark-of-a-hybrid-invoice)) |

The template members stand together [at the end](#what-the-template-decides).

## What it places where

The letter is the default of the two PDF layouts ([`rendering.md`](rendering.md#two-layouts)).
`esj render` and `PdfRenderer.render(document)` draw it where
neither you nor a template names a layout. `--layout generic`, `Layout.GENERIC` or the template
member `"layout": "generic"` ask for the other one ([`cli.md`](cli.md#render)). A layout you
name wins over the one a template names.

From the top: the address field with a sender line over it, the reference line, the title, the
notes, the table of lines, the totals, the VAT in words, the payment block with its QR code, and
the seller's details along the foot of the first page.

<details><summary>Every block and what stands in it</summary>

| Block | What stands in it |
|---|---|
| address field | the buyer of BG-7 with the address of BG-8, under a sender line taken from BG-4: name, street, post code and town, and the country where it is not the buyer's. The line takes two rows at most; a longer one is shortened in the middle |
| reference line, under it | BT-1, BT-2, the delivery date BT-72, the invoicing period of BG-14, the VAT point BT-7 or BT-8, BT-9, the references BT-10 to BT-19 the document carries, the buyer identifier BT-46, the VAT identifier of the buyer BT-48 and the one of the seller BT-31, which says whose it is where both are there, and the tax registration identifier BT-32 — small labels over their values, in equal columns across the text width. `"information": "block"` puts the same fields in a block beside the address field instead |
| title | the name of the document type behind BT-3, with the invoice number ([below](#document-types)); under it, for every type, the preceding invoices of BG-3 with their dates where the document names one to three: *zur Rechnung RE-2026-0042 vom 03.02.2026*, *to invoices A of …, B of …*. At the right end of its row, in a hybrid invoice, the mark ([below](#the-mark-of-a-hybrid-invoice)) |
| between title and table | paragraphs: four or more preceding invoices, what the address field had no room for, the notes of BG-1, and the delivery address of BG-15 with BT-70 and BT-71 |
| lines | a table: position, item with what hangs under it, quantity with the name of its unit, net unit price, VAT rate, net amount. A hairline closes every row. The sum of the lines BT-106 closes the table, after its last row and on that page only: its figure in the net amount column, its label to the left of it |
| allowances, charges | the document ones of BG-20 and BG-21, each a table |
| totals | a narrow block of figures against the right edge: the sums of BG-22 that follow BT-106, one row of VAT per breakdown of BG-23 ([below](#the-vat)), the claims of third parties of BG-DEX-09, the amount due last and in bold |
| under the totals | what the VAT is in words ([below](#the-vat)), and the seller's tax representative of BG-11 with its VAT identifier |
| payment | the terms of BT-20, the payee of BG-10 where it is not the seller, the means of BG-16 by name, then each account whole (IBAN in groups of four, BIC, holder), the mandate and the card data, and at the right of them the payment code ([below](#the-payment-code)) |
| foot of the first page | the seller's business details in columns, in the band that page reserves for them before it is filled, written compactly — the value first, an identifier followed by the code of its scheme or, where the document states none, by a short word (`HRB 12345 (Registernummer)`), and no label in front of a value that says what it is; what the reference line already carries is not repeated there, and a template may send them behind the payment block instead or leave them to the letterhead ([below](#the-sellers-details)) |
| attachments | the supporting documents of BG-24, one line each: reference, description, external location, and the name, the media type and the size of an embedded file; a text that several of these share stands once |
| **Further details** | only where you ask for it, or where the document carries a value nobody had a place for ([below](#what-the-letter-leaves-out)) |
| every page after the first | a compact head with the title and the invoice number, under the top margin and over the text; whatever opens the page stands as far under the rule of the head as the first section of page one under the rule of the title; the footer counts the pages, so the number stands once; the table repeats its column header |

</details>

## Geometry

The letter keeps the distances a window envelope and a two-hole punch are built to, which
DIN 5008 gives for a business letter. The table gives millimetres from the top left corner of
the paper, on A4 and on US Letter alike: the envelope is what they are for, not the paper. The
renderer holds them as points, 1 mm = 72/25.4 pt.

<details><summary>The distances, block by block</summary>

| Block | Where |
|---|---|
| address field, form B (default) | 85 × 45, at 20 from the left and 45 from the top |
| sender line | the first 5 of that field |
| address field, form A | the same field at 27 from the top |
| address field, `none` | no field; the recipient stands at the head of the letter in the flow |
| reference line (default) | in the flow between the margins, under the address zone and over the title |
| information block | from 125 to the right margin, at 45 from the top or under `printedHead`, whichever is lower |
| text | from 20 to 200, and from 8 under the address field, or under the information block where that reaches lower |
| white below the text | 25, which the page footer sits in |
| foot of the first page | what the seller's details need, measured before the page is filled and added to the bottom margin: the text of the letter stops above the band, the page footer stays under it, and a sender with more details gets a shorter first page rather than a line of the letter over its own foot. Details taller than half of what that page has for text are not a foot at all and stand behind the payment block instead |
| fold marks, punch mark | at 105 and 210 from the top, and 148.5, in the left margin |

</details>

A section that a page could hold whole begins on the page it fits on, or on a fresh page. The
payment block and the attachments are never two rows at a foot and the rest overleaf. A section
taller than a page breaks, and the payment block then repeats its heading and keeps every account
whole. A `margins` member of the template goes over these values, which a letterhead with a tall
band needs ([`templates.md`](templates.md#the-letterhead)). A top margin moves the text of the first
page down, never up into the address field. **The left and the right margin hold for
every block of the letter except the address field**, whose place a window envelope fixes. If your
letterhead prints along an edge, state a margin to keep the text clear of it, and nothing else.

## The VAT

Each breakdown of BG-23 is one row of the totals: the rate, the amount the tax is charged on and the
tax, `VAT 19 % on 1,000.00 EUR   190.00 EUR`. An invoice with one breakdown reads shorter, because
two of its figures are numbers the block has already:

```text
Invoice total amount without VAT        2,450.00 EUR
VAT 19 %                                  465.50 EUR
Invoice total amount with VAT           2,915.50 EUR
====================================================
Amount due for payment                  2,915.50 EUR
```

The taxable amount BT-116 is left out of the row where it is the same number as the total without
VAT BT-109, and the VAT total BT-110 where it is the same number as the tax BT-117. Where one
differs, the block prints both figures: a wrong invoice has to look wrong.

A rate above zero in the category `S` explains itself. Every other category stands in words under
the block, across the width of the text: the reason BT-120 where it contains the name of the
category, the name where it contains the reason (*VAT Reverse charge*), and otherwise the name with
the reason behind it.

| BT-118, BT-120, BT-121 | On a German page |
|---|---|
| `AE`, *Steuerschuldnerschaft des Leistungsempfängers (Reverse Charge)*, `VATEX-EU-AE` | Steuerschuldnerschaft des Leistungsempfängers (Reverse Charge) |
| `AE`, *Reverse charge* | Steuerschuldnerschaft des Leistungsempfängers: Reverse charge |
| `E`, no text, `VATEX-EU-132-1I` | Steuerfrei (VATEX-EU-132-1I) |
| `E`, *als gemeinnützig anerkannt*, one of several breakdowns | Umsatzsteuer 0 % auf 500,00 EUR: steuerfrei, als gemeinnützig anerkannt |

It is a sentence of the letter in the size of its notes, not a small row between the figures, and it
carries no label. For a reverse charge, § 14a (5) UStG asks for the words *Steuerschuldnerschaft des
Leistungsempfängers*, and for an exemption § 14 (4) no. 8 UStG asks for a note that there is one. A
German page has the words whatever language the sender wrote the reason in. The name EN 16931-1 gives
BT-120, *VAT exemption reason text*, would be wrong above half of these sentences: a reverse charge
is no exemption, and neither is a supply outside the scope of VAT.

## The seller's details

`"sellerDetails"` says where the seller's business details go. `footer` sets them in columns along
the foot of the first page, `details` behind the payment block under the seller's heading. `none` is
for a letterhead that prints them: the letter leaves out the trade name BT-28, the identifiers BT-29
and BT-30, the legal information BT-33, the electronic address BT-34, the subdivision BT-39, the
country BT-40 where it is the buyer's too, and the contact BT-41 to BT-43. `notPrinted()` names each
one the document has. The renderer cannot see what your letterhead prints, so compare that list with
it once.

The details a business letter needs by law are then your letterhead's to print, in Germany those of
§ 35a GmbHG, § 80 AktG and their like: the register and its number, the seat, the management. The
pages do not carry them.

The name and the address of the seller stay in the PDF. The sender line over the address field
carries them. Where it does not, they stand in one line behind the payment block: without an address
field, with a second or a third address line (BT-36, BT-162), and where the sender line had to be
shortened. The VAT identifier and the tax number stand at the head of the letter as always.

## Codes under their names

Where a reader does not read the code, the letter writes the name: `H87` becomes `piece`, in a sub
line as in the table, and the country of origin BT-159 of an item is a country. A code no table names
is printed as the code. The generic layout uses none of the tables.

Do you want the codes in the PDF as well? There are two ways. `"codes": "shown"` in the template,
or `RenderOptions.withCodes(Codes.SHOWN)`, writes each one small and muted beside its name: under
the unit and the VAT rate in the table, in parentheses elsewhere (`Invoice (380) RE-2026-0042`,
`Annual volume rebate (100)`).
`"furtherDetails": "all"` lists each one once at the end, as `Unit H87 = piece`.

Beside a quantity, the letter writes the unit the way a quantity is read. It takes the name for
more than one where the quantity is not one (`3 days`, `3 Tage`), and leaves out the qualifier
a code list puts behind a name to tell it from another one (`30 minutes`, not
`30 minute [unit of time]`). No two units read alike without it. The line under *Further details*
carries the name the table gives the code. That is the name of the code list, except where the table
below says otherwise.

| Table | Codes | English names | German names |
|---|---|---|---|
| `invoice-type` | UNTDID 1001, BT-3 | the dated code list snapshots under `rules/en16931/1.3.17/codelists/`, except the document type 380, which reads *Invoice* as the title of a page | written for this project |
| `vat-point` | UNTDID 2005, BT-8 | written for this project: *invoice date*, *delivery date*, *payment date* | the same |
| `unit` | UN/ECE Rec 20 with the Rec 21 extension, BT-130, BT-150 | the same, plus a name for more than one in the case of the name for one; XPP reads *Packaging piece*, because Rec 21 calls it *Piece* and that is what Rec 20 calls H87 | the same |
| `payment-means` | UNTDID 4461, BT-81 | the same | the same |
| `vat-category` | UNTDID 5305 | the same | the same |
| `country` | ISO 3166-1 alpha-2, BT-40, BT-55 and the other addresses | the Unicode CLDR, read once out of the locale data of a Java runtime and checked in | the same |

The tables are checked-in data under `esj-render/src/main/resources/de/bsnsoft/esj/render/names/`,
with their sources in [`sources.md`](sources.md#display-names-of-codes) and the licences in
`NOTICE`. The renderer reads nothing from the locale data of the machine, which keeps a
rendering the same bytes everywhere ([`rendering.md`](rendering.md#determinism-of-the-pdf-rendering)).

## The payment code

Where the invoice states a credit transfer, the payment block carries the QR code that a payer's
banking application reads to fill in the transfer. It is the EPC QR code of the guideline EPC069-12
of the European Payments Council, known in Germany as the *GiroCode*, drawn as squares rather than
placed as a picture ([`design-decisions.md`](design-decisions.md#one-printed-code-and-it-is-drawn)).
The letter layout draws it by default, the generic one never. `"paymentCode": false` leaves it out,
and `esj render --no-payment-code` wins over the template ([`cli.md`](cli.md#render)).

The code carries values the block prints beside it and computes nothing: the account identifier
BT-84 and the BIC BT-86 of the first credit transfer account, the beneficiary (the account name
BT-85, else the payee BT-59, else the seller BT-27), the amount due BT-115, and the remittance
information BT-83, else the invoice number BT-1. Every condition of the guideline holds, or the
letter draws no code and says nothing: BT-81 is 30 or 58, BT-5 is `EUR`, BT-84 is a well-formed IBAN
by the check digits of ISO 13616, BT-115 is between 0.01 and 999999999.99, and the payload fits its
bound. The payload can do without 3 elements, and the last row of the payment block says which gave
way: a beneficiary over 70 characters is cut to that length, a remittance information over 140 gives
way to the invoice number, and a BT-86 that is not a BIC by ISO 9362 is left out. The payload holds
one element per line. So no element may carry a line end of any kind: a reader that splits where
Unicode does would read the next element one line too far down. Nor may it carry another control
character, a character that directs the reading order or half a surrogate pair. Where the
beneficiary, BT-83 or the invoice number standing in for it holds one, the letter draws no code, and
that row names the element. Where the document states more than one account or instruction, a
caption under the code names the one it pays into; otherwise the code has none. A credit note or a
self-billed invoice gets no code ([below](#document-types)).

## The mark of a hybrid invoice

A PDF that carries the invoice as structured data looks like one that does not. So the first page
of a hybrid invoice says it, in the same words in every language: a small page symbol and
*EN 16931:2017 via ESJ*, with the year of the edition the document names, at the right end of the
title row. The generic layout draws the mark in the same place. `"mark"` in the template and
`esj render --mark`, which wins over it, choose how:

| `"mark"`, `--mark` | What is drawn |
|---|---|
| `framed` (default) | the symbol on a filled field and the words, in a frame with a white ground |
| `plain` | the symbol and the words on the baseline of the title, without a frame |
| `none` | nothing |

**It is a statement of the sender about the file, not a certificate, and not the result of a check
by any body.** `esj render --embed cii` makes it only where `esj validate` calls the attached invoice
`VALID` and the attachment carries all of the document; otherwise the pages have no mark, and a
warning says why ([`cli.md`](cli.md#the-mark-of-a-hybrid-invoice)). The library does not see what
becomes of its pages, so there you decide it and say `RenderOptions.withHybrid(true)`
([`java-api.md`](java-api.md#rendering-an-invoice-for-a-reader)). A rendering without an embedded
invoice never carries it, and neither do the HTML page, the text, the validation report and the
pages of `esj view`.

The mark is a link to the project, `https://github.com/bsnsoft/esj`. It is the only link of a
rendering, its address is fixed, and nothing is fetched when the file is opened. `none` leaves out
the link with the mark.

The mark has the heading colour of the template, or the text colour where the heading colour has
less than 4.5:1 of contrast on white paper. It ends at the right edge of the text, and the title
keeps 12 points of white before it. A longer title wraps beside it and runs on under it at the full
width. Where your margins would leave the title less than half of the text width, or the mark would
cut its first word, the mark takes a row of its own at the right, directly over the title. A text
narrower than the mark has none, and neither has a document without a title.

## Document types

BT-3 gives the letter its title. For the types the table of names calls a credit note (81, 83, 261,
262, 296, 308, 381, 396, 420, 502, 503, 532), 3 words change with it. The reference line calls BT-1
and BT-2 the number and the date of a credit note, and the totals close with the *amount credited*
(BT-115); BT-9 keeps its name. The payment code asks its reader to pay, so a letter whose reader
does not pay gets none, whatever the template asks. That is a credit note, where the seller pays the
buyer, and a self-billed invoice (389, 471, 473, 500, 501, 527), which the buyer issues and the
seller reads. A self-billed invoice keeps the title and the words of an invoice. The payment block
stands as the document states it. Every other type, such as a corrected invoice (384) or a partial
or construction invoice (326, 386, 875–877), is the letter of an invoice under the title that names
it.

## What the letter leaves out

**The letter prints every term occurrence of the document except the ones on this list.** The list
is closed, and each entry has its reason:

| What | Why it is not in the PDF |
|---|---|
| the code where its name is: BT-3, BT-8, BT-81, the units, the VAT categories, the countries | the reader reads *piece* and has no use for a line that says *H87 = piece* |
| a value the page shows elsewhere: the currency BT-5 and the VAT accounting currency BT-6, where an amount is written with them; a price base quantity BT-149 of one, with its unit BT-150; in an invoice with one VAT breakdown its taxable amount BT-116 and the VAT total BT-110, where they are the numbers of BT-109 and BT-117 | it would say the same thing twice |
| a sum that is zero: the allowances BT-107, the charges BT-108, the paid amount BT-113, the rounding amount BT-114 | software writes them into every file, and a row of zero says that there is nothing to say. Every other total is printed, zero or not |
| the business process BT-23, the specification identifier BT-24, the buyer's electronic address BT-49 | they are for the programs that send and check the file, and say nothing about the sale |
| a code where the document has the words: the reason codes BT-98, BT-105, BT-121, BT-140 and BT-145 beside BT-97, BT-104, BT-120, BT-139 and BT-144, the subject code BT-21 beside the note BT-22 | the words say it. A code that stands alone is printed |
| the buyer's registration identifier BT-47 and the contact at the buyer BT-56, BT-57, BT-58 | the letter is addressed to the party they are about |
| with `"replaces": true` in a placement of the template, the net unit price BT-146 ([`templates.md`](templates.md#a-letter-to-a-consumer)) | the price the buyer was shown stands in its column, in every line. A document with a price per 100 pieces keeps the net column |
| with `"sellerDetails": "none"`, the seller's details except the name and the address ([above](#the-sellers-details)) | the letterhead prints them |

The `extensions` object of a document ([`SPEC.md`](../SPEC.md)) holds data of applications and no
values of the invoice. No layout prints it; the generic one and a letter of everything name its
owners.

No particular that § 14 (4) or § 14a UStG asks for on an invoice goes missing by the list: where a
value on it is one, the page says it in another place. In a hybrid
invoice the embedded XML carries every one of these values, and so does the document you rendered.

**A value that is neither in a place of its own nor on the list is printed**, under the heading
*Further details*, with its label and its semantic path. No instance of the conformance corpus
needs that section. A displayed gross total of a model extension without a template that places it
does.

You can ask for everything and you can ask what is missing:

- `"furtherDetails": "all"`, `RenderOptions.withFurtherDetails(FurtherDetails.ALL)` or
  `esj render --details all` closes the letter with that section: every code the letter writes by
  name, and every value it has no place for. Every term occurrence is then in the PDF, as it always
  is in the generic layout.
- `PdfRenderer.renderWithReport(document, options)` returns the pages together with the values the
  document carries of every row but the first two, each with its path and its reason.
  `esj render` names them in one line on the error stream.

A test holds both over the conformance corpus, both languages and both papers: the text of the pages
is searched for every value, and what is missing is exactly what the report names
([`rendering.md`](rendering.md#every-value-is-on-a-page)).

## What it never does

- derive: no carried-forward sum, no computed gross figure, no sentence of its own about the
  invoice. The letter only formats a value: the number picture and the date
  picture of the language, a percentage with the decimal places the document wrote and no
  others (`19 %`, `10,7 %`, nothing rounded), and an account identifier that is an IBAN in
  groups of four. Two formats take more than one value. The VAT category stands with its reason
  in one sentence ([above](#the-vat)). And the first and the last day of a period are one
  field, `Service period 2026-01-05 – 2026-01-30`, in German *Leistungszeitraum*. A period that
  states one of the two says so (*from …*, *until …*), and a period of one day is that day. The
  same holds for the period of an invoice line;
- hide: what it leaves out is the list above, and a value nobody expected is printed;
- reorder: a template decides the look, the words over the columns of the lines and whether the
  list above is left out, never the order of the blocks;
- invent a core term for a gross figure. The letter is net, BT-114 is the rounding amount of
  the standard, and the displayed figures of a model extension reach the page through the
  places the template gives them ([`templates.md`](templates.md)).

## What the template decides

```json
"layout": "letter", "mark": "framed",
"letter": { "addressWindow": "din5008-b", "information": "line", "foldMarks": true,
            "holeMark": true, "sellerDetails": "footer", "paymentCode": true,
            "furtherDetails": "none", "codes": "hidden" }
```

| Member | Values |
|---|---|
| `mark`, beside `layout` | `framed` (default), `plain`, `none`: the mark of a hybrid invoice; the generic layout reads it too |
| `addressWindow` | `din5008-b` (default), `din5008-a`, `none` |
| `information` | `line` (default), the reference line in the flow; or `block`, the block beside the address field, for paper whose top right is free |
| `printedHead` | with `block`: how far below the top edge the printed head of the letterhead reaches, in points, 0 to 400. The block starts under it |
| `foldMarks`, `holeMark` | `true`, `false` (default); a letterhead carrying its own wants neither |
| `sellerDetails` | `footer` (default); `details`, behind the payment block, where details too tall for a foot go as well; `none` for a letterhead that prints them ([above](#the-sellers-details)) |
| `paymentCode` | `true` (default), `false` to leave the code of a credit transfer out |
| `furtherDetails` | `none` (default), `all` to print every value and every code ([above](#what-the-letter-leaves-out)) |
| `codes` | `hidden` (default), `shown` to write each code small beside its name |

The reference line takes the width the margins leave it, in as many columns as fit, and runs on into
further rows. That is 5 columns on A4 with the full text width, fewer where a margin keeps the text
off a printed edge, and 6 where that spares the last field a row of its own. A value wider than its
column takes two columns or wraps inside its own cell, never over the cell beside it.
[`design-decisions.md`](design-decisions.md#two-layouts-one-content-rule) says why the reference
line is the default and why the foot is a distance the template hands over. Everything else a
template says works as it does in the generic layout: letterhead, logo, colours, fonts, margins, the
places for the terms of a model extension. [`templates.md`](templates.md) is the reference.
`examples/templates/letter.json` is the example the README renders.
