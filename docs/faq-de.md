# FAQ (Deutsch)

*Teil von [EN16931 Semantic JSON](../README.md).* Englisch: [`faq.md`](faq.md).

Jede Frage beantwortet ein Befehl oder ein Ausschnitt. Setzen Sie Ihre eigene Datei ein, wo eine
Zeile `invoice.xml` (UBL oder CII), `invoice.pdf` (Factur-X oder ZUGFeRD), `invoice.esj.json` (ein
ESJ-Dokument), `letterhead.json` (eine Render-Vorlage) oder `pages.pdf` (eine PDF/A-3-Datei ohne
Rechnung) nennt.

Ein Test führt jede `esj`-Zeile über Dateien des Repositorys aus. Ausgenommen sind nur die Zeile,
die ein installiertes veraPDF braucht, und die, die über das Netz holt. Jeder andere Block steht
wörtlich auf der verlinkten englischen Seite, und dort führt ein Test ihn aus.

## Lesen

**Wie lese ich eine E-Rechnung, egal in welcher Syntax sie kam?**
```sh
esj convert invoice.xml                     # UBL, CII oder invoice.pdf rein; das ESJ-Dokument raus
```

**Wie komme ich an einen einzelnen Wert, etwa Rechnungsnummer oder Gesamtbetrag?**
```sh
esj get invoice.xml /BT-1                   # die Rechnungsnummer
esj get invoice.pdf /BG-22/BT-112           # der Bruttobetrag, direkt aus dem Hybrid-PDF
```

**Wie komme ich an eine einzelne Rechnungsposition?**
```sh
esj get invoice.xml /BG-25/0/BT-131         # der Nettobetrag der ersten Position
```

**Wie sehe ich alle Werte auf einmal?**
```sh
esj list invoice.xml                        # eine Zeile je Term: Pfad, Typ, Wert
```

**Wie sehe ich auf einen Blick, was eine Datei ist?**
```sh
esj inspect invoice.pdf                     # Syntax, Profil, Parteien, Summen, Digests; Exit 9, nie ein Urteil
```

**Wie hole ich das XML aus einem ZUGFeRD-PDF?**
```sh
esj extract invoice.pdf --list
esj extract invoice.pdf --out factur-x.xml
```

**Wie mache ich eine E-Rechnung lesbar?**
```sh
esj render invoice.xml --html --out invoice.html   # eine Seite, ohne Abhängigkeiten
esj render invoice.xml --out invoice.pdf           # eine PDF/A-3b-Datei
```

**Kann ich eine Rechnung im Terminal lesen?**
```sh
esj render invoice.xml --text --out -              # reiner Text, so breit wie das Terminal
esj view invoice.pdf --text --report               # dasselbe, darunter das Ergebnis der Prüfung
```

## Prüfen

**Wie validiere ich eine E-Rechnung?**
```sh
esj validate invoice.xml                    # XML-Schema, Schematron und Geschäftsregeln; VALID, Exit 0
```

**Wie prüfe ich eine XRechnung gegen die KoSIT-Regeln?**
```sh
esj validate invoice.xml                    # das Paket folgt aus BT-24: xrechnung/3.0.2/2026-10-12
esj validate --extension xrechnung invoice.xml   # zusätzlich die Erweiterungsterme der XRechnung
```

