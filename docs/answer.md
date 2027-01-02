# The answer: what to do with an invoice

*Part of [EN16931 Semantic JSON](../README.md).*

Every check of an invoice ends with one of six answers, in German and English.
*Valid e-invoice* means: nothing to do. *n points to check* lists what to look at before paying.
*Correction needed* gives a text to send to the supplier. *Possible fraud* means: call the supplier
before you pay. The answer never changes the verdict or the exit code.

| Answer (de / en) | Picture | What to do |
|---|---|---|
| Gültige E-Rechnung / Valid e-invoice | ![Valid e-invoice](answer/clear-light.svg) | Nothing. |
| 1 Punkt prüfen, n Punkte prüfen / Check 1 point, Check n points | ![Check 2 points](answer/review-light.svg) | Look at each point before paying. |
| Berichtigung nötig / Correction needed | ![Correction needed](answer/correction-light.svg) | Ask the supplier for a corrected e-invoice. |
| Betrug möglich / Possible fraud | ![Possible fraud](answer/do-not-pay-light.svg) | Call the supplier on a number you already know before you pay. |
| Keine E-Rechnung / No e-invoice | ![No e-invoice](answer/no-invoice-light.svg) | The file holds no e-invoice. |
| Teilweise geprüft / Partly checked | ![Partly checked](answer/partial-light.svg) | A part of the check did not run. |

An invoice whose total is wrong:

```console
$ esj validate examples/invalid/arithmetic-mismatch.esj.json
Answer:                    Correction needed
  - Amount due computed wrongly. In the invoice 90.00 EUR, correct 100.00 EUR.
  - VAT rate missing. It is missing in the VAT breakdown.
...
INVALID
```

## What "Valid e-invoice" says, and what it does not

*Valid e-invoice* says: the file is an e-invoice, its structure and the rules of EN 16931 hold, and
so do the rules of the profile it names where ESJ has them. In a PDF, the values of the data are in
the PDF, but for small differences. Every answer lists what was checked:

> Geprüft: Aufbau, EN 16931, XRechnung, Werte im PDF, Aufbau des PDF.

Some PDFs show the account only in a picture, such as a letterhead. ESJ does not read pictures. The
list then says *Werte im PDF ohne Konto*, and the details give the reason: compare the account
yourself.

It does not say that the goods were ordered and delivered, or that the account belongs to the
supplier. No check of a file can say that, and every answer says so:

> Nicht geprüft: Bestellung, Lieferung, Inhaber des Kontos.

*Valid e-invoice* is not a statement about tax law. [`legal-de.md`](legal-de.md) says what the
verdict means there.

## How the answer comes about

The rules are read from top to bottom. The first that applies decides the kind; the points of the
later rules are still added.

<details>
<summary>The fourteen rules</summary>

| # | What the check found | Answer |
|---|---|---|
| 1 | No e-invoice: an empty file, a PDF with pages only, a PDF with a password, another kind of file, XML of another kind, an invoice in FatturaPA, KSeF FA or Facturae, MINIMUM or BASIC WL, ZUGFeRD 1.0 | No e-invoice (*PDF with password* for the password); the details name the format where ESJ recognises it, and for the last two they say that the data can be read |
| 2 | The PDF names an account in another country than the data, or the data one in another country than the PDF | Possible fraud; the points of rules 3 to 11 stand below it |
| 3 | XML that is not well-formed or that its schema refuses; an ESJ document whose format or values are wrong | Correction needed |
| 4 | A rule of EN 16931 is broken and the named profile allows it | no point, unless the profile checks a rule of its own in its place and that one is broken too: then one point, with both rules |
| 5 | A rule of EN 16931 is broken and the invoice names an extension ESJ has no rules for | one point |
| 6 | A rule of EN 16931 is broken otherwise | Correction needed, one point per rule |
| 7 | A PDF holds several invoices | one point |
| 8 | EN 16931 is met and a rule of the named profile is broken | one point per rule |
| 9 | The PDF names another account in the same country or none, or an amount or the invoice number of the data is not in the PDF | one point each; another account comes first; two or more amounts not in the PDF are one point |
| 10 | A signature was asked for and is broken, missing or could not be checked | one point |
| 11 | An attachment of the PDF is unsafe or ambiguous, or the PDF carries scripts or actions a viewer may run | one point each; wrong metadata of the PDF is only a detail, a link a person has to click is none |
| 12 | Points were found | Check n points |
| 13 | A limit stopped the check, or a part was left out (`--no-syntax`, `--schema-only`, `--rules none`), or the invoice names another edition of EN 16931 | Partly checked; an answer of 2 to 12 stands |
| 14 | Anything else | Valid e-invoice; a profile without rules here is named in the details |

