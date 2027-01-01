# Branded render templates

*Part of [EN16931 Semantic JSON](../README.md).*

**Your invoices in the PDF on your own paper**: your letterhead under them, your logo, colours,
fonts and margins. You write that once into a small JSON file, the template, and every invoice
comes out the same way.

```shell
esj render invoice.xml --template letter.json --out invoice.pdf
```

This is `examples/templates/letter.json`, the template the README renders. It puts the letter on
a letterhead PDF of two pages, the first for page one and the second for the rest:

```json
{
  "template": "esj-render-template/0.1",
  "name": "Business letter on the example letterhead",
  "layout": "letter",
  "mark": "framed",
  "letterhead": {
    "first":     { "file": "letterhead.pdf", "page": 1 },
    "following": { "file": "letterhead.pdf", "page": 2 }
  },
  "logo": { "file": "mark.png", "x": 501, "y": 49, "width": 66, "height": 19.8,
            "pages": "first" },
  "colors": {
    "heading": "#123a63",
    "tableHeaderText": "#123a63"
  },
  "letter": {
    "addressWindow": "din5008-b",
    "information": "line",
    "foldMarks": true,
    "holeMark": true,
    "sellerDetails": "footer",
    "paymentCode": true,
    "furtherDetails": "none",
    "codes": "hidden"
  }
}
```

The files it names lie beside it. What people do with a template:

