# Display names of codes

The letter layout of `esj-render` writes these names where a document carries a code, in the
two languages the renderer knows. They are data of this repository, so nothing here comes from
the locale data of the runtime, and a rendering is the same bytes on every machine.

| File | Codes | English names | German names |
|---|---|---|---|
| `invoice-type.json` | UNTDID 1001 (BT-3) | the dated snapshot `rules/en16931/1.3.17/codelists/untdid-1001/2026-10-18.json`, except 380, which reads *Invoice* because it is the title of a page | written for this project |
| `vat-point.json` | UNTDID 2005 (BT-8) | written for this project: the code list names a date qualifier, and the letter names the event the VAT falls due with | written for this project |
| `unit.json` | UN/ECE Rec 20 with the Rec 21 extension (BT-130, BT-150) | the snapshots `unece-rec20/2026-10-18.json` and `unece-rec21/2026-10-18.json`, with a name for more than one under `enPlural`, except XPP, which reads *Packaging piece* because Rec 21 calls it *Piece* and that is what Rec 20 calls H87 | written for this project, with `dePlural` beside it |
| `payment-means.json` | UNTDID 4461 (BT-81) | the snapshot `untdid-4461/2026-10-18.json` | written for this project |
| `vat-category.json` | UNTDID 5305 (BT-95, BT-102, BT-118, BT-151) | the snapshot `untdid-5305/2026-10-18.json` | written for this project |
| `country.json` | ISO 3166-1 alpha-2 (BT-40, BT-55, BT-69, BT-80, BT-159) | the Unicode CLDR | the Unicode CLDR |

A code no file names is printed as the code.

Beside a quantity, the letter writes a unit with the name for more than one where the quantity
is not one. It leaves out the qualifier a code list puts behind a name to tell it from another
one: `30 minutes`, not `30 minute [unit of time]`. Where the letter lists its codes under *Further
details*, it carries the name of the table word for word. No two codes of one table read alike in
one language, in either number and for the units with and without the qualifier;
`DisplayNamesTest` checks that as well.

`CountryNames`, a test-scope class of this module, generated `country.json` once out of the
locale data of the Java runtime its header records, and the file is checked in. To write it
again, run that class with this directory as its argument, on the runtime whose names the
project wants to carry. `CountryNamesTest` regenerates and compares on that runtime, and only
reads the file on any other. The Unicode terms and the attribution are in the `NOTICE` of this
repository and in `docs/sources.md`.

`DisplayNamesTest` compares the English names against the snapshots above, code for code, so a
name printed here as a fact is the fact the snapshot carries.