</details>

Known defects of the published rules, warnings and information are no points. The same rule from
the native pack and from the published artefact is one point.

## How much a difference between PDF and data weighs

<details>
<summary>The table of weights</summary>

| The data and the PDF | Weight | Why |
|---|---|---|
| An account of the data is not in the PDF, and none of the accounts the PDF names is in its country (first two letters of the IBAN, in any case) | alert: *Possible fraud* | An account moved to another country is the usual mark of a forged invoice, whichever side carries the foreign one. |
| An account of the data is not in the PDF, and the PDF names another in the same country, or none | point | The money may go to an account the supplier does not use. |
| An amount is not in the PDF: without VAT, with VAT, due, the VAT total, a VAT amount | point; two or more amounts are one point | What is paid or booked is not what a person approved in the PDF. |
| The invoice number is not in the PDF | point | A payment and a reminder refer to it. |
| The PDF writes the invoice number in another notation: `4711/26` for `4711`, `2026-40815` for `2640815` | small difference | It is the same number, and a payment that names either finds the invoice. |
| The invoice date, the delivery date, a day of the invoicing period, the due date (also the end of a cash discount), a VAT rate | small difference | It changes neither whom nor how much is paid. |
| The account of the data is in the PDF, with others beside it | nothing | A supplier may have accounts in several countries. |

</details>

The accounts a PDF names are those of the data it shows and the other ones it names. With two
accounts in the data, one in the PDF and the other abroad, the answer is *Possible fraud*.

The point *Konto in anderem Land* names both countries and says what to do:

> Konto im PDF: Litauen. Konto in den Daten: Deutschland. Rufen Sie den Lieferanten an, bevor Sie
> zahlen.

This answer has no text to send: the supplier's address may be the forger's. The points of a
correction still stand below it.

Small differences are no points. They do not count in the headline, the number or the badge. An
answer with small differences only is *Valid e-invoice*, and its checked sentence says that the
values in the PDF agree with the data but for small differences. Where the PDF names a value in the
place of the data's, both are given:

> Anderes Lieferdatum: PDF: 31.01.2026. Daten: 30.01.2026.

The finding of a small difference (`PAGE-VALUE-MISSING`, `PAGE-DUE-DATE-DISCOUNT`) has the severity
information; its code, the status of the value and `checks.status` stay as they are
([`page-checks.md`](page-checks.md)).

## Verdict and answer

- Wrong metadata of a PDF make the verdict INVALID; the invoice inside is fine: *Valid e-invoice*,
  and the details say in one sentence that only the description in the PDF is wrong:
  *Technisch ungültig, nur weil die Beschreibung im PDF fehlerhaft ist.* The text output of
  `esj validate` prints that sentence under the answer.
- ZUGFeRD EXTENDED replaces rules of EN 16931: `conformance.core` is `violated`; no point. Where
  its own rule in the place of a core rule is broken as well (`BR-FXEXT-CO-10` for `BR-CO-10`),
  that is one point worded as the core rule, and `rules` names both. The pairs are read from the
  numbers; `BR-FXEXT-CII-DT-097` and `BR-FXEXT-CO-32` have no partner.
- A PDF that names another account leaves the verdict VALID; the answer asks to check it, or says
  *Possible fraud* where the account is in another country.
- A PDF with a password is refused (exit code 2); the answer says *PDF with password* and asks for
  a file without one.
- Show a person the answer. Store the verdict, its findings and the version of ESJ.

## The points

A point is short: a title of at most five words and a text of one or two short sentences, without
rule numbers. The text adds only the values and what to do; where there is nothing to add, it is
the title with a full stop, and every surface shows it once. Values stand in pairs: *In der
Rechnung* and *richtig* for a value the rule computes, *im PDF* and *in den Daten* for a value of
the PDF. Numbers follow the language: a decimal comma in German, a decimal point and commas for
thousands in English.

The rule, the business term paths and the words of the rule set are fields of their own. Two points
with the same sentence in both languages are one point: `rule` is the first rule, `rules` names
all. Where two amounts disagree, both are fields, with their role: *stated* and *computed*, or *in
the data* and *on the page*.

