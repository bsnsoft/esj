# The answer: what the person who received the invoice should do

*Part of [EN16931 Semantic JSON](../README.md).*

A verdict tells a program whether an invoice meets the rules. The person who received it wants to
know something else: pay, look again, or ask for a correction. Every check of `esj validate` also
gives that answer. It is one of six, it has points where there is something to look at, and it
says what was checked. It never changes the verdict or the exit code.

| Answer (de / en) | Picture | What to do |
|---|---|---|
| Keine Auffälligkeiten / No issues found | ![No issues found](answer/clear-light.svg) | Nothing the check found. |
| Bitte ansehen: n Punkte / Please review: n points | ![Please review](answer/review-light.svg) | Look at each point before paying. |
| Berichtigung anfordern / Ask for a correction | ![Ask for a correction](answer/correction-light.svg) | Ask the supplier for a corrected e-invoice. |
| Nicht zahlen: Konto prüfen / Do not pay: check the account | ![Do not pay](answer/do-not-pay-light.svg) | Call the supplier on a number you already know before you pay. |
| Keine E-Rechnung gefunden / No e-invoice found | ![No e-invoice found](answer/no-invoice-light.svg) | The file holds no e-invoice. |
| Nur teilweise geprüft / Only partly checked | ![Only partly checked](answer/partial-light.svg) | A part of the check did not run. |

ESJ never checks whether the goods were ordered and delivered, and whether the account belongs to
the supplier. Every answer says so.

## How the answer comes about

The rules are read from top to bottom. The first that applies decides the kind; the points of the
later rules are still added.

| # | What the check found | Answer |
|---|---|---|
| 1 | No e-invoice: an empty file, a PDF with pages only, a PDF with a password, another kind of file, XML of another kind, an invoice in FatturaPA, KSeF FA or Facturae, MINIMUM or BASIC WL, ZUGFeRD 1.0 | No e-invoice found; the details name the format where ESJ recognises it, and for the last two they say that the data can be read |
| 2 | The page names an account in another country than the data, or the data one in another country than the page | Do not pay: check the account; the points of rules 3 to 11 stand below it |
| 3 | XML that is not well-formed or that its schema refuses; an ESJ document whose format or values are wrong | Ask for a correction |
| 4 | A rule of EN 16931 is broken and the named profile allows it | no point, unless the profile checks a rule of its own in its place and that one is broken too: then one point, with both rules |
| 5 | A rule of EN 16931 is broken and the invoice names an extension ESJ has no rules for | one point |
| 6 | A rule of EN 16931 is broken otherwise | Ask for a correction, one point per rule |
| 7 | A PDF holds several invoices | one point |
| 8 | EN 16931 is met and a rule of the named profile is broken | one point per rule |
| 9 | The pages name another account in the same country or none, or an amount or the invoice number of the data is not on the pages | one point each; another account comes first |
| 10 | A signature was asked for and is broken, missing or could not be checked | one point |
| 11 | An attachment of the PDF is unsafe or ambiguous, or the PDF carries scripts or actions a viewer may run | one point each; wrong metadata of the PDF is only a detail, a link a person has to click is none |
| 12 | Points were found | Please review |
| 13 | A limit stopped the check, or a part was left out (`--no-syntax`, `--schema-only`, `--rules none`), or the invoice names another edition of EN 16931 | Only partly checked; an answer of 2 to 12 stands |
| 14 | Anything else | No issues found; a profile without rules here is named in the details |

Known defects of the published rules, warnings and information are no points. The same rule from
the native pack and from the published artefact is one point.

## How much a difference between page and data weighs

| The data and the page | Weight | Why |
|---|---|---|
| An account of the data is not on the page, and none of the accounts the page names is in its country (first two letters of the IBAN, in any case) | alert: *Do not pay* | An account moved to another country is the usual mark of a forged invoice, whichever side carries the foreign one. |
| An account of the data is not on the page, and the page names another in the same country, or none | point | The money may go to an account the supplier does not use. |
| An amount is not on the page: without VAT, with VAT, due, the VAT total, a VAT amount | point | What is paid or booked is not what a person approved on the page. |
| The invoice number is not on the page | point | A payment and a reminder refer to it. |
| The invoice date, the delivery date, a day of the invoicing period, the due date (also the end of a cash discount), a VAT rate | small difference | It changes neither whom nor how much is paid. |
| The account of the data is on the page, with others beside it | nothing | A supplier may have accounts in several countries. |

The accounts a page names are those of the data it shows and the other ones it names. With two
accounts in the data, one on the page and the other abroad, the answer is *Do not pay*.

The point *Account in another country* names both accounts and both countries:

> Die Seite nennt ein Konto aus dem Land Litauen, die Daten eines aus dem Land Deutschland. Das ist
> ein häufiges Zeichen für Betrug. Rufen Sie den Lieferanten an, bevor Sie zahlen, unter einer
> Nummer, die Sie schon kennen.

This answer has no text to send: the supplier's address may be the forger's. The points of a
correction still stand below it.

Small differences are no points. They do not count in the headline, the number or the badge. An
answer with small differences only is *No issues found*, and its checked sentence says that the
values on the pages agree with the data but for small differences. Where the page names a value in
the place of the data's, both are given:

> Lieferdatum weicht ab: Die Daten nennen als Lieferdatum 30.01.2026, die Seite 31.01.2026.

