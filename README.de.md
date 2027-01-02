# ESJ macht E-Rechnung nutzbar

[English](README.md) · **Deutsch**

[![CI](https://github.com/bsnsoft/esj/actions/workflows/ci.yml/badge.svg)](https://github.com/bsnsoft/esj/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/bsnsoft/esj?include_prereleases&label=release&color=blue)](https://github.com/bsnsoft/esj/releases)
[![Maven Central](https://img.shields.io/maven-metadata/v?metadataUrl=https%3A%2F%2Frepo1.maven.org%2Fmaven2%2Fde%2Fbsnsoft%2Fesj%2Fesj-bom%2Fmaven-metadata.xml&label=Maven%20Central&color=blue)](https://central.sonatype.com/artifact/de.bsnsoft.esj/esj-bom)
[![Homebrew](https://img.shields.io/badge/homebrew-bsnsoft%2Ftap%2Fesj-blue)](https://github.com/bsnsoft/homebrew-tap)
[![License](https://img.shields.io/github/license/bsnsoft/esj)](LICENSE)

**E-Rechnungen kommen als UBL, als CII oder in einem PDF. Ihre Software bekommt aus jeder dieselbe
einfache Rechnung: JSON, das sie speichern, durchsuchen und vergleichen kann. Mit XML haben Sie nichts
mehr zu tun.**

Wo steht, was Sie zahlen müssen?

| | Der Zahlbetrag |
|---|---|
| UBL | `Invoice/cac:LegalMonetaryTotal/cbc:PayableAmount` |
| CII, ZUGFeRD, Factur-X | `rsm:CrossIndustryInvoice/`<br>`rsm:SupplyChainTradeTransaction/`<br>`ram:ApplicableHeaderTradeSettlement/`<br>`ram:SpecifiedTradeSettlementHeaderMonetarySummation/`<br>`ram:DuePayableAmount` |
| **ESJ, egal was ankam** | **`invoice.documentTotals().amountDueForPayment()`** |

## In Ihrem Code

```java
Invoice invoice = En16931.view(document);
String number = invoice.invoiceNumber().value();
String seller = invoice.seller().name();
BigDecimal amountDue = invoice.documentTotals().amountDueForPayment();
for (InvoiceLine line : invoice.invoiceLines()) {
    System.out.println(line.item().name() + ": " + line.netAmount());
}
```

Das ist alles, egal ob `document` aus UBL, CII oder einem PDF kam. Kein XPath, keine Namensräume, und
Ihr Editor ergänzt die Namen, in [Java](docs/java-api.md), [TypeScript](docs/bindings-ts.md) und
[C#](docs/bindings-csharp.md).

## Was ESJ für Sie tut

| | Zum Beispiel |
|---|---|
| **[Übersetzen](docs/bindings.md)** | Ihr Lieferant schickt UBL, Ihr Kunde will CII: `esj convert invoice.xml --to cii`. |
| **[Ein&nbsp;Modell](docs/java-api.md)** | `invoice.seller().name()` ist der Verkäufer, egal welche Datei ankam. |
| **[Datenbank](docs/storage.md)** | »Alle Rechnungen dieses Lieferanten über 1.000 Euro« ist eine Abfrage, in SQL oder NoSQL. |
| **[Fingerabdruck](SPEC.md#8-digests)** | Dieselbe Rechnung kommt per Mail als PDF und aus einem Portal als XML: gleicher Digest, also buchen Sie sie nur einmal. |
| **[Prüfung](docs/answer.md)** | »In der Rechnung 200,00 EUR, richtig 190,00 EUR.« ESJ sagt, was falsch ist, nicht nur, welche Regel verletzt ist. |
| **[Betrugswarnung](docs/page-checks.md)** | Im PDF steht ein Konto in Litauen, in den Daten eines in Deutschland: Sie wissen es, bevor Sie zahlen. |
| **[Viewer](docs/view.md)** | Jemand schickt Ihnen eine XML-Datei: `esj view invoice.xml` zeigt die Rechnung darin. |
| **[Versand](docs/letter-layout.md)** | Ihre Daten gehen hinein, ein PDF auf Ihrem Briefpapier kommt heraus, mit der E-Rechnung darin. |
| **[Signatur](docs/signature.md)** | Ihr Kunde sieht, dass die Rechnung von Ihrer Domain kommt und niemand sie verändert hat. |
| **[Kommandozeile](docs/cli.md)** | `esj get invoice.pdf /BG-22/BT-115` zeigt, was Sie zahlen müssen. |
| **[API](docs/serve.md)** | Ihre Software ist in PHP oder Python geschrieben? Datei an `esj serve` schicken, JSON zurückbekommen. |
| **[KI](docs/serve.md)** | »Welche Rechnungen in diesem Ordner sind falsch?« Ihr Agent findet es mit `esj mcp` heraus. |
| **Privat** | Alles läuft auf Ihrem Rechner, keine Rechnung verlässt ihn. |
| **Editor** | Eine E-Rechnung schreiben, ganz ohne andere Software. Bald. |

Neu hier? [FAQ auf Deutsch](docs/faq-de.md) · [Die erste Stunde](docs/getting-started.md) (englisch) ·
[Was das Gesetz verlangt](docs/legal-de.md) (englisch) · [alle Seiten](docs/README.md) (englisch)

## Ausprobieren

```shell
brew install bsnsoft/tap/esj
esj convert invoice.pdf
```

Linux, Windows, Docker und das Jar: [`docs/install.md`](docs/install.md).

## In Ihrer Datenbank

Gespeichert sieht dieselbe Rechnung so aus. Jede Angabe steht unter der Nummer, die ihr die
europäische Norm EN 16931 gibt. Niemand muss sich Spaltennamen ausdenken:

```json
{
  "format": "EN16931-Semantic-JSON",
  "version": "1.0",
  "semanticModel": "EN16931-1:2017+A1:2019/AC:2020",
  "values": {
    "/BT-1": "RE-2026-0042",
    "/BG-4/BT-27": "Example GmbH",
    "/BG-4/BT-29/0": { "value": "0088123456785", "scheme": "0088" },
    "/BG-25/0/BT-131": "250"
  }
}
```

`/BT-1` ist die Rechnungsnummer, `/BG-25/0/BT-131` der Nettobetrag der ersten Position.

Die Rechnung steht in einer Spalte. Die Abfrage bleibt gleich, egal aus welcher Datei sie kam:

```sql
SELECT id,
       document -> 'values' ->> '/BT-1'                    AS invoice_number,
       document -> 'values' ->> '/BG-4/BT-27'              AS seller_name,
      (document -> 'values' ->> '/BG-22/BT-112')::numeric  AS total_with_vat
  FROM invoice;
```

PostgreSQL, Schritt für Schritt: [`docs/storage.md`](docs/storage.md).

## Und ist die Rechnung in Ordnung?

Das prüft ESJ auch und sagt es in einer Zeile. Im Browser ausprobieren, ohne Installation:
**[esj.bsnsoft.de](https://esj.bsnsoft.de)**. Dort läuft die neueste Version, und keine Datei wird
gespeichert.

| ESJ sagt | Das heißt für Sie |
|---|---|
| ![Gültige E-Rechnung](docs/answer/clear-de-light.svg) | Hier ist nichts zu tun. |
| ![2 Punkte prüfen](docs/answer/review-de-light.svg) | Erst zwei Dinge ansehen. |
| ![Berichtigung nötig](docs/answer/correction-de-light.svg) | Eine neue Rechnung anfordern. Den Text schreibt ESJ. |
| ![Betrug möglich](docs/answer/do-not-pay-de-light.svg) | PDF und Daten nennen Konten in verschiedenen Ländern. Erst anrufen. |
| ![Keine E-Rechnung](docs/answer/no-invoice-de-light.svg) | Nur das Bild einer Rechnung. |

![esj view: Gültige E-Rechnung](docs/images/view-valid-de.png)

## Kann ich mich darauf verlassen?

ESJ führt die offiziellen Regeln von CEN und KoSIT aus und daneben seine eigenen. Bei den 149
Dokumenten des Vergleichs nennt es dieselben Regeln wie der KoSIT-Validator. Jede Abweichung, die wir
kennen, ist aufgeschrieben ([`docs/conformance.md`](docs/conformance.md)). Das Format ist seit Version
1.0.0 stabil, der Code ist Open Source (Apache 2.0).

Alles Technische steht in der [englischen README](README.md#for-the-details).

Autor: Christian Bürckert. Herausgeber: BSNSoft Solutions GmbH.
