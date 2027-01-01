# Viewing an invoice: `esj view`

*Part of [EN16931 Semantic JSON](../README.md).*

An electronic invoice has no file type of its own. A double-click shows you raw XML, or a PDF
without the data inside it. `esj view` shows you the invoice as one page in the browser, or with
`--text` in the terminal. It reads UBL, CII, ESJ, and a PDF that carries one of them.

```console
$ esj view --report invoice.pdf
/home/anna/Downloads/esj-view/esj-view-invoice-4120768315283942113/index.html
```

## The page

The header shows seller → buyer, the invoice number, its date and the amount due. For any type
but a commercial invoice it names the type. For a credit note it shows the credit note's number,
its date and the amount credited. On the right you see the result: *GÜLTIG* / *VALID*,
*UNGÜLTIG* / *INVALID*, *NICHT ENTSCHIEDEN* / *UNDECIDED*, or *NICHT GEPRÜFT* / *NOT CHECKED*
without `--report`. Under it, the findings are counted by severity. With `--report` the card
shows the answer for the person who received the invoice instead: its icon and its headline, such
as *Berichtigung anfordern* / *Ask for a correction*, and the verdict and the counts in a small
line under it. The points of the answer stand under the facts of the invoice, money first; of more
than five, the first three, and the rest folded ([`answer.md`](answer.md)). On a narrow screen the
page is one column, the card first. Small differences between page and data, such as another
delivery date, stand in a quiet list under the points, and the value is marked in a quiet colour
in the list *esj checks*. A file without an e-invoice, and one that was not read, opens with the
headline and the icon of its badge: also several invoices, a password and a limit. The report shows the answer above its tables. Under the header sits one tab per view. A tab appears only where it has content, and the first one is selected:

| Tab (de / en) | Shows |
|---|---|
| PDF | a copy of the pages of a PDF input, with a green box around every value of the invoice found on them, and the list of the values beside it |
| Rechnung / Invoice | the letter `esj render` draws from the data, in the same viewer |
| KoSIT | the HTML rendering of `esj render --html` ([`rendering.md`](rendering.md)); none for a document of the 2026 edition |
| Prüfbericht / Report | with `--report`: verdict, identity, checks and findings, and one link that saves the report as a PDF |

To see the PDF beside the invoice, open the page in a second window. Printing prints the selected
tab. The verdict judges the data of the electronic invoice, not the pages of a PDF.

**Whether the pages show that data** is what the list *esj checks* beside the PDF says: the IBAN, the
number, the date, the totals and the VAT, each with its page or *nicht auf der Seite* / *not on the
page* ([`page-checks.md`](page-checks.md)). With `--report`, another account and a missing amount
or number are points of the answer; another account comes first, and an account in another
country makes the answer *Nicht zahlen: Konto prüfen* / *Do not pay: check the account*. Where the IBAN or the amount to pay was not
compared, the card says why, in grey: that is no warning. An account beside the right one stands
in the list, under the IBAN. The marked PDF is a copy without the invoice, titled *Markierte Kopie,
nicht die Rechnung* / *Marked copy, not the invoice*. The link *Ohne Markierungen* / *Without marks*
opens the same copy without boxes.

**The tab never shows the received PDF itself.** A PDF can carry a script, which the PDF viewer of
a browser runs when the file opens, and a link over the whole page, which replaces the page of ESJ
with another address on the first click. So the tab always shows a copy of the pages: with boxes
where ESJ found values, without them where it found none, with `--no-page-check`, and where a form
field on the page leaves its value to the viewer. The copy keeps what the pages show and nothing
the file does: no action, script, link, form, attachment or signature. A form field stays as the
picture the file draws of it. Where the file leaves its value to the viewer, the copy shows it
empty and a line over the PDF says so. Where no copy can be made within the bounds, the tab shows
no PDF, only a sentence and the link. The link *Erhaltene Datei, unverändert* / *Received file,
unchanged* leads to the file as it came, with its signature. It asks the browser to download the
file; a browser that does not do so for a page opened from the disk (Chromium) opens it in a tab
of its own, where the file may act as it would in any viewer, and the page of ESJ stays.

