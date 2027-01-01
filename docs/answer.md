# The answer: what the person who received the invoice should do

*Part of [EN16931 Semantic JSON](../README.md).*

A verdict tells a program whether an invoice meets the rules. The person who received it wants to
know something else: pay, look again, or ask for a correction. Every check of `esj validate` also
gives that answer. It is one of five, it has points where there is something to look at, and it
says what was checked. It never changes the verdict or the exit code.

| Answer (de / en) | Picture | What to do |
|---|---|---|
| Keine Auffälligkeiten / No issues found | ![No issues found](answer/clear-light.svg) | Nothing the check found. |
| Bitte ansehen: n Punkte / Please review: n points | ![Please review](answer/review-light.svg) | Look at each point before paying. |
| Berichtigung anfordern / Ask for a correction | ![Ask for a correction](answer/correction-light.svg) | Ask the supplier for a corrected e-invoice. |
| Keine E-Rechnung gefunden / No e-invoice found | ![No e-invoice found](answer/no-invoice-light.svg) | The file holds no e-invoice. |
| Nur teilweise geprüft / Only partly checked | ![Only partly checked](answer/partial-light.svg) | A part of the check did not run. |

ESJ never checks whether the goods were ordered and delivered, and whether the account belongs to
the supplier. Every answer says so.

## How the answer comes about

The rules are read from top to bottom. The first that applies decides the kind; the points of the
later rules are still added.

| # | What the check found | Answer |
|---|---|---|
| 1 | No e-invoice: a PDF with pages only, another kind of file, MINIMUM or BASIC WL, ZUGFeRD 1.0 | No e-invoice found; for the last three the details say that the data can be read |
| 2 | XML that is not well-formed or that its schema refuses; an ESJ document whose format or values are wrong | Ask for a correction |
| 3 | A rule of EN 16931 is broken and the named profile allows it | no point |
| 4 | A rule of EN 16931 is broken and the invoice names an extension ESJ has no rules for | one point |
| 5 | A rule of EN 16931 is broken otherwise | Ask for a correction, one point per rule |
| 6 | A PDF holds several invoices | one point |
| 7 | EN 16931 is met and a rule of the named profile is broken | one point per rule |
| 8 | The pages name another account, or a value of the data is not on the pages | one point each; another account comes first |
| 9 | A signature was asked for and is broken, missing or could not be checked | one point |
| 10 | An attachment of the PDF is unsafe or ambiguous | one point; wrong metadata of the PDF is only a detail |
| 11 | Points were found | Please review |
| 12 | A limit stopped the check, or a part was left out (`--no-syntax`, `--schema-only`, `--rules none`), or the invoice names another edition of EN 16931 | Only partly checked; an answer of 2 to 11 stands |
| 13 | Anything else | No issues found; a profile without rules here is named in the details |

Known defects of the published rules, warnings and information are no points. The same rule from
the native pack and from the published artefact is one point.

## Verdict and answer

- Wrong metadata of a PDF make the verdict INVALID; the invoice inside is fine: *No issues found*.
- ZUGFeRD EXTENDED replaces rules of EN 16931: `conformance.core` is `violated`; no point.
- A page that names another account leaves the verdict VALID; the answer asks to review it.
- Show a person the answer. Store the verdict, its findings and the version of ESJ.

## The points

A point is short: a title of a few words and one or two sentences, without rule numbers. The rule,
the business term paths and the words of the rule set are fields of their own. Two points with the
same sentence in both languages are one point: `rule` is the first rule, `rules` names all. Where two amounts
disagree, both are fields, with their role: *stated* and *computed*, or *in the data* and *on the
page*. An answer that asks for a correction gives every point a text to send:

> In Ihrer Rechnung 4711 passt der Steuerbetrag von 190,00 EUR nicht zu 19 % auf 1.100,00 EUR.
> Bitte senden Sie uns eine berichtigte E-Rechnung.

The points come money first: another account, amounts, tax, mandatory data, the rest. Of more than
five, the page and the report show the first three and fold the rest.

About 40 rules have sentences of their own, filled with the values of the invoice. A missing
mandatory entry is named in plain words, never by its number. The others get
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

- `esj validate --output json` has the member `answer`: `kind`, `headline`, `points`, `details`,
  `checked` and `neverChecked`, every text in `de` and `en`. A file that is refused (exit code 2,
  4 or 7) prints one object with `answer` and `error`, the message that also goes to the error
  stream.
- `esj validate --badge answer.svg` writes the badge, whatever the verdict and also for a file
  without an e-invoice. `--badge-lang de|en` (default: `--report-lang`), `--badge-dark`.
- `esj view` shows the answer in a small card at the top right, the verdict in a line under it,
  and the points under the facts of the invoice. The report of `--report` shows the answer above
  its tables.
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