An answer that asks for a correction gives every point a text to send, polite and complete:

> In Ihrer Rechnung RE-2026-0001 stimmt etwas nicht: Zahlbetrag falsch berechnet. In der Rechnung
> 90,00 EUR, richtig 100,00 EUR. Bitte senden Sie uns eine berichtigte E-Rechnung.

The points come money first: another account, amounts, a PDF with active content, tax, mandatory
data, the rest. The page of `esj view` shows the first three and folds the rest under *n weitere*;
the report shows them all.

About 40 rules have sentences of their own, filled with the values of the invoice. A missing
mandatory entry is named in plain words, never by its number. A rule on decimals names the value,
the business term and the line:

> Zu viele Nachkommastellen: Position 1, Nettobetrag 250,125 EUR: erlaubt sind zwei.

Where a finding names no path, the value is looked up in the document. The others get a general
sentence, and the words of the rule set stand in `ruleText`; their text to send names the rule,
because the supplier does not see the details. The sentences are data, one file per language, in
`esj-check`.

## Where you get it

- The text output of `esj validate` starts with the answer and its points, before `Input:`; the
  verdict is the last line. A small difference stands under the answer as `small difference:`.
- `esj validate --output json` has the member `answer`: `kind`, `headline`, `points`, `remarks`,
  `details`, `checked` and `neverChecked`, every text in `de` and `en`. A remark has the shape of
  a point. A file that is refused (exit code 2, 4 or 7) prints one object with `answer` and
  `error`, the message that also goes to the error stream; an empty file too. A file that does
  not exist, a folder and a wrong option print the error only.
- `esj validate --badge answer.svg` writes the badge, whatever the verdict and also for a file
  without an e-invoice. `--badge-lang de|en` (default: `--report-lang`), `--badge-dark`.
- `esj validate --report` writes the answer first, with all its points, then the invoice, then the
  technical report ([`cli.md`](cli.md#the-report)).
- `esj view` shows the answer in a card at the top of the page, always, also without `--report`
  ([`view.md`](view.md)). `esj view --output json` has the member `answer` too.
- `esj serve` and `esj mcp`: the tool `validate` returns `answer`, and a refusal carries it too;
  `badge=light|dark` writes the badge as a file ([`serve.md`](serve.md)).
- Java: `CheckResult.answer()`, `InvoiceCheckException.answer()` and `Badge.svg`; what the reading
  noticed is `CheckResult.imported()`, no point of the answer
  ([`java-api.md`](java-api.md)).

Everything about the answer is a preview ([`compatibility.md`](compatibility.md)).

## The badge

One line: an icon, the headline, a thin line and `ESJ`. Every badge has the same size, in both
languages and for every answer up to *99 Punkte prüfen*. It holds nothing of the invoice. The text
is drawn as outlines of Liberation Sans, so the SVG loads no font, no script, no style sheet and no
link. It has no `id`, so several badges can stand in one page. `role="img"` and `aria-label` carry
the headline, its `<title>` too, its `<desc>` says what was checked and which version of ESJ
checked it.

| | light | dark |
|---|---|---|
| clear | ![](answer/clear-light.svg) | ![](answer/clear-dark.svg) |
| review | ![](answer/review-light.svg) | ![](answer/review-dark.svg) |
| correction | ![](answer/correction-light.svg) | ![](answer/correction-dark.svg) |
| possible fraud | ![](answer/do-not-pay-light.svg) | ![](answer/do-not-pay-dark.svg) |
| no e-invoice | ![](answer/no-invoice-light.svg) | ![](answer/no-invoice-dark.svg) |
| partly checked | ![](answer/partial-light.svg) | ![](answer/partial-dark.svg) |

As a picture:

```html
<img src="answer.svg" alt="Gültige E-Rechnung (ESJ)" height="28">
```

A browser shows the `<title>` as a tooltip only where the SVG stands in the page itself:

```html
<span class="esj-answer"><!-- the content of answer.svg --></span>
```

The file is ESJ's own output and holds no script, so it can stand inline. An SVG from anywhere else
should be checked first.

**A badge proves nothing about the invoice.** Anybody can write one, and a badge that came with an
invoice says only what the sender wants it to say. The answer is the one your own run of ESJ gives.
