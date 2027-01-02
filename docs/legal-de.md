# Legal note (Germany)

*Part of [EN16931 Semantic JSON](../README.md).*

Invoices between businesses in Germany are as a rule e-invoices: every business has had to receive
them since 1 January 2025, and the last transition for issuing them ends on 31 December 2027
([Until when](#until-when-an-issuer-may-use-another-invoice)). ESJ reads, writes and checks the
formats the tax administration names, XRechnung, ZUGFeRD from 2.0.1 and Factur-X among them
([the list](#which-formats-are-an-e-invoice)).

What ESJ checks is technical conformance with EN 16931. It does not check the mandatory details of
§ 14 UStG, and whether a concrete use of ESJ meets the law is for you and your customer to judge.

## In depth

§ 14 Abs. 1 Satz 6 UStG offers two routes to an e-invoice. (1) A format conforming to EN
16931 and to the syntaxes of Directive 2014/55/EU. (2) A format that issuer and recipient agree
on; it must allow the correct and complete extraction of the information the UStG requires into
a format conforming to EN 16931 or interoperable with it. Section 14.1 paragraph 15 of the
Umsatzsteuer-Anwendungserlass, as amended by the BMF letter of 15 October 2025, defines
interoperable: the information must be processable from the original format without loss. A loss
occurs when the content or the meaning of an item changes or is no longer recognisable.

ESJ makes that extraction mechanical. It keys values by EN 16931 business terms, its registry
records the semantic data type of each term, and its canonical form makes the result of an
extraction byte-comparable. The parties assess whether a concrete use of ESJ meets those
requirements, and they must agree on the format first. This page covers invoices between
businesses; it says nothing about invoicing public buyers or about the Peppol network.

### Which formats are an e-invoice

The BMF names formats in its [letter of 15 October 2024](https://www.bundesfinanzministerium.de/Content/DE/Downloads/BMF_Schreiben/Steuerarten/Umsatzsteuer/Umsatzsteuer-Anwendungserlass/2024-10-15-obligatorische-elektronische-rechnung.pdf?__blob=publicationFile&v=4)
(III C 2 - S 7287-a/23/10001 :007), and the Umsatzsteuer-Anwendungserlass has taken them over in
section 14.1. Which of them ESJ checks is in [`formats.md`](formats.md).

| Format | E-invoice | Where it says so |
|---|---|---|
| any format conforming to EN 16931 in UBL or CII | yes, always | Rn. 24, UStAE 14.1 para. 11 |
| XRechnung, and XRechnung with its extension | yes | Rn. 25, UStAE 14.1 para. 13 |
| ZUGFeRD from version 2.0.1, except MINIMUM and BASIC WL | yes | Rn. 25 and 30, UStAE 14.1 para. 14 |
| Factur-X, Peppol BIS Billing | yes, as European formats after the standard | Rn. 26 |
| ZUGFeRD before 2.0.1, MINIMUM, BASIC WL | no | Rn. 30 |
| EDI and other formats outside the standard | where both parties agree and nothing is lost | Rn. 33 f., UStAE 14.1 para. 15 |
| a PDF, an image, paper | no: another invoice | see below |

### Until when an issuer may use another invoice

The duty to issue an e-invoice between domestic businesses has a transition. The BMF states it in
its [questions and answers on the e-invoice](https://www.bundesfinanzministerium.de/Content/DE/FAQ/e-rechnung.html),
question 11, read 2026-12-21. "Another invoice" (*sonstige Rechnung*) is paper, or an electronic
format such as a PDF, which needs the recipient's consent.

| Until | Who may still issue another invoice |
|---|---|
| 31 December 2026 | every issuer |
| 30 June 2027 | every issuer, for a supply made before 1 January 2027; the invoice is issued and transmitted by that day |
| 31 December 2027 | an issuer with a turnover of up to 800,000 euro in the previous year; and EDI procedures that do not meet the requirements of an e-invoice |

### Checked against the BMF letter of 15 October 2026

The format, the registries, the bindings and the rule packs stay as they are after the
[BMF letter of 15 October 2026](https://www.bundesfinanzministerium.de/Content/DE/Downloads/BMF_Schreiben/Steuerarten/Umsatzsteuer/Umsatzsteuer-Anwendungserlass/2026-10-15-obligatorische-elektronische-rechnung.html) (III C 5 - S 7287-a/00019/021/017), checked
paragraph by paragraph on 2026-10-15. The letter applies to supplies from 1 January 2025, with a
transition until 31 December 2027. The tax authorities do not object to an e-invoice issued until
31 December 2026 that follows the letters of 15 October 2024 and 15 October 2025.

| Rn. | What the letter says | What ESJ offers |
|---|---|---|
| 3 f. | a final invoice after partial invoices may, until 30 June 2030, deduct the partial amounts paid as one sum in BT-113, the details in BT-22 or in an embedded attachment (BG-24) | BT-113 is input, and `derive()` computes BT-115 from it by BR-CO-16; the domain API writes BT-22 (`note`), the partial invoices in BG-3 (`precedingInvoice`) and embedded attachments (`Attachment.embedded`) |
| 8 f. | KoSIT and FeRD map the mandatory details of §§ 14, 14a UStG to business terms and groups ([KoSIT](https://xeinkauf.de/aktuelles/xrechnung/pflichtangaben-nach-ustg-en16931), [FeRD](https://www.ferd-net.de/faqs/pflichtangaben-in-e-rechnungen)) | those mandatory details are not checked in this version |
| 10–12 | the description of the supply belongs in the structured part; further detail may go into an embedded attachment | BT-153 and BT-154 per line; further detail as an embedded attachment (BG-24, BT-125) |
| 13 f. | construction work: the trades as invoice lines, the bill of quantities as an embedded human-readable attachment, or structured through an extension | BG-24 with BT-125, or the sub-lines BG-DEX-01 of the XRechnung extension, read and written in UBL and CII (`--extension xrechnung`) |
| 17–19 | gross-price invoices | [`b2c.md`](b2c.md#deriving-the-net-invoice) |
| 20 f. | a correction is an e-invoice of a correction type | BT-3 384, a code of the credit-note family or 389, the corrected invoice in BG-3; the letter layout prints that reference under the title ([`letter-layout.md`](letter-layout.md#document-types)) |
| 22 f. | format errors, business-rule errors and content errors are told apart for VAT | the verdict is technical conformance ([`validation.md`](validation.md#verdict-and-exit-code)) |
| II | UStAE 14.1 and 14.5 now say *eingebettet*: supplementary details travel inside the e-invoice | an attachment is embedded (BT-125), not referenced by URL (BT-124); in a hybrid PDF the XML is the invoice, so the attachment belongs inside the XML |

This page states the legal texts it cites; it is not legal advice.