**Wie prüfe ich eine Rechnung nach Peppol BIS Billing 3.0?** Holen Sie die Peppol-Regeln einmal,
dann prüfen Sie damit. Die Peppol-Artefakte darf niemand weitergeben. Deshalb bringt esj ein Rezept mit und baut das Paket auf Ihrem Rechner
([`validation.md`](validation.md#packs-made-on-this-machine)).
```sh
esj packs fetch peppol-bis-billing --into esj-packs   # einmal, über das Netz: Release 3.0.22, SHA-256 geprüft, hier kompiliert
esj validate --packs esj-packs invoice.xml  # oder ESJ_PACKS=esj-packs; das Paket folgt aus BT-24
```

**Wie prüfe ich ein Factur-X- oder ZUGFeRD-PDF, Container und Rechnung?** Prüfen Sie das PDF:
ESJ prüft die Datei und die Rechnung darin. Für Dateien der Profile BASIC und EXTENDED gelten die Regeln des Profils, die von ZUGFeRD 2.6
([`validation.md`](validation.md#zugferd-and-factur-x)).
```sh
esj validate invoice.pdf                    # Container: OK / Invoice: VALID
```

**Wie prüfe ich, ob auf der Seite steht, was in der XML steht?** Die Prüfung sucht IBAN, Nummer,
die Daten, Summen und Umsatzsteuer der XML im Text der Seiten und warnt
([`page-checks.md`](page-checks.md)). Das Fälligkeitsdatum darf dort als Frist stehen: `Zahlbar
innerhalb von 30 Tagen`. Nennt die XML den letzten Tag der Skontofrist und gewährt die Seite länger,
warnt sie auch. Das Lieferdatum darf als Monat stehen, `Leistung im Dezember 2026`, und nennt die
Seite gar kein anderes Datum, bleibt es ungeprüft. Das Urteil bleibt.
```sh
esj validate invoice.pdf                    # esj checks: jeder Wert mit seiner Seite, oder "not on the page"
esj validate invoice.pdf --marked marked.pdf   # die Seiten mit einem grünen Kasten um jeden gefundenen Wert
```

**Wie weise ich die Konformität in einer Datei nach?**
```sh
esj validate invoice.pdf --report proof.pdf # oder proof.html: Digests, Pakete, Befunde, die Rechnung
```

**Was mache ich mit einer Rechnung, die ich bekommen habe?** Neben dem Urteil gibt ESJ eine von
sechs Antworten, etwa *Keine Auffälligkeiten* oder *Berichtigung anfordern*, mit ihren Punkten auf
Deutsch und Englisch. Eine Vorschau ([`answer.md`](answer.md)).
```sh
esj validate invoice.xml                    # Answer: No issues found, in der Zeile vor dem Urteil
esj validate invoice.xml --badge answer.svg   # die Antwort als kleines SVG-Bild; --badge-lang en für Englisch
```

**Auf der Seite steht ein anderes Konto. Was nun?** Noch nicht zahlen. Steht das Konto der Seite in
einem anderen Land als das der Daten, oder umgekehrt, lautet die Antwort *Nicht zahlen: Konto
prüfen*: Rufen Sie den Lieferanten unter einer Nummer an, die Sie schon kennen. Ein anderes Konto im
selben Land ist ein Punkt zum Ansehen ([`answer.md`](answer.md#how-much-a-difference-between-page-and-data-weighs)).
```sh
esj validate invoice.pdf                    # die Zeilen der esj checks, und die Antwort vor dem Urteil
```

**Wie zeige ich, dass eine Rechnung von mir kommt, und prüfe eine, die ich bekomme?** Unterschreiben
Sie sie mit Ihrem eigenen Schlüssel, dessen öffentlicher Teil im DNS Ihrer Domain steht. Der Empfänger sieht, welche Domain
unterschrieben hat und ob die Datei verändert wurde. Eine Vorschau ([`signature.md`](signature.md)).
```sh
esj keys new --out 2027a.pem --domain example.de --selector 2027a   # einmal; gibt den Eintrag für das DNS aus
esj sign invoice.xml --key 2027a.pem --domain example.de --selector 2027a --out signed.xml
esj validate --check-signature signed.xml   # fragt das DNS; Signature: intact — example.de signed exactly these bytes
```

**Wie prüfe ich PDF/A, statt der Deklaration zu glauben?**
```sh
esj validate invoice.pdf --verapdf /opt/verapdf   # ein eigenes veraPDF, nie gebündelt
```

**Wie prüfe ich die Geschäftsregeln auf den Daten, ohne XML?**
```sh
esj validate invoice.esj.json               # das Regelpaket über die Terme; die Artefakte über das im Speicher geschriebene CII
```

**Wie erkenne ich, ob zwei Dateien dieselbe Rechnung sind, in UBL, CII oder PDF?**
```sh
esj diff invoice.xml invoice.pdf            # derselbe semantische Digest: kein Unterschied, Exit 0
```

**Wie bekomme ich ein Ergebnis, das ein Programm lesen kann?**
```sh
esj validate invoice.xml --output json      # invoice.ok, syntax.findings, rules.findings, reasons
```

**Wie unterscheide ich »ungültig« von »konnte nicht geprüft werden«?** Der Exit-Code sagt es: 0
`VALID`, 1 `INVALID`, 9 `INDETERMINATE` mit `reasons`, 7 ein Limit ohne Urteil ([`cli.md`](cli.md#exit-codes)).

**Warum ist eine Rechnung, die eine Erweiterung nennt, `INDETERMINATE` und nicht `INVALID`?** Weil
ESJ für diese Erweiterung keine Regeln hat. Eine Erweiterung wie die französische `…#conformant#urn.cpro.gouv.fr:1p0:extended-ctc-fr` darf Regeln der
EN 16931 lockern. Ohne ihre Regeln werden Befunde gegen das Kernmodell als Warnungen aufgeführt und
entscheiden nicht. Bringen Sie ihre Regeln mit `--packs` mit, oder nennen Sie ein Paket, um streng
nach dem Kernmodell zu fragen ([`validation.md`](validation.md#when-a-profile-brings-no-rules-with-it)).
```sh
esj validate --pack xrechnung/3.0.2/2026-10-12 invoice.xml   # die Kernregeln entscheiden: eine verletzte ist INVALID
```

**Warum besteht eine griechische USt-IdNr. `EL…`, obwohl das offizielle Schematron sie ablehnt?**
Weil EN 16931-1 das Präfix `EL` zulässt und Release 1.3.17 des EN-16931-Schematrons es irrtümlich
ablehnt. Das Paket
nennt das als bekannten Fehler. Der Befund ist eine Warnung mit Link auf das Issue, und die Rechnung
bleibt `VALID`. Ein Empfänger, dessen Validator die Regel unverändert ausführt, lehnt sie ab;
`--as-published` gibt diese Antwort ([`validation.md`](validation.md#known-defects-of-published-rules)).
```sh
esj validate --as-published invoice.xml      # jeder Befund auf der Stufe des veröffentlichten Artefakts
```

**Wie prüfe ich bei einer sehr großen Datei nur das Schema?**
```sh
esj validate --schema-only invoice.xml       # Schema und native Regeln; INDETERMINATE, exit 9, außer das Schema lehnt ab
```

**Was sagen die zwei Zeilen über dem Urteil?** Ob die Rechnung die Regeln des Kernmodells der
EN 16931 erfüllt und die Regeln des Profils, das sie nennt. Eine EXTENDED-Rechnung darf eine
Kernregel verletzen, die ihr Profil erlaubt, und trotzdem `VALID` sein; eine XRechnung kann jede
Kernregel erfüllen und eine eigene verletzen. Die Zeilen ändern das Urteil nie
([`validation.md`](validation.md#core-rules-and-profile-rules)).

**Welche offiziellen Artefakte laufen, in welcher Version?**
```sh
esj --list-packs                            # XML-Schema, EN-16931-Schematron, XRechnung-Schematron, Lizenzen
```

## Speichern und abfragen

**Wie speichere ich eine E-Rechnung?**
```sql
CREATE TABLE invoice (
    id              BIGSERIAL PRIMARY KEY,
    document        JSONB     NOT NULL,
    semantic_digest CHAR(64)  NOT NULL
);
```

**Wie frage ich Rechnungen in der Datenbank ab?**
```sql
SELECT document -> 'values' ->> '/BT-1' AS invoice_number
  FROM invoice
 WHERE document -> 'values' ->> '/BG-4/BT-27' = ?
```

**Wie indiziere ich die Rechnungsnummer?**
```sql
CREATE INDEX invoice_number_idx ON invoice ((document -> 'values' ->> '/BT-1'));
```

**Wie erkenne ich ein Duplikat, egal in welcher Syntax es kam?**
```sh
esj canonicalize invoice.xml --digest       # semantic: gleich für UBL und CII derselben Rechnung
```

**Wie unterscheide ich eine geänderte Rechnung von einer geänderten Datei?**
```sh
esj canonicalize invoice.esj.json --digest  # semantic: der Inhalt; document: die ganze Datei
```

**Bleiben Dokumente im Format 0.1, wie sie sind?** Ja. Ein Leser des Formats 1.0 liest ein
Dokument der Version 0.1 und schreibt es in dieser Version. Kanonische Bytes und beide Digests
bleiben gleich. Ein Dokument, das Sie jetzt erzeugen, trägt `1.0` ([`compatibility.md`](compatibility.md#the-format)).

**Wie behalte ich den Bezug zu den Bytes, die ankamen?**
```sh
esj convert invoice.xml                     # endet mit "source": Syntax und SHA-256 der Eingabe
```

## Erzeugen

**Wie erzeuge ich aus meinen Daten eine E-Rechnung, ohne UBL oder CII zu kennen?**
```sh
esj convert invoice.esj.json --to ubl --out invoice.ubl.xml   # oder --to cii
```

**Wie konvertiere ich UBL nach CII oder zurück?**
```sh
esj convert invoice.xml --to cii --out invoice.cii.xml
```

**Wie bekomme ich ein gut aussehendes PDF auf meinem Briefpapier?**
```sh
esj render invoice.esj.json --template letterhead.json --out invoice.pdf   # das Brief-Layout, DIN 5008
```

**Wie erzeuge ich ein Factur-X- oder ZUGFeRD-PDF?**
```sh
esj render invoice.esj.json --template letterhead.json --embed cii --out invoice.pdf
```

**Wie hänge ich eine E-Rechnung an ein PDF, das ich schon habe?**
```sh
esj embed pages.pdf invoice.esj.json --out invoice.pdf   # die Rechnungs-XML angehängt; PDF/A-3 bleibt, was es war
```

**Kann ich das Zeichen `EN 16931:2017 via ESJ` weglassen?** Ja, mit `--mark none` oder
`"mark": "none"` in der Vorlage. `--mark plain` setzt es ohne Rahmen. Das Zeichen sagt, dass das PDF
die Rechnung als strukturierte Daten enthält. Es ist Ihre Aussage über die Datei, kein Zertifikat
([`letter-layout.md`](letter-layout.md#the-mark-of-a-hybrid-invoice)).
```sh
esj render invoice.esj.json --template letterhead.json --embed cii --mark none --out invoice.pdf
```

**Steht auf dem Brief alles, was in der Rechnung steht?** Alles außer einer kurzen, festen Liste:
technische Angaben wie die Spezifikationskennung BT-24 und der Ansprechpartner beim Käufer. Es ist
keine Pflichtangabe dabei. `esj render` nennt auf der Fehlerausgabe, was davon diese Rechnung
enthält, und `--details all` druckt es mit
([die Liste](letter-layout.md#what-the-letter-leaves-out)).
```sh
esj render invoice.esj.json --details all --out invoice.pdf
```

**Wie kommt ein GiroCode auf die Rechnung?**
```sh
esj render invoice.esj.json --out invoice.pdf   # das Brief-Layout setzt ihn in den Zahlungsblock, wo die Rechnung eine Überweisung nennt
```

**Wie zeige ich einem Verbraucher die Bruttopreise (B2C)?**
```sh
esj render examples/b2c-gross.esj.json --extension b2c --template examples/templates/gross.json --out invoice.pdf
```

**Wie stelle ich eine Endrechnung nach Abschlagsrechnungen aus?** Nennen Sie jede Abschlagsrechnung
in BG-3. Die vereinnahmten Teilentgelte stehen als eine Summe in BT-113, die Einzelheiten in BT-22
oder in einem eingebetteten Anhang (BG-24). `derive()` rechnet den Zahlbetrag BT-115 abzüglich
BT-113. Die Domänen-API hat dafür `precedingInvoice(number, issued)`, `paidAmount(...)`, `note(...)`
und `attachment(Attachment.embedded(...))`. Das BMF-Schreiben vom 15.10.2026 lässt das bis zum
30.06.2030 zu (Rn. 3 f., [`legal-de.md`](legal-de.md)).

**Wie rechne ich Bauleistungen mit Leistungsverzeichnis ab?** Die Gewerke werden Positionen der
Rechnung. Das Leistungsverzeichnis wird ein eingebetteter menschenlesbarer Anhang (BG-24) oder,
strukturiert, Unterpositionen BG-DEX-01 der XRechnung-Erweiterung (BMF-Schreiben vom 15.10.2026, Rn. 13 f.).
```sh
esj get --extension xrechnung conformance/kosit/business-cases/extension/04.01a-INVOICE_ubl.xml /BG-25/0/BG-DEX-01/0/BT-131   # der Nettobetrag der ersten Unterposition von Position 1
```

**Wie berichtige ich eine Rechnung?** Senden Sie eine E-Rechnung eines Berichtigungstyps: 384, eine
kaufmännische Gutschrift (381, `Invoice.creditNote(profile)`) oder eine Gutschrift des
Leistungsempfängers (389). Sie nennt die berichtigte Rechnung in BG-3
(`precedingInvoice(number, issued)`). Das Brief-Layout druckt diesen Bezug unter den Titel
(BMF-Schreiben vom 15.10.2026, Rn. 20 f.).
```sh
esj render examples/credit-note.esj.json --out credit-note.pdf   # der Titel nennt die Gutschrift, die Zeile darunter die berichtigte Rechnung
```

**Wie hebe ich eine Rechnung auf EN 16931-1:2026, die als Vorschau unterstützte Ausgabe?**
```sh
esj upgrade invoice.esj.json --to 2026 --out invoice-2026.esj.json   # nennt jeden offenen Punkt, rundet nie
```

## Integrieren

**Wie rufe ich es aus einem Service auf, für Eingaben, denen ich nicht traue?**
```sh
java -Xmx512m -XX:+ExitOnOutOfMemoryError -jar esj.jar validate - --output json --max-runtime 30s < invoice.xml
```

**Wie verarbeite ich sehr große Rechnungen, 80 MB und 300 000 Positionen?**
```sh
esj validate --limits large --max-runtime 10m invoice.xml   # Streaming-Reader; Regeln linear in den Positionen
```

**Wie bekomme ich es auf eine Maschine ohne Java?**
```sh
dist/package.sh native                      # eine native Binary; auch runtime-image, docker, zip
```

**Wie bilde ich eine E-Rechnung auf mein eigenes Datenmodell ab?**
```sh
esj list invoice.xml --format json          # ein Objekt je Term: path, datatype, value
```

**Wie nutze ich es aus TypeScript?** ([`bindings-ts.md`](bindings-ts.md))
```ts
const document = readDocumentOrThrow(await readFile('invoice.esj.json'));
document.values.get('/BG-25/0/BT-131');           // { value: '1080' }
```

**Wie nutze ich es aus C#?** ([`bindings-csharp.md`](bindings-csharp.md))
```csharp
SemanticDocument invoice = EsjReader.Strict().Read(File.ReadAllBytes("invoice.esj.json"));

string digest = Canonicalizer.SemanticDigest(invoice);
```

## Java

Die Zeilen stammen aus [`getting-started.md`](getting-started.md), [`java-api.md`](java-api.md),
[`b2c.md`](b2c.md) und dem README.

**Wie lese ich eine E-Rechnung in Java?**
```java
SemanticDocument fromXml = new StreamingReader().read(Files.readAllBytes(xmlFile)).document();
SemanticDocument fromPdf = PdfInvoiceImporter.importPdf(Files.readAllBytes(pdfFile)).document();
```

**Wie lese ich nach Namen statt nach Term-Nummer?**
```java
Invoice invoice = En16931.view(document);
LocalDate issueDate = invoice.issueDate();
String sellerName = invoice.seller().name();
BigDecimal amountDue = invoice.documentTotals().amountDueForPayment();
```

**Wie schreibe ich eine Rechnung in den Worten der Domäne?** Die Kette geht weiter mit
Verkäufer, Käufer, Zahlung und Positionen. `build()` leitet die Summen ab und prüft die Schichten
L2 und L3 sowie die fatalen Regeln.
```java
SemanticDocument document = Invoice.create(Profile.EN16931)
        .number("RE-2026-0211")
        .issued(LocalDate.of(2026, 5, 12))
        .currency(CurrencyCode.EUR)
```

**Wie ändere ich eine bestehende Rechnung?**
```java
InvoiceEditor amended = En16931.edit(document);
amended.invoiceLines().remove(0);
amended.buyerReference("KOST-4711");
```

**Wie leite ich Positionsbeträge, USt-Aufschlüsselung und Summen ab?**
```java
DerivationReport report = invoice.derive(Totals.STANDARD);
```

**Wie prüfe ich die Geschäftsregeln in Java?**
```java
RuleEngine engine = En16931Pack.engine(Registry.en16931());

List<RuleFinding> findings = engine.evaluate(document);
boolean rejected = findings.stream().anyMatch(RuleFinding::fatal);
```

**Wie führe ich die offiziellen Artefakte in Java aus?**
```java
SyntaxReport report = SyntaxValidator.validate(Files.readAllBytes(invoice));
```

**Wie schreibe ich UBL oder CII aus Java?**
```java
WriteResult cii = CiiWriter.writeWithReport(document, WriterOptions.defaults());
WriteResult ubl = UblWriter.writeWithReport(document, WriterOptions.defaults());
```

**Wie erzeuge ich das Hybrid-PDF aus Java?**
```java
byte[] pages = new PdfRenderer().render(invoice,
        RenderOptions.defaults().withLanguage(RenderLanguage.ENGLISH));
EmbedResult hybrid = FacturX.embedWithReport(pages, invoice,
        EmbedOptions.defaults().withProfile(FacturXProfile.EN_16931));
```

**Wie speichere ich aus Java: die kanonischen Bytes und die Digests?**
```java
byte[] canonical = Canonicalizer.canonicalBytes(document);
String semanticDigest = Canonicalizer.semanticDigest(document);
String documentDigest = Canonicalizer.documentDigest(document);
```

**Wie behalte ich die Bruttowerte, die ein Verbraucher gesehen hat?**
```java
Gross gross = Gross.on(invoice);
gross.line(0).displayedGrossUnitPrice("99.99");
gross.displayedGrossTotal("99.99");
```
