# Which invoices ESJ reads and checks

*Part of [EN16931 Semantic JSON](../README.md).*

Does ESJ read the invoices you get? If they are XRechnung, ZUGFeRD, Factur-X, Peppol BIS or an
e-invoice of another country built on the European standard EN 16931, yes: as XML or inside a PDF.
It checks the common core of every one of them, and on top the extra rules of XRechnung and
ZUGFeRD, and those of Peppol once you fetch them.

Which one you have, and what was checked, `esj validate` says in two of its lines:

```text
EN 16931 core rules:       met
Profile rules:             met — XRechnung 3.0 (urn:cen.eu:en16931:2017#compliant#urn:xeinkauf.de:kosit:xrechnung_3.0)
```

The tables below say it invoice by invoice; ✓ means checked.

An invoice names the rules it follows in BT-24. Many such names are in use, and most of them build
on one core, EN 16931. ESJ checks that core for every one of them. Whether it also checks what a
profile adds depends on whether it carries the rules of that profile.

So check the core always. Check the profile where it matters to you: a public buyer in Germany asks
for XRechnung, a buyer on the Peppol network for Peppol BIS.

## Built on EN 16931

✓ means the check runs to an answer. – means ESJ has no rules for it and says so: the verdict is
`INDETERMINATE`, never `VALID` ([`validation.md`](validation.md#when-a-profile-brings-no-rules-with-it)).

| Invoice | BT-24 | Syntax | Core | Profile |
|---|---|---|:-:|:-:|
| EN 16931 alone, ZUGFeRD / Factur-X EN 16931 | `urn:cen.eu:en16931:2017` | UBL, CII | ✓ | none |
| XRechnung 3.0, ZUGFeRD XRECHNUNG | `urn:cen.eu:en16931:2017#compliant#urn:xeinkauf.de:kosit:xrechnung_3.0` | UBL, CII | ✓ | ✓ |
| XRechnung 3.0 with its extension | `urn:cen.eu:en16931:2017#compliant#urn:xeinkauf.de:kosit:xrechnung_3.0#conformant#urn:xeinkauf.de:kosit:extension:xrechnung_3.0` | UBL, CII | ✓ | ✓ |
| ZUGFeRD / Factur-X BASIC | `urn:cen.eu:en16931:2017#compliant#urn:factur-x.eu:1p0:basic` | CII | ✓ | ✓ |
| ZUGFeRD / Factur-X EXTENDED | `urn:cen.eu:en16931:2017#conformant#urn:factur-x.eu:1p0:extended` | CII | ✓ | ✓ |
| Peppol BIS Billing 3 | `urn:cen.eu:en16931:2017#compliant#urn:fdc:peppol.eu:2017:poacc:billing:3.0` | UBL, CII | ✓ | – ¹ |
| XRechnung 2.3 | `urn:cen.eu:en16931:2017#compliant#urn:xoev-de:kosit:standard:xrechnung_2.3` | UBL, CII | ✓ | – |
| XRechnung 2.0 | `urn:cen.eu:en16931:2017#compliant#urn:xoev-de:kosit:standard:xrechnung_2.0` | UBL, CII | ✓ | – |
| XRechnung 1.2 | `urn:cen.eu:en16931:2017#compliant#urn:xoev-de:kosit:standard:xrechnung_1.2` | UBL, CII | ✓ | – |
| A specification of another country, here the Dutch one | `urn:cen.eu:en16931:2017#compliant#urn:fdc:nen.nl:nlcius:v1.0` | UBL, CII | ✓ | – |
| An extension of another country, here the French one | `urn:cen.eu:en16931:2017#conformant#urn.cpro.gouv.fr:1p0:extended-ctc-fr` | UBL, CII | ✓ ² | – |

¹ ✓ with the Peppol rules, which you fetch once with `esj packs fetch`: OpenPeppol does not license
them for redistribution ([`validation.md`](validation.md#packs-made-on-this-machine)).
² An extension may relax a rule of the core. Where ESJ has no rules for the extension, a broken core
rule is listed as a warning and does not decide.

ESJ writes every one of these as UBL or CII, and the ZUGFeRD and XRechnung ones into a PDF as well
([`pdf-output.md`](pdf-output.md)). Only where both columns are ✓ or the profile is "none" can it
confirm that what it wrote is right.

## Recognised, and no invoice of EN 16931

| File | What ESJ does |
|---|---|
| ZUGFeRD / Factur-X MINIMUM and BASIC WL | reads the values, and says that the file is not an EN 16931 invoice: it holds the data for a booking, not a whole invoice |
| ZUGFeRD 1.0, in a PDF or as XML | recognises it and does not read it: it is older than the standard. `esj extract` hands you the XML of a PDF |

## Not read

EDIFACT, FatturaPA, KSeF FA, Facturae and other formats of their own; a PDF without an embedded
invoice; an image; paper. ESJ never guesses an invoice from a page. The answer names FatturaPA,
KSeF FA and Facturae by the root element of the XML ([`answer.md`](answer.md)).

EN 16931-1:2026, and XRechnung 4.0 with it, waits for bindings and rules that are published for
anyone to use. An XML invoice that names this edition in BT-24 is read by the terms of 2017, and its
verdict stays open (`INDETERMINATE`), whatever the rules of 2017 find in it. For ESJ documents, ESJ
holds the terms of 2026 and a native rule pack ([`editions.md`](editions.md)).

## What it means in Germany

[`legal-de.md`](legal-de.md#which-formats-are-an-e-invoice) says which of these the tax
administration takes for an e-invoice.