The page runs no script and fetches nothing. The tabs are radio buttons styled by CSS, and every
reference names a file of its directory. A content security policy (`default-src 'none';
style-src 'unsafe-inline'; frame-src 'self' file:; base-uri 'none'; form-action 'none'`) holds
the browser to it. The KoSIT rendering runs its own script for its own tabs, in a frame sandboxed
without the origin of the page. ESJ escapes every text of the document and takes out the
characters that steer the reading order.

### Who signed it

With `--check-signature` the result card also says whether a domain signed the invoice
([`signature.md`](signature.md), a preview): *Signiert von example.de, unverändert* / *Signed by
example.de, unchanged*. Compare the domain with the one you know the sender by. A signature that
does not fit, a key the domain does not stand behind, or an invoice without the signature its
seller's domain promises appears in red, with the advice to ask the sender before you pay. For an
unsigned invoice the card names the domain of the seller's e-mail address: compare that one too. For a
PDF the card adds that the signature covers the invoice data and not the pages: a forger can change
what the page shows and leave the data as they are.

The switch makes `esj view` ask the DNS. Without it, nothing leaves your machine, and the page has no
such line. The entries under [*Open with*](#open-with) do not use it. `--received` and `--dns-server`
work as for `esj validate`. A doubt turns exit code 0 into 10. An ESJ document carries no signature
and is refused with exit code 2 before a page is written.

## In the terminal

`esj view --text` writes no page and opens nothing. It prints the invoice as `esj render --text`
does: seller, buyer, number and dates, the lines as a table, totals, payment, notes and
attachments, and with `--details all` every value besides. It is plain UTF-8 text, `--width`
characters wide (default: `COLUMNS` where it is at least 60, otherwise 100). With `--report`, the
lines of `esj validate` follow under a rule, the answer on the line before the verdict. With `--check-signature` the sentences of the page about
the signature stand first, above anything the invoice itself can say. For a PDF it prints the
embedded invoice, never the page. Without `--report`, a value that is not on the pages is a warning
on the error stream. For a file that leads nowhere it prints the line the page would show, with the
exit code below. `--text` with `--output json` exits with 2.

## Every outcome is a page

From a file manager nobody sees the error stream. So a file that leads nowhere opens a page too:
what the file is, and what to ask the sender for. The message of the run goes to the error stream
and into `--output json`.

| Outcome | Exit | The page says |
|---|---|---|
| Read | 0, with `--report` the verdict's (0, 1, 9), with `--check-signature` 10 instead of 0 where a doubt is left | header and tabs |
| PDF of a profile that is no EN 16931 invoice (MINIMUM, BASIC WL) | 0, with `--report` 1 | the invoice, with the profile named |
| PDF without an electronic invoice | 2 | *This PDF contains no e-invoice.* Ask the sender for it |
| PDF whose attachments were not classified | 2 | it cannot be determined whether it contains one; ask for the XML |
| PDF with several candidates, or one name for two files | 2 | a table: number, file name, content, size, relationship, and the `esj view --report --attachment-index <n>` that opens each; ask which applies |
| ZUGFeRD 1.0 | 4 | it does not conform to EN 16931; ask for an EN 16931 invoice |
| PDF with a password | 2 | *PDF mit Passwort* / *PDF with a password*: ask the supplier for a file without one; the file is not copied |
| Not well-formed, no invoice syntax, empty, a PDF that cannot be parsed, a selector that names nothing | 2 | *not a readable e-invoice*; ask the sender to send it again |
| A limit of the run while reading | 7 | the bound in a reader's words and the option that raises it, with `--report` of an ESJ input the report |
| The letter over `--max-pages` | 7, with `--report` the verdict's | the bound, in the *Invoice* tab |
| The letter refused (an edition this build does not carry, a document that fails the format) | as read | *This invoice cannot be shown here*, in the *Invoice* tab |

Only what a terminal alone can cause gets no page: a name that is no readable file, the standard
input, a command line or a template that does not parse, `--check-signature` on an ESJ document, and
exit codes 3 and 6.

## Files and directory

| File | Bytes of |
|---|---|
| `index.html` | the page |
| `received/<file name>` | the input, for every PDF except an encrypted one and one over `--max-pdf-bytes` |
| `<stem>.copy.pdf` | a copy of the pages without boxes and without anything the file does, titled *Kopie der Seiten, nicht die Rechnung* / *Copy of the pages, not the invoice*; for every PDF that is copied into `received/`, where the copy can be made |
| `<stem>.marked.pdf` | `esj validate <file> --marked …`, with a title in the language of the page; where a value was found on the pages |
| `<stem>.letter.pdf` | `esj render <file> [--template …] [--no-payment-code] [--details …] --lang <l>` |
| `<stem>.kosit.html` | `esj render <file> --html --lang <l>` |
| `<stem>.report.html`, `<stem>.report.pdf` | `esj validate <file> --report-lang <l> --report …`, with `--report` |

`<stem>` is the input name without its last extension. A separator, a control character, a
character that steers the reading order (U+061C, U+200E, U+200F, U+202A to U+202E, U+2066 to
U+2069) and any of `<>:"|?*#%` become `_`; in the name under `received/` the characters that steer
the reading order become `_` as well, and the stem has at most 80 characters. The same input and options
give the same bytes. `--out <dir>` names the directory, creates it where it is missing, replaces
the files above in it, and opens nothing. Without it, esj makes a new `esj-view-<stem>-<number>`.
On Linux it lies below `esj-view` in the downloads directory `xdg-user-dir DOWNLOAD` names (a
browser in a snap or a Flatpak reads neither the temporary directory nor a hidden one of the
home), elsewhere in the temporary directory. **esj never deletes it.** The page footer names it.

The standard output is the absolute path of the page. esj opens it with `open` on macOS, with
`xdg-open` on Linux where `DISPLAY` or `WAYLAND_DISPLAY` is set, and with the URL handler of the
shell on Windows. If no browser starts, you get a warning and the exit code stays.
`--output json` prints an object instead: `page`, `directory`, `opened`, `state` (what the file
turned out to be: `read`, `no-invoice`, `not-established`, `several`, `unsupported`, `encrypted`,
`not-read`, `limit`), `files` (`received`, `copy`, `marked`, `letter`, `html`, `reportHtml`, `reportPdf`,
each `null` where not written), `signature` (the member of `esj validate --output json`, only with
`--check-signature`), `message` (the error text or `null`), `checks`
([the esj checks](page-checks.md#the-json-member), `null` without a PDF) and `validation` (the
object of `esj validate --output json`, `null` without `--report`).

Set the language with `--lang`. Without it, the page is German where the first of `LC_ALL`,
`LC_MESSAGES` and `LANG` that is set (on Windows the user's locale) says German, else English.
`--no-payment-code` leaves the EPC QR code out of the letter. `--details all` closes it with the
values it leaves out otherwise ([the list](letter-layout.md#what-the-letter-leaves-out)). All
options: [`cli.md`](cli.md#view).

## Open with

| System | What is installed | Opens |
|---|---|---|
| Linux, from the deb or rpm | `/usr/share/applications/esj.desktop` and `/usr/share/icons/hicolor/scalable/apps/esj.svg` | `esj view --report %f`, listed under *Open with* for `application/xml`, `text/xml` and `application/pdf` |
| macOS, the native archive | `ESJ Viewer.app` beside `esj`, signed ad hoc, not notarised | `esj view --report --lang <the user's>` for each file Finder hands it, with `esj` beside the bundle, else in `/opt/homebrew/bin` or `/usr/local/bin` |
| Windows | nothing; [`install.md`](install.md#esj-view-from-the-file-manager) has the one-line `esj-view.cmd` to choose once | `esj view --report <file>` |

None of them becomes the default program of a type. If a run of `ESJ Viewer.app` ends without a
page, a dialog shows what esj wrote. [`dist/desktop/`](../dist/desktop/README.md) has the icon
and how the bundle is built.

## Not in this version

Choosing a candidate, switching the language or showing two views side by side on the page (each
needs a script), a dark mode, a window of its own around the page, comparing more of the page with
the data than the esj checks do, a file extension for ESJ, a default association, an installer,
notarisation, and cleaning up old view directories.