The finding of a small difference (`PAGE-VALUE-MISSING`, `PAGE-DUE-DATE-DISCOUNT`) has the severity
information; its code, the status of the value and `checks.status` stay as they are
([`page-checks.md`](page-checks.md)).

## Verdict and answer

- Wrong metadata of a PDF make the verdict INVALID; the invoice inside is fine: *No issues found*.
- ZUGFeRD EXTENDED replaces rules of EN 16931: `conformance.core` is `violated`; no point. Where
  its own rule in the place of a core rule is broken as well (`BR-FXEXT-CO-10` for `BR-CO-10`),
  that is one point worded as the core rule, and `rules` names both. The pairs are read from the
  numbers; `BR-FXEXT-CII-DT-097` and `BR-FXEXT-CO-32` have no partner.
- A page that names another account leaves the verdict VALID; the answer asks to review it, or
  says *Do not pay* where the account is in another country.
- A PDF with a password is refused (exit code 2); the answer says so and asks for a file without
  one.
- Show a person the answer. Store the verdict, its findings and the version of ESJ.

## The points

A point is short: a title of a few words and one or two sentences, without rule numbers. The rule,
the business term paths and the words of the rule set are fields of their own. Two points with the
same sentence in both languages are one point: `rule` is the first rule, `rules` names all. Where two amounts
disagree, both are fields, with their role: *stated* and *computed*, or *in the data* and *on the
page*. An answer that asks for a correction gives every point a text to send:

> In Ihrer Rechnung 4711 passt der Steuerbetrag von 190,00 EUR nicht zu 19 % auf 1.100,00 EUR.
> Bitte senden Sie uns eine berichtigte E-Rechnung.

The points come money first: another account, amounts, a PDF with active content, tax, mandatory
data, the rest. Of more than
five, the page and the report show the first three and fold the rest.

About 40 rules have sentences of their own, filled with the values of the invoice. A missing
mandatory entry is named in plain words, never by its number. A rule on decimals names the value
and the business term it is, and the line where it is one:

> In Position 3 hat der Nettobetrag mit 250.125 mehr als zwei Nachkommastellen. Erlaubt sind zwei.

Where a finding names no path, the value is looked up in the document. The others get
a general sentence, and the words of the rule set stand in `ruleText`; their text to send names the
rule, because the supplier does not see the details. The sentences are data, one
file per language, in `esj-check`.

## Where you get it

```console
$ esj validate examples/invalid/arithmetic-mismatch.esj.json
...
Answer:                    Ask for a correction
INVALID
```

- `esj validate --output json` has the member `answer`: `kind`, `headline`, `points`, `remarks`,
  `details`, `checked` and `neverChecked`, every text in `de` and `en`. A remark has the shape of
  a point. The text output prints each remark under the answer as `small difference:`. A file that is refused (exit code 2,
  4 or 7) prints one object with `answer` and `error`, the message that also goes to the error
  stream; an empty file too. A file that does not exist, a folder and a wrong option print the
  error only.
- `esj validate --badge answer.svg` writes the badge, whatever the verdict and also for a file
  without an e-invoice. `--badge-lang de|en` (default: `--report-lang`), `--badge-dark`.
- `esj view` shows the answer in a small card at the top right, the verdict in a line under it,
  and the points under the facts of the invoice, with the small differences in a quiet list
  below them. The report of `--report` shows the answer above its tables. A page that refuses
  the file (several invoices, a limit, a password) carries the headline and icon of the answer.
- `esj serve` and `esj mcp`: the tool `validate` returns `answer`, and a refusal carries it too;
  `badge=light|dark` writes the badge as a file ([`serve.md`](serve.md)).
- Java: `CheckResult.answer()`, `InvoiceCheckException.answer()` and `Badge.svg`; what the reading
  noticed is `CheckResult.imported()`, no point of the answer
  ([`java-api.md`](java-api.md)).

Everything about the answer is a preview ([`compatibility.md`](compatibility.md)).

## The badge

One line: an icon, the headline, a thin line and `ESJ`. It holds nothing of the invoice. The text
is drawn as outlines of Liberation Sans, so the SVG loads no font, no script, no style sheet and no
link. It has no `id`, so several badges can stand in one page. `role="img"` and `aria-label` carry
the headline, its `<title>` too, its `<desc>` says what was checked and which version of ESJ
checked it.

| | light | dark |
|---|---|---|
| clear | ![](answer/clear-light.svg) | ![](answer/clear-dark.svg) |
| review | ![](answer/review-light.svg) | ![](answer/review-dark.svg) |
| correction | ![](answer/correction-light.svg) | ![](answer/correction-dark.svg) |
| do not pay | ![](answer/do-not-pay-light.svg) | ![](answer/do-not-pay-dark.svg) |
| no e-invoice | ![](answer/no-invoice-light.svg) | ![](answer/no-invoice-dark.svg) |
| partly checked | ![](answer/partial-light.svg) | ![](answer/partial-dark.svg) |

As a picture:

```html
<img src="answer.svg" alt="Keine Auffälligkeiten (ESJ)" height="28">
```

A browser shows the `<title>` as a tooltip only where the SVG stands in the page itself:

```html
<span class="esj-answer"><!-- the content of answer.svg --></span>
```

The file is ESJ's own output and holds no script, so it can stand inline. An SVG from anywhere else
should be checked first.

**A badge proves nothing about the invoice.** Anybody can write one, and a badge that came with an
invoice says only what the sender wants it to say. The answer is the one your own run of ESJ gives.