| You want | Write |
|---|---|
| your letterhead under every page | `letterhead` ([below](#the-letterhead)) |
| your logo at a place of your choosing | `logo` ([below](#the-file)) |
| the text clear of what your paper prints at its edges | `margins` ([below](#the-file)) |
| prices in € instead of EUR | `"currency": "symbol"` ([below](#the-file)) |
| other words over the columns of the lines | `lineColumns` ([below](#the-columns-of-the-invoice-lines)) |
| gross prices for a consumer | `extensionTerms` ([below](#a-letter-to-a-consumer)) |

In Java:

```java
RenderTemplate template = RenderTemplate.read(templateFile);
byte[] pdf = new PdfRenderer().render(document, RenderOptions.defaults().withTemplate(template));
```

A template is a JSON file and the files it names beside it. It decides what the page looks
like and which of the two layouts draws it. It never decides the order of the blocks, and the only
thing it decides about the content is whether a letter closes with
[everything it leaves out](letter-layout.md#what-the-letter-leaves-out). The figures of EN 16931-1
stay the net ones ([`rendering.md`](rendering.md)). On the command line, use
`esj render --template` ([`cli.md`](cli.md#render)).

## The file

`schema/render-template.schema.json` gives its shape; the examples are under
[`examples/templates/`](../examples/templates/README.md).

| Member | What it does |
|---|---|
| `template` | `"esj-render-template/0.1"`, the marker this version reads |
| `name` | what the template calls itself; it appears nowhere in the PDF |
| `layout` | `"generic"` or `"letter"`, the page layout ([`letter-layout.md`](letter-layout.md)). Default `letter`; a layout the caller names wins |
| `mark` | `"framed"` (default), `"plain"` or `"none"`: how the first page of a hybrid invoice says that the file carries the invoice, in both layouts ([`letter-layout.md`](letter-layout.md#the-mark-of-a-hybrid-invoice)). A rendering without an embedded invoice never carries it |
| `letter` | what the letter layout leaves to the sender, [below](#the-letter); the generic layout ignores it |
| `letterhead.first`, `letterhead.following` | `{"file": …, "page": n}`: one page of a PDF, or a PNG or JPEG stretched over the page. Only `first` given: the same sheet on every page |
| `logo` | `{"file": …, "x": …, "y": …, "width": …, "height": …, "pages": "first"⎮"all"}`, in points, `x` from the left edge and `y` below the top edge |
| `colors` | `text`, `muted`, `rule`, `heading`, `tableHeaderFill`, `tableHeaderText`, each `#rrggbb` in sRGB; one left out keeps the grey of a rendering without a template |
| `fonts` | `{"regular": …, "bold": …}`, TrueType; both weights or neither |
| `margins.first`, `margins.following` | `top`, `bottom`, `left`, `right` in points, put over the margins of the layout; `bottom` is at least 25, which is what holds the page footer |
| `currency` | `"code"` (default) or `"symbol"`: *3,965.00 EUR* or *3,965.00 €*, in the amounts and in the headers of the layout. Only the euro and the pound sterling have a symbol that names no other currency, and any other keeps its code, as does one whose symbol a font of the template lacks. The embedded invoice always carries the code |
| `lineColumns` | what the columns of the invoice lines are called, and how wide they are ([below](#the-columns-of-the-invoice-lines)) |
| `extensionTerms` | the places the layout gives to terms of a model extension |

Measurements are PostScript points, 1/72 inch: A4 is 595 × 842.

**A reference is a file beside the template.** The renderer refuses a name that is absolute,
that leaves the template's directory or that is not a plain relative path, and does not follow
it. It also refuses a name that reaches a file outside that directory through a symbolic link,
and anything that is not a regular file. It refuses a file by its size before reading it, past
32 MiB, and an image by the size its header states before decoding it, past 36 million pixels
(a page at 600 dots per inch). A template is the renderer's own configuration, and these bounds
do not make it anything else. They turn a link that points elsewhere, or a scan at the wrong
resolution, into an error that names the file. If you keep templates elsewhere, use
`RenderTemplate.of(byte[], Files)`; the bound on an image holds for what it answers too.

**The left and the right margin are the same on both page kinds.** A table lays its columns out
once and keeps them across every page it runs onto. The renderer refuses a template that writes
two different ones and says why. In the letter layout they hold for every block but the address
field ([`letter-layout.md`](letter-layout.md#geometry)). So if your letterhead prints along an
edge, `right` or `left` alone keeps the text clear of it.

**The page footer sits inside the bottom margin, 22 points below its top**, not at a fixed
distance from the edge of the paper. Its descenders reach 3 points further, so the renderer
refuses a `bottom` under 25 points. That is how a letterhead hands over its printed foot: for
one *h* points tall, write `margins.*.bottom` = *h* + 22 + air, the air covering those 3 points
and a little more. A printed foot of 20 mm (57 points) with 12 points of air asks for 91. Where
the letter layout writes the seller's details in the foot of the first page, they stand above
the page footer, and the whole band is above the `bottom` the template wrote. From the edge of
the paper upwards, the order is: the printed foot, the page footer, the details, the text.
Where a page cannot give that band, the details stand behind the payment block instead
([`letter-layout.md`](letter-layout.md#geometry)).

## The letter

The letter layout is the default, and `"layout": "letter"` names it explicitly. `"letter"` holds
what that layout leaves to the sender:

- the address field, and the fold and punch marks;
- whether the head data stands in the reference line (the default) or in the block beside the
  address field, and how far down the printed head of the letterhead reaches;
- whether the seller's details stand along the foot, and whether the payment block carries the
  EPC QR code of a credit transfer;
- whether the codes stand beside their names (`codes`), and whether the letter closes with every
  value it has no place for (`furtherDetails`).

[`letter-layout.md`](letter-layout.md#what-the-template-decides) is the reference;
`examples/templates/letter.json` is the example.

## The letterhead

The renderer imports a letterhead PDF **as a form object with its own resources** (its fonts, its
images, its colour spaces) once per rendering, and every page references that one object. So a
100-page invoice on a letterhead is the size of a 1-page invoice on it. A letterhead of another
paper is scaled onto the page. The margins keep the text out of the printed matter. The compact head
of a following page stands under `margins.following.top`, and the text of that page under the head,
so a second sheet printed across its own head needs that one distance and nothing else. The example
letterhead of this repository shows what that asks for. It keeps to the head of the sheet (a name, a
hairline, a mark) and puts nothing behind the text and nothing at the foot, where the letter layout
writes the sender's own details.

A rendering stays PDF/A-3b, and **what the letterhead brought is part of that file**. A letterhead
whose fonts are not embedded, or whose colours are device-dependent without an output intent, makes
a rendering fail a check that the same layout passes without it. `esj render` does not validate the
letterhead. Check a template of your own against veraPDF once, as the build checks the examples of
this repository every time. Every file a template renders embeds the fonts it brings, so their
licence has to permit that. The vendored faces are Liberation Sans under the SIL Open Font License;
SIL OFL and Apache-2.0 faces are the safe ones.

## The columns of the invoice lines

The layout decides which columns the table of invoice lines has, in what order and with what
figures. You decide what they are called and how wide they are:

```json
"lineColumns": {
  "item":      { "width": 5 },
  "netAmount": { "label": { "en": "net", "de": "netto" }, "width": 1.2 }
}
```

The columns are `line`, `item`, `quantity`, `unitPrice`, `vat` and `netAmount`.

- **A label is written as it stands.** The layout writes *Net amount (EUR)*, with the currency
  behind its own word. Behind yours it writes nothing. The totals carry the currency in any case.
- **A language you leave out keeps the word of the layout.**
- **A width is a proportion, not a measurement**, above 0 and at most 100. The letter gives `line`
  0.8, `item` 4.2, `quantity` 1.1, `unitPrice` 1.7, `vat` 1.0 and `netAmount` 1.4; the generic
  layout has 1.2 and 3.5 for the first two. A column still gets the width its header and its cells
  need, up to an equal share of the table, where another one has it to spare.

A header that wraps is usually too long for its column. Shorten the label before you change a
width.

## Terms of a model extension

EN 16931 invoices are net invoices. A model extension records the gross figures a consumer was
shown, not a core business term. A template says which of those terms it has a place for:

```json
"extensionTerms": [
  { "term": "BT-B2C-001", "position": "line.unitPrice", "type": "UnitPriceAmount",
    "label": { "en": "Gross unit price", "de": "Einzelpreis brutto" } },
  { "term": "BT-B2C-010", "position": "totals", "type": "Amount",
    "label": { "en": "Gross total", "de": "Bruttogesamtbetrag" } }
]
```

| `position` | Where the value goes |
|---|---|
| `line.unitPrice` | a column beside the net unit price of an invoice line |
| `line.vat` | a column beside the VAT category and rate of a line |
| `line.amount` | a column beside the net amount of a line |
| `totals` | a row among the totals of the document |

- **Only an extension term may be placed.** A business term of EN 16931-1 has a place in the
  layout already, and a template that moved one would be a template deciding what the standard
  means.
- **A place is filled only where the document fills it.** A column appears when an invoice line
  carries the term, the row when the document does, so one template renders both kinds.
- **Every placed figure is marked**, unless you say otherwise ([below](#a-letter-to-a-consumer)),
  as a figure that was displayed, in the column header or the row label. One line under the block
  says what that means: figures out of a model extension, beside the net amounts, the VAT breakdown
  and the totals of the standard.
- **`label` and `type` travel with the template**, so a build whose registry has never heard of
  the extension still shows the figure under a name and writes it down as an amount. Where the
  registry knows the term, the registry decides the type. The terms
  `examples/templates/gross.json` places are those of the B2C extension ([b2c.md](b2c.md)),
  which `esj render --extension b2c` loads.
- BT-114 is the invoice rounding amount of EN 16931-1 in a branded rendering as in an unbranded
  one. Nothing of the template writes into a core term, and nothing derives a gross figure the
  document does not carry.

### A letter to a consumer

A consumer agreed on 99.99 and does not look for a net price of 84.03. Three members of a placement
make the table read that way:

| Member | What it does |
|---|---|
| `"marked": false` | the label is the whole header, without *(displayed, EUR)*, and the line under the block is left out where no figure in it is marked. The label then has to say that the figure is a gross one, so a template without one is refused, and in a language the label leaves out the mark stays |
| `"replaces": true` | the figure takes the column of the net unit price BT-146. Only at `line.unitPrice` |
| `"width"` | how wide the column is, as in `lineColumns`. Without it, as wide as the layout makes the column beside it |

[`examples/templates/gross-letter.json`](../examples/templates/gross-letter.json) uses all three.
Its German header reads *Nr., Bezeichnung, Menge, Preis brutto (€), USt., USt. (€), netto (€),
brutto (€)*, on one line, and with `"currency": "symbol"` the totals say € as well.

`replaces` takes effect only where every invoice line carries the term and is priced per unit. In
any other document the net unit price keeps its column, so one template serves consumers and
businesses and no line loses its price. A price per 100 pieces is such a case: the base quantity
BT-149 belongs to the net price, and no term says that the displayed one is for the same quantity.

The net amount of a line, the VAT breakdown and the totals of the standard stay on the
page. What is not there is reported: `esj render` names BT-146 among the values that are not on the
pages, `notPrinted()` gives the reason `REPLACED`, and `"furtherDetails": "all"` hangs the price
under its line. The generic layout always does. The embedded invoice carries BT-146 either way.

## Determinism

The same document, options and template give the same bytes: no clock, no locale, no iteration
order, a letterhead imported once, and a template read twice that is the same template. The
build checks `examples/templates/` against the code that draws it every time.

## What a template cannot do

Move a section or a column, compute a figure, or change what the rendering says. It hides a value
in one case, the net unit price a displayed one replaces, and the rendering reports it. It gives a
name of its own to a column of the invoice lines and to nothing else of the standard. The rest
belongs to the layout, and the layout is one.
