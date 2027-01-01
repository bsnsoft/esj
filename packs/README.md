# Validation packs

*Part of [EN16931 Semantic JSON](../README.md). [`../docs/validation.md`](../docs/validation.md)
says what `esj validate` does with a pack.*

This directory holds the official rules ESJ checks an invoice against, exactly as CEN, KoSIT and
FeRD published them. You do not choose one: ESJ reads in the invoice which rules it follows (BT-24)
and takes the pack for them. Ask a build what it carries:

```text
$ esj --list-packs
factur-x/1.10/2026-12-08
  Factur-X 1.10 / ZUGFeRD 2.6 validation pack, release 2026-12-08: the profiles BASIC and EXTENDED
  origin bundled
...
xrechnung/3.0.2/2026-10-12
  XRechnung 3.0.2 validation pack, release 2026-10-12: CEN 1.3.17 with the KoSIT configuration of 2026-08-31
  origin bundled
...
```

| You want to | Do |
|---|---|
| check by Peppol BIS, whose rules may not be passed on | `esj packs fetch peppol-bis-billing --into ~/esj-packs` ([Recipes](#recipes)) |
| judge by an older release | `esj validate --pack xrechnung/3.0.2/2026-08-31 invoice.xml` ([How a document selects a pack](#how-a-document-selects-a-pack)) |
| bring a newer release than your build | `esj validate --pack <directory> invoice.xml`, or add it here ([Adding a release](#adding-a-release)) |

## In depth

A **validation pack** is a directory of the official validation artefacts for one invoice
profile, in a form a machine can execute. It holds XML Schema modules and compiled Schematron
stylesheets, exactly as their publishers released them, and a manifest that says which file
applies to which document.

The syntax engine of `esj validate` runs these packs; it does not reimplement them. Their owners
maintain, version and correct the rules of EN 16931 and of a CIUS. A Java translation of an XPath
expression would be a second opinion with its own release cycle, and a wrong one on the day the
owner ships a fix. So the artefacts travel as data, and the engine is the only thing this project
writes.

Nothing under `packs/` is this project's work except the recipes under `recipes/`
([Recipes](#recipes)). Every other file keeps the licence it came with. [`SOURCES.md`](SOURCES.md)
records for each where it came from, its licence, its digest and the day it was fetched.

### Layout

```text
packs/
  README.md                       this file
  SOURCES.md                      provenance, licences and digests
  recipes/<name>.json             a recipe: how to make a pack that may not be redistributed
  <pack id>/<version>/<release>/  one pack
    pack.json                     the manifest
    cen/<version>/                the CEN/TC 434 EN 16931 Schematron, compiled to XSLT
    xrechnung-schematron/<v>/     the XRechnung Schematron, compiled to XSLT
    xsd/ubl-2.1/                  the UBL 2.1 schema modules Invoice and CreditNote import
    xsd/cii-d16b/                 the schema modules CrossIndustryInvoice imports
```

The pack `factur-x` holds two profiles instead, `basic/` and `extended/`, each with the schema
modules under `xsd/` and the compiled rules with their code list file under `schematron/`.

3 parts name a pack, and you need all 3 to say which rules ran: the profile (`xrechnung`), the
version of that profile (`3.0.2`) and the release date of the artefact bundle (`2026-08-31`).
Two releases of the same profile version differ, because a bugfix release adds, removes or
re-levels rules. The release date is therefore part of the identity, and every report shows it.

### The manifest

`pack.json` has 6 parts. `knownDefects` and `profileNames` are optional.

**`components`** is what the engine reads, one entry per artefact. An entry gives its `role`
(`xsd` or `schematron-xslt`), the `entry` file to load per document syntax, the files that belong
to it, its `license`, the licence or notice file beside it, the URL it was published at and the
archive it was taken from. `unmodified` is true for every file of a bundled pack, and false only
for a rule set a recipe compiled on the user's machine.

**`levels`** is what each profile says about the rules of those artefacts. An artefact flags
each of its rules, and that flag is what it says about the rule in general. A core invoice usage
specification may say something else about a rule for documents of its own profile, and it is
the body entitled to say it. There is one entry per profile: the syntax and profile it applies
to, and a level of `fatal`, `warning` or `information` per rule identifier. A finding then carries
both: the flag the artefact set, and the level the profile gives it, on which ESJ makes the
verdict. `SOURCES.md` records where each table was published. A pack whose profiles level nothing
has no `levels` member, and every flag then stands as the artefact set it. The tables of the pack
`factur-x` are derived instead: they name the rules of the native rule pack that the rule set of
the profile does not carry, at the level `information`.

**`baseProfiles`** lists the specification identifiers that name no core invoice usage
specification: `urn:cen.eu:en16931:2017` for the pack below. A rule set left out for the profile
can mean two different facts. A document that names EN 16931 and no CIUS leaves the CIUS rule
sets unused and has been checked completely. A document that names a specification this pack
carries no rules for leaves them unused and has been checked less thoroughly than it asked to be.
The components cannot tell the two apart, because the same rule sets are skipped in both cases.
So the manifest says which identifiers are the first case, and only the second leaves the
engine's verdict `INDETERMINATE`. A pack without the member treats every skipped rule set as a gap.

**`knownDefects`** names rules of a published artefact that are wrong for some documents, as
reported to their publisher. An entry gives the `component` (a rule set of the pack), the `rule`
identifier, an XPath `condition`, the `issue` (an `https` URL) and a `note` of one sentence. The
condition is evaluated at the node of each finding of that rule, with the namespace-agnostic
`*:` form of the artefacts. Where it holds, the fatal finding is levelled to a warning and keeps
the artefact's flag; every other finding of the same rule keeps its level. So an invoice with a
Greek VAT identifier `EL…` passes the 1.3.17 release of BR-CO-09, and a `QQ…` identifier beside
it still fails. The report says at the finding that the published rule is wrong here, with the
link, and that a validator that runs the rule unchanged refuses the invoice. `--as-published`
(`SyntaxOptions.withAsPublished(true)`) gives the artefact's verdict unchanged. A pack without the
member levels nothing, and a reader that does not know the member ignores it. A test in
`esj-syntax` keeps a document for every entry and fails when the artefact no longer reports it:
an entry that matters no more is removed.

| Pack | Rule set | Rule | Issue |
|---|---|---|---|
| `xrechnung/3.0.2/2026-10-12` | `en16931-ubl-schematron`, `en16931-cii-schematron` | `BR-CO-09` refuses the prefix `EL` | [#532](https://github.com/ConnectingEurope/eInvoicing-EN16931/issues/532) |
| `xrechnung/3.0.2/2026-10-12` | `en16931-cii-schematron` | `BR-IP-05`, `BR-IP-06`, `BR-IP-07` refuse IGIC at 0 % | [#533](https://github.com/ConnectingEurope/eInvoicing-EN16931/issues/533) |
| `xrechnung/3.0.2/2026-08-31` | `en16931-cii-schematron` | `BR-AF-05`, `BR-AF-06`, `BR-AF-07` refuse IGIC at 0 % | [#533](https://github.com/ConnectingEurope/eInvoicing-EN16931/issues/533) |

The UBL rule sets of both releases accept IGIC at 0 %, and the rule sets of `factur-x` accept
both cases. Issue 540 (UBL `BR-CO-09` over a `PartyTaxScheme` without `CompanyID`) is no entry:
the schema rule `UBL-SR-53` refuses the same document.

**`profileNames`** maps a specification identifier to a name for a person, such as
`XRechnung 3.0`. The reports print it beside the rules of the profile. A profile without a name is
printed by its identifier.

**`files`** is the inventory: every file of the pack except `pack.json` itself, with its SHA-256.
It makes the pack reviewable. A test in `esj-syntax` recomputes every digest over the bytes as
they are packaged. It fails if one differs, if a listed file is missing, or if a file is present
that the inventory does not list. A pack cannot drift quietly, and nobody can slip a file in.

### How a document selects a pack

2 facts decide, and ESJ reads both from the document itself:

1. the **syntax** — `ubl-invoice`, `ubl-creditnote` or `cii`, from the root element;
2. the **profile** — the customization identifier in BT-24 (Specification identifier).

A component applies when the document's syntax is in its `appliesTo.syntax` and the profile
matches one of the patterns in `appliesTo.profile`. A pattern is an exact identifier, or an
identifier followed by `*`, which matches any suffix. `*` alone matches every profile. The schema
components carry it, because an XML Schema does not depend on the profile. Those of the pack
`factur-x` do depend on it, and name their profile.

Several bundled packs may match one document. A pack that names the identifier in full then comes
before one that matches it with a pattern. The identifiers of BASIC and EXTENDED begin with
`urn:cen.eu:en16931:2017`, so the EN 16931 components match them too, and the pack `factur-x`
judges them. A profile of a pack that is not the one of the document is left out without a note.

So ESJ checks a UBL invoice that names the XRechnung 3.0 CIUS against the UBL 2.1 schema, the
EN 16931 UBL Schematron and the XRechnung UBL Schematron. It checks a CII document that names no
CIUS against the CII schema and the EN 16931 CII Schematron alone.

A rule set may read another file while it runs. The two of the pack `factur-x` read their code
lists that way. The engine hands out only files of the component; every other reference stops the
rule set, and the report says so.

ESJ chooses a level table the same way: the first one of the manifest that names the syntax and
matches the profile applies. A document whose profile matches none of them is judged on the
flags of the artefacts alone.

`esj --list-packs` prints what a build carries, component by component, with the licence of
each. `esj validate --pack <directory|id>` overrides the choice. Pass a directory holding a
`pack.json` to bring a release newer than the build to the engine, or pass the identity of a
pack. `--packs <directory>` and the environment variable `ESJ_PACKS` add **pack directories**,
laid out as this one is, `<id>/<version>/<release>/pack.json`. Their packs join the bundled ones
and are chosen the same way. ESJ refuses a pack there with the identity of a bundled one. It also
refuses a document whose profile a pack there and another pack both recognize; `--pack` chooses.
Nothing is ever fetched at run time. A pack directory holds files the tool will execute, so where
it came from is your business.

### Adding a release

A release is **never** overwritten. A new bundle is a new directory beside the old one, and the
old digests stay valid for every report that ever named them. To add one:

1. Build the directory from the upstream archives, with every file copied byte for byte.
2. Write `pack.json`, including the level tables and the inventory.
3. Add the rows to `SOURCES.md` and the entries to `NOTICE` at the root of the repository.
4. Name the directory in the index the engine finds its packs by,
   `esj-syntax/src/main/resources/de/bsnsoft/esj/syntax/bundled-packs.json`. A class path inside a
   jar is not a directory that can be listed, so the packs are named, not discovered.
5. Run `mvn -B -q verify`. It checks the digests, the inventory, and that the index and the
   packaged packs are the same list.

A release may take its parts from upstream releases of different days, and then its title says
so. `xrechnung/3.0.2/2026-10-12` is release 1.3.17 of the EN 16931 Schematron, published on that
day. It comes with the XRechnung Schematron, the schema modules and the level tables of the KoSIT
configuration of 2026-08-31, which no configuration release has replaced yet. `SOURCES.md` lists
both archives. Where several releases of one pack are bundled, ESJ judges a document by the
newest, and `--pack <id/version/release>` names another.

### Recipes

Some artefacts may be used and not redistributed: the Peppol BIS Billing 3.0 validation
artefacts, as OpenPeppol publishes them, carry no open-source licence. They are not in this
directory. A **recipe** takes their place: this project's own file, packaged into the jar like a
pack and named in `esj-syntax/src/main/resources/de/bsnsoft/esj/syntax/bundled-recipes.json`.
`esj packs fetch <recipe> --into <directory>` follows it on the machine that runs it.

[`recipes/`](recipes/) holds 4 of them, for the releases 3.1.0, 3.0.22, 3.0.21 and 3.0.20. Each
names:

- the identity of the pack it makes, as in `peppol-bis-billing/3.0/3.0.22`;
- the release it takes the files from: the repository, the tag where the publisher tagged the
  release and the commit the tag named when the recipe was written. For a release without a tag
  (3.0.21, when its recipe was written) it names the commit alone and the branch it was found on;
- `mandatoryFrom`, the day the publisher makes the release mandatory, where it states one. ESJ
  prints that day and decides nothing by it: no part of ESJ reads today's date to choose a pack;
- the base URL the files are fetched below: below the commit or the tag, never below a branch,
  which moves. A recipe whose base is below neither is refused. A new recipe takes the commit, as
  3.1.0 and 3.0.22 do, because a publisher can move a tag;
- each Schematron file, with its size, its SHA-256, the syntaxes and profiles its rule set
  applies to, its licence and the directory of the pack it goes into;
- the components it copies out of a bundled pack, so that the pack is complete: the UBL 2.1 and
  CII D16B schema modules of `xrechnung/3.0.2/2026-08-31`, whose notices permit it;
- `baseProfiles`, as a manifest has them.

The fetch refuses by name a file whose bytes are not the ones pinned, and writes nothing. A
release its publisher changed after the recipe was written therefore needs a new recipe, not a
new fetch. The fetch compiles the Schematron files to XSLT in process with the ISO Schematron
XSLT 2 skeleton of `esj-syntax/src/main/resources/de/bsnsoft/esj/syntax/schematron/`, which is
MIT-licensed; its `README.md` records its origin and digests. A schema that includes a file the
recipe does not name is refused.

The identifier of the pack, as in `esj packs fetch peppol-bis-billing`, names one recipe, and
`defaults` in the index says which: the release in force when the build was made, today
`peppol-bis-billing-3.0.22`. It is stated and not derived, so a recipe for a release that is
published and not yet mandatory joins the index without moving anybody to it. Fetching by the
identifier names the later releases the build carries. A recipe's own name names its release. A
recipe for a newer release is a new file and a new line in the index, and the older recipe stays.

A fetched pack is a pack like any other and is read by the same code:

```text
<directory>/peppol-bis-billing/3.0/3.0.22/
  pack.json                  the manifest this module reads, written by the fetch
  NOTICE                     what the files are, where each came from, under which terms
  cen/1.3.16/                the EN 16931 Schematron the release ships, and its compiled form
  peppol/3.0.22/             the Peppol Schematron for UBL and for CII, and its compiled form
  xsd/ubl-2.1/, xsd/cii-d16b/  copied from the bundled pack, with their notices
```

Its manifest has 2 members a bundled one has not. `note` is one line on the terms of the files,
which `esj --list-packs` prints. `recipe` names the recipe, the repository, the tag or branch as
the recipe has it, the commit and what compiled the rule sets. A compiled rule set is a component
with `unmodified` false and the source it was compiled from listed beside it. The fetched source
is in `files` too, so you can review the pack on the machine that holds it. `retrieved` is the day
of the fetch. Everything else is a function of the recipe, the skeleton and the Schematron
processor, so a second fetch writes the same files and leaves the pack alone.

### Size

A pack is a few megabytes. Each of the 2 releases of `xrechnung` here is 2.7 MiB over 28 files,
most of it the 2 compiled CEN stylesheets; `factur-x` is 2.9 MiB over 15. Only supported releases stay in the tree. A release that stops being
supported is removed in a release of this project, not kept forever. The history still has it,
and a report that names it still names something you can reconstruct from the digests in
`SOURCES.md`.

2 things keep the directory from growing without bound. Only what the engine *executes* is here:
no Schematron sources, no scenario configuration, no documentation, no example instances, and no
validator engine. And the schema sets are the transitive import closure of the document schemas,
computed, not guessed. A schema library arrives with the files reachable from `Invoice`,
`CreditNote` and `CrossIndustryInvoice`, and no others.
