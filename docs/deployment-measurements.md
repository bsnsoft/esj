# What one `esj` process costs

*Part of [EN16931 Semantic JSON](../README.md).*

One ordinary invoice costs the native executable about a tenth of a second and 110 MiB, so one
process per invoice is affordable. A heap ceiling of 512 MiB is enough for invoices of ordinary
size; 80 MB of XML takes the default reader two to four seconds.

| `validate` of a 7 kB UBL invoice | Wall clock | Resident set |
|---|---|---|
| native executable | 0.12 s | 110 MiB |
| runtime image as shipped | 0.50 s | 203 MiB |
| the jar on a JDK 25 | 1.41 s | 296 MiB |

The conclusions are under [What the numbers say](#what-the-numbers-say), the table above under
[Start-up](#start-up). Everything in between is the measurement behind them.

You get what one process costs in wall clock and resident memory, at which heap ceiling it stops
working, and where the cost comes from. These are the numbers behind the process boundary of
[`deployment.md`](deployment.md#batch-mode-is-not-isolation), and behind the start-up cost a
long-lived process avoids. [`validation-measurements.md`](validation-measurements.md) gives what
the check itself costs once a process is running. Everything below was measured on one machine,
once, with the commands printed next to the tables. Nothing here is a conformance statement: limits
are policy (`SPEC.md`, sections 3.1 and 12.2).

## The machine and the method

| Property | This machine |
|---|---|
| CPU | Apple M5, 10 cores |
| Memory | 32 GiB |
| Operating system | macOS 26 |
| Java | OpenJDK 21.0.10 (Corretto), 64-bit server VM |
| Date | 2026-09-19 |

One cell is one process, started as a caller would start it:

```text
java -Xmx<ceiling> -XX:+ExitOnOutOfMemoryError -jar esj.jar <command> --limits large <file>
```

Every cell is a **file argument** unless its row says *standard input*. The two differ at the front
door, and *The front door* below measures both. The wall clock covers the whole process, JVM
start-up and the compilation of the XSLT included. The peak resident set is what `/usr/bin/time -l`
reports: the whole process, not the Java heap. That is why every figure is well above the `-Xmx` it
ran with. **The machine was shared** with other builds while these ran, at a one-minute load
average between 3 and 7 for the large cells. Every cell that finished ran three times, never in
parallel. The tables give the **minimum** wall clock and the **median** peak resident set.

### The budget

`over 30 s` means the cell was killed after **30 seconds**. Its peak resident set is still
reported, as a lower bound on finishing. Four such cells were waited out once: `convert` and
`validate` of 50 MB of UBL at `-Xmx512m` and `-Xmx1g`, **6.4 to 8.1 minutes**. The two completed
convert cells at `-Xmx1g` give the growth. 4.2 MB takes 3.85 s and 52.4 MB 381.9 s: a factor of
12.5 in the document against 99 in the wall clock, an exponent of about 1.8. Along that curve,
80 MB costs on the order of **15 minutes** and 150 MB **45 minutes**, estimates from two points.

## The inputs

`conformance/scale/generate.py` generates the large instances; they are not checked in
(`conformance/scale/README.md`). The generated rows name the argument it was given. The source is
`01.01a-INVOICE_ubl.xml` or `01.01a-INVOICE_uncefact.xml` from
`conformance/kosit/business-cases/standard/`. A line of that source is about 1.5 kB of UBL and
2.6 kB of CII, so file size and line count differ: 80 MB of UBL is 56 000 lines. A row marked
*dense* replicates the smallest invoice line EN 16931 admits, 472 bytes of UBL and 952 bytes of
CII. So 80 MB of dense UBL is 177 716 lines. The corpus instance is the odd one out. Two embedded
attachments, not lines, make it the largest file of the corpus.

| Name in the tables | Input | Syntax | Bytes | Invoice lines | Members of `values` |
|---|---|---|---|---|---|
| corpus | `conformance/kosit/business-cases/standard/03.07a-INVOICE_uncefact.xml` | CII | 435 096 | 2 | 222 |
| 4 MiB | generated, `--target-bytes 4M` | UBL | 4 195 333 | 2 792 | 41 921 |
| 50 MB | generated, `--target-bytes 50M` | UBL | 52 429 980 | 34 927 | 523 946 |
| 50 MB | generated, `--target-bytes 50M` | CII | 52 431 303 | 20 895 | 313 466 |
| 80 MB | generated, `--target-bytes 80M` | UBL | 83 886 439 | 55 884 | 838 301 |
| 80 MB | generated, `--target-bytes 80M` | CII | 83 886 638 | 33 432 | 501 521 |
| 150 MB | generated, `--target-bytes 150M` | UBL | 157 286 840 | 104 785 | not produced |
| 300k lines | generated, `--lines 300000` | UBL | 450 304 555 | 300 000 | not produced |
| 80 MB dense | generated, `--dense --target-bytes 80M` | UBL | 83 886 493 | 177 716 | 1 421 769 |
| 80 MB dense | generated, `--dense --target-bytes 80M` | CII | 83 886 454 | 88 110 | 704 921 |
| 600 MiB ESJ | written by the line below | ESJ | 629 145 611 | — | never parsed |

The last one is not an invoice. It is the only input past the **document** bound, not the XML input
bound. Such a document is refused on its size before anything reads it. So a file of the right size
with a plausible first byte measures that row and nothing else:

```text
{ printf '{"values":{'; dd if=/dev/zero bs=1048576 count=600 2>/dev/null | tr '\0' 'A'; } \
    > 600mib.esj.json
```

"Not produced" means the conversion that would have written the ESJ document is itself a cell that
did not finish. That holds for the 150 MB and 300 000-line rows: the XSLT path did not finish them,
and the streaming reader was not run against them. `canonicalize` and `get` read an ESJ document,
so they are measured only where one exists.

## Small documents

`convert --to esj` and `validate` read the XML. `canonicalize` and `get /BT-1` read the ESJ the
conversion wrote. Each cell is *wall clock in seconds / peak resident set in MiB*.

**corpus — the largest instance of the conformance corpus, 435 kB of CII:**

| Command | `-Xmx256m` | `-Xmx512m` | `-Xmx1g` |
|---|---|---|---|
| `convert --to esj` | 0.46 / 190 | 0.46 / 192 | 0.46 / 190 |
| `validate` | 0.48 / 191 | 0.48 / 192 | 0.48 / 190 |
| `canonicalize` | 0.15 / 75 | 0.16 / 76 | 0.16 / 76 |
| `get /BT-1` | 0.18 / 73 | 0.14 / 74 | 0.14 / 73 |

**4 MiB of UBL — just past the 4 MiB input bound of the default profile:**

| Command | `-Xmx256m` | `-Xmx512m` | `-Xmx1g` |
|---|---|---|---|
| `convert --to esj` | 3.52 / 364 | 3.44 / 527 | 3.85 / 529 |
| `validate` | 3.66 / 364 | 3.70 / 524 | 3.68 / 524 |
| `canonicalize` | 0.26 / 217 | 0.26 / 241 | 0.26 / 233 |
| `get /BT-1` | 0.24 / 222 | 0.24 / 224 | 0.24 / 224 |

The heap ceiling changes nothing here except how lazily the collector works.

## Large documents

Every cell ran with `--limits large` and through the XSLT path. That was the only reader when these
were taken; today it is `--importer xslt`. The streaming reader is measured further down.
`over 30 s` is the budget described above, with the resident set the run had reached when it was
killed. Two exit codes appear:

- **exit 3** is not one of the tool's codes. The JVM leaves with it under
  `-XX:+ExitOnOutOfMemoryError`, within a second or two, once the XSLT processor building its tree
  reaches the ceiling. The exit-code tables list it so that nobody reads it as a verdict. The
  tool's own reserved code for a constrained conversion is 8.
- **exit 7** is the tool's: a bound of this run was met and no verdict was reached.

**50 MB of UBL — 34 927 lines, 523 946 values:**

| Command | `-Xmx256m` | `-Xmx512m` | `-Xmx1g` |
|---|---|---|---|
| `convert --to esj` | exit 3, out of heap after 0.9 s / 388 | **483.0** / 704 | **381.9** / 1110 |
| `validate` | exit 3, out of heap after 0.8 s / 383 | **418.5** / 692 | **415.3** / 1126 |
| `canonicalize` | exit 3, out of heap after 1.3 s / 362 | 1.08 / 619 | 1.10 / 629 |
| `get /BT-1` | exit 3, out of heap after 1.4 s / 359 | 0.99 / 529 | 0.98 / 544 |

The four cells in bold were waited out: **six to eight minutes for one invoice**.

**50 MB of CII — 20 895 lines, 313 466 values:**

| Command | `-Xmx256m` | `-Xmx512m` | `-Xmx1g` |
|---|---|---|---|
| `convert --to esj` | over 30 s / 405 | over 30 s / 644 | over 30 s / 781 |
| `validate` | over 30 s / 402 | over 30 s / 653 | over 30 s / 760 |
| `canonicalize` | 0.80 / 368 | 0.70 / 442 | 0.69 / 442 |
| `get /BT-1` | 0.67 / 345 | 0.65 / 375 | 0.65 / 377 |

The ESJ of this instance is 16 MB and 313 466 values and reads in 256 MiB. The UBL instance above
is 27 MB and 523 946 values and does not. Values, not bytes, bound the ESJ side.

**80 MB and above:**

| Input | Heap | `convert --to esj` | `validate` |
|---|---|---|---|
| 80 MB UBL | `-Xmx256m` | exit 3, out of heap after 0.9 s / 390 | exit 3, out of heap after 0.9 s / 386 |
| 80 MB UBL | `-Xmx512m` | over 30 s / 674 | over 30 s / 674 |
| 80 MB UBL | `-Xmx1g` | over 30 s / 766 | over 30 s / 819 |
| 80 MB CII | `-Xmx1g` | over 30 s / 724 | over 30 s / 731 |
| 150 MB UBL | `-Xmx1g` | over 30 s / 1195 | over 30 s / 1187 |
| 300k lines UBL (450 MB) | any | exit 7 after 0.10 s / 65 | exit 7 after 0.10 s / 64 |

The last row is the front door. 450 MB is past the 256 MiB input bound of the large profile. As a
file argument it is refused at any ceiling in a tenth of a second at 65 MiB, before anything is
parsed. The exit code means *a limit of this run, not a defect of your document*. *The front door*
below measures the same bytes on the standard input: same answer, different cost.

### Where the time goes at 80 MB

A stack sample 20 seconds into the 80 MB UBL convert at `-Xmx1g` found the process inside a filter
expression of the mapping stylesheet: 19.9 s of CPU in 20.2 of wall clock. The time goes to compute
in the transformation, not to collection, input or the ESJ writer. `-Xmx4g` produced the ESJ
documents the other rows read. There, 50 MB of UBL takes 368.7 s and 1725 MiB, 50 MB of CII 155.1 s
and 1059 MiB.

## The heap a profile's bounds imply

A bound promises that an input of that size is read, not refused, and reading it costs at least the
bytes. The table gives the smallest `-Xmx` at which an input **at** each bound is read and judged,
found by a ladder of ceilings, on documents, not on adversaries:

| Profile | Bound | Input it was measured with | File argument | Standard input | Resident set |
|---|---|---|---|---|---|
| default | 4 MiB of XML | 4 177 321 B of UBL, 2 780 lines | `64m` | `64m` | 215 MiB / 210 MiB |
| default | 64 MiB of ESJ | 67 000 000 B: the ESJ of that UBL behind insignificant whitespace | `160m` | `160m` | 276 MiB / 251 MiB |
| default | 64 MiB of PDF | 67 000 003 B: a hybrid invoice padded with a comment before its cross-reference section | `96m` | `160m` | 271 MiB / 285 MiB |
| `large` | 256 MiB of XML | 262 144 000 B: a CII root element around one comment | `3g` | not measured | 3 477 MiB |
| `large` | 512 MiB of ESJ | 536 000 000 B, built as the 64 MiB row | `640m` | `1280m` | 1 259 MiB / 1 308 MiB |
| `large` | 512 MiB of PDF | 536 000 004 B, built as the 64 MiB row | `640m` | `1280m` | 1 240 MiB / 1 230 MiB |
| `large` | content, not a bound | 89 713 067 B of ESJ: 300 000 dense invoice lines, from `conformance/scale`, with `--no-syntax` | `2560m` | not measured | 2 913 MiB |

The last column is the peak resident set of the whole process at the ceilings of the two columns
before it, in that order. **Size a container on this column.** `-Xmx` bounds the Java heap alone.
At `-Xmx640m` the process occupies about 1.7 times the number on the flag, and the operating system
kills a container given the `-Xmx` figure.

The padding makes these the *cheapest* inputs of their size. A document at the bound with real
content costs what the tables above give it, on top. The XML row measures the XSLT: the cheapest
250 MiB of XML one can write needed `-Xmx3g` there. Every other row needs at most two and a half
times the bound, and the standard input up to twice the file argument. At 64 MiB of ESJ the two are
the same: `128m` runs out of heap for either. The last row is content, not padding, and the only
cell taken with `--no-syntax`. `--rules none` has the same floor (`2304m` is out of heap either
way) and takes 11.7 s against 22.0 s. Written as CII, the document is 348 604 852 B, past the
256 MiB the profile admits. So the official artefacts cannot run on it at any ceiling, and the
verdict is `INDETERMINATE`. `validate` without `--no-syntax` needs `4608m`, 4 713 MiB and 35.2 s.

## The streaming reader at 80 MB

Everything above is the XSLT path of `esj-xr`. `esj-bindings` reads the same two syntaxes from the
binding tables, with a pull parser holding one element. Same machine and method, with the reader
called directly, not through the command line:

| Input | Lines | Values | `-Xmx256m` | `-Xmx512m` | `-Xmx1g` |
|---|---:|---:|---|---|---|
| 80 MB CII | 33 432 | 501 521 | 1.82 / 364 | 1.69 / 603 | 1.69 / 606 |
| 80 MB UBL | 55 884 | 838 301 | out of heap / 375 | 2.97 / 607 | 2.67 / 738 |
| 80 MB CII dense | 88 110 | 704 921 | out of heap / 373 | 2.61 / 608 | 2.34 / 602 |
| 80 MB UBL dense | 177 716 | 1 421 769 | out of heap / 380 | out of heap / 648 | 4.33 / 1082 |

Each cell is *wall clock in seconds / peak resident set in MiB*, minimum of three runs, as above.
The same rows through the XSLT path are `over 30 s` at every ceiling. The two waited out at 50 MB
took six to eight minutes. The table says three things, and one it does not:

- **The document needs the heap, not the reader.** Every cell that ran out did so holding values,
  not XML. The working set is one element deep. The ceiling follows the number of values, roughly
  350 to 400 bytes each: 500 000 fit in 256 MiB, 840 000 need 512 MiB, 1.4 million a gibibyte.
- **The dense class is the interesting one.** 177 716 invoice lines read in 4.3 seconds, but not in
  512 MiB. That is a property of the document representation, not of the reader.
- **Peak resident stays 60 to 80 MiB above the ceiling**, against the XSLT path's 130 to 250.
- It says nothing about a *validator* at that size; `docs/validation-measurements.md` does.

## The two writers at 50 and 80 MB

Writing costs more, because a writer builds the whole element tree of the output first. The rows
run `esj convert --to cii` and `--to ubl` through the command line. So the figures include reading
the UBL input, building the semantic document, building the tree and serializing it.

| Input | Values | Output bytes | `-Xmx1g` | `-Xmx2g` | `-Xmx4g` |
|---|---:|---:|---|---|---|
| 50 MB UBL → CII | 523 946 | 75 237 643 | 5.1 / 1246 | 4.5 / 1601 | 4.1 / 1653 |
| 80 MB UBL → CII | 838 301 | 120 379 023 | out of heap | 8.9 / 2307 | 9.2 / 3012 |
| 50 MB UBL → UBL | 523 946 | 46 247 372 | 3.5 / 1184 | 3.4 / 1270 | 3.5 / 1461 |
| 80 MB UBL → UBL | 838 301 | 73 994 442 | out of heap | 6.4 / 1881 | 5.9 / 2538 |

Each cell is *wall clock in seconds / peak resident set in MiB*, as above. Three things follow:

- **Writing costs two to three times what reading the same document costs.** The two syntaxes
  differ in price. A cross industry invoice of this document is 120 MB against the UBL invoice's
  74 MB, and costs about a third more time and heap. Size a service that converts at this size by
  the writer and by the syntax it writes.
- **The ceiling is the element tree.** The bytes are produced directly, and `--max-output-bytes` is
  compared as they are produced. That keeps one full copy of the output out of the peak. The switch
  does not bound the tree, though, and both writers build it whole. A 140 000-line dense document
  runs out of a gibibyte inside the writer, with `--max-output-bytes` at 1 GiB and 76 MB of output
  ahead of it.
- **Past about a million values, a writer wants more than a gibibyte.** The dense series at
  `-Xmx1g` and `--limits large` writes 40 000 lines (0.32 M values) in 1.9 s at 829 MiB and 80 000
  lines in 3.5 s at 1199 MiB. It leaves 140 000 lines with exit 7 and no partial file. `roadmap.md`
  records a streaming writer as the answer, not a larger `-Xmx`.

## The front door

The default profile refuses the 4 MiB instance:

| Input | Form | Profile | `-Xmx` | Outcome |
|---|---|---|---|---|
| 4 MiB UBL | file | default | `256m` | exit 7 after 0.10 s / 64 MiB |
| 4 MiB UBL | file | `--limits large` | `256m` | exit 0, see the table above |

What a refusal *costs* depends on the form the input arrived in. A file is refused on the length
the file system reports. A stream is collected until one byte past the bound. Both bounds of the
`large` profile, in both forms:

| Input | Bound it is past | Form | `-Xmx` | Outcome |
|---|---|---|---|---|
| 450 MB UBL | 256 MiB of XML | file | `256m`, `512m`, `1g` | exit 7 after 0.10 s / 65 MiB |
| 450 MB UBL | 256 MiB of XML | standard input | `1g` | exit 7 after 0.21 s / 581 MiB |
| 450 MB UBL | 256 MiB of XML | standard input | `512m` | exit 7 after 0.22 s / 451 MiB |
| 450 MB UBL | 256 MiB of XML | standard input | `256m` | exit 3, an empty error stream |
| 600 MiB ESJ | 512 MiB of document | file | `512m`, `1g` | exit 7 after 0.09 s / 65 MiB |
| 600 MiB ESJ | 512 MiB of document | standard input | `1g` | exit 7 after 0.24 s / 845 MiB |
| 600 MiB ESJ | 512 MiB of document | standard input | `512m` | exit 3, an empty error stream |

Every refusal names the bound and the switch that raises it. **From a file, a bound costs nothing
to enforce. From a stream, it costs about twice the bound in resident set.** A heap that cannot
hold that much answers with the crash instead of the refusal. And the standard input is the form
[`deployment.md`](deployment.md) recommends from a service.

## Start-up

You get what a process costs before it has read anything, and what the packaging takes off it. The
3 kB of ESJ is `examples/standard-invoice.esj.json` (3 355 bytes). The 7 kB of UBL is
`conformance/kosit/business-cases/standard/01.01a-INVOICE_ubl.xml` (6 742 bytes). The PDF is
`conformance/pdf/factur-x.pdf`.

### On Java 21, with the jar and an AppCDS archive

Median of five runs, in seconds; the resident set is of the `validate` column.

| Start-up | `--version` | `get /BT-1`, 3 kB ESJ | `validate`, 7 kB UBL | RSS |
|---|---|---|---|---|
| default | 0.094 | 0.112 | 0.402 | 151 MiB |
| `-XX:TieredStopAtLevel=1` | 0.088 | 0.103 | 0.328 | 126 MiB |
| AppCDS, archive from `--version` | 0.087 | 0.104 | 0.401 | 149 MiB |
| AppCDS, archive from a `validate` run | 0.092 | 0.099 | 0.300 | 138 MiB |
| both, archive from a `validate` run | 0.084 | 0.092 | **0.231** | 115 MiB |

**How the archive is made decides whether it is worth anything.** One recorded from `--version`
saves nothing on the path that matters. One recorded from a real `validate` takes a quarter off it.
The two together take 43 % off the smallest useful run. The archive is 19.7 MB and tied to the
exact JDK that wrote it.

```text
java -XX:ArchiveClassesAtExit=esj-cds.jsa -jar esj.jar validate \
    conformance/kosit/business-cases/standard/01.01a-INVOICE_ubl.xml
java -XX:TieredStopAtLevel=1 -XX:SharedArchiveFile=esj-cds.jsa -jar esj.jar validate <invoice>
```

### On Java 25, with the packaged artefacts

Minimum wall clock of five runs (seven for the two small commands), median peak resident set,
2026-09-21, at a one-minute load average between 8 and 40. Read the differences, not the absolute
numbers. Do not compare them with the Java 21 table above, taken on another day at another load.
*As shipped* is `bin/esj`, which adds `-Xms32m -Xmx512m` to the row above it.

| Java 25 | `--version` | `get /BT-1` | `validate`, UBL | RSS | `validate`, PDF | RSS |
|---|---|---|---|---|---|---|
| the jar on a JDK 25 | 0.12 | 0.15 | 1.41 | 296 MiB | 0.77 | 231 MiB |
| runtime image | 0.16 | 0.18 | 1.31 | 283 MiB | 0.81 | 252 MiB |
| with `-XX:+UseCompactObjectHeaders` | 0.16 | 0.18 | 1.04 | 264 MiB | — | — |
| with the AOT cache as well | 0.11 | 0.13 | 0.64 | 248 MiB | 0.43 | 212 MiB |
| runtime image as shipped | 0.10 | — | **0.50** | 203 MiB | — | — |
| native executable | 0.00 | 0.00 | **0.12** | 110 MiB | 0.10 | 121 MiB |

**Both packaged defaults pay.** Compact object headers take 20 % off the smallest useful run and
16 MiB off its resident set, at no cost. The ahead-of-time cache of JDK 25 takes another 38 %. It
is 45 MB, written by one training run over a PDF validation at package time. The two are one
setting: a virtual machine running without compact headers refuses, loudly, a cache recorded with
them. So the launcher passes them together.

```text
java -XX:+UseCompactObjectHeaders -XX:AOTCacheOutput=esj.aot -jar esj.jar \
    validate conformance/pdf/factur-x.pdf
java -XX:+UseCompactObjectHeaders -XX:AOTCache=esj.aot -jar esj.jar validate <invoice>
```

**The native executable starts in no time and is the slower one on a big document.** A compiler
that never warms up makes that trade:

| 50 MB of UBL, `convert --limits large --to esj`, `-Xmx4g` | Wall clock | RSS |
|---|---|---|
| runtime image | 2.39 s | 854 MiB |
| native executable | 6.12 s | 455 MiB |

So use the executable for the ordinary document, where the whole run is start-up. Use the runtime
image where a document is large enough for the just-in-time compiler to earn its warm-up
([`install.md`](install.md)).

## Rendering

`esj render` is the one command whose cost lies in what it writes. A PDF is assembled whole in
memory, so the cost follows the pages. One value of a megabyte in a narrow column comes close to
300 of them. Each cell is *wall clock in seconds / peak resident set in MiB*, one run at a load
average between 2.6 and 15. Read the times as an order of magnitude. The PDF was drawn in the
generic layout, the default of `esj render` before 0.9.2. The PDF of 10 000 lines was measured
again for 1.2.0, which reads each line once where 1.1.0 read the whole document for each.

| Document | Rendering | `-Xmx256m` | `-Xmx512m` | `-Xmx1g` | `-Xmx2g` |
|---|---|---|---|---|---|
| `examples/standard-invoice.esj.json`, 81 values on 1 page | PDF | 0.6 / 133 | 0.6 / 135 | — | — |
| the same | HTML | 0.8 / 173 | — | — | — |
| 10 000 lines, 150 041 values, 7.8 MB of ESJ → 1430 pages, 2.6 MB | PDF | 50.2 / 409 | 32.6 / 629 | 35.7 / 683 | — |
| the same → 132 MB of HTML | HTML | exit 3 after 1.2 s / 374 | exit 3 after 2.6 s / 693 | 3.1 / 1182 | 3.4 / 1321 |
| 20 lines carrying 1000 kB of text each → 21 MB of ESJ, 5773 pages | PDF | — | 97.1 / 616 | 95.0 / 617 | — |
| 50 lines carrying 1000 kB of text each → 51 MB of ESJ, 14 430 pages | PDF | — | exit 7 at 300 s / 642 | — | exit 7 at 300 s / 779 |
| the same, with `--max-runtime 20m` | PDF | — | 338.5 / 658 | — | 330.9 / 846 |
| one invoice number of 500 000 digits → 0.5 MB of ESJ, 213 pages | PDF | — | 248.0 / 604 | — | — |

Four things follow:

- **An ordinary invoice renders in well under a second in 256 MiB**, either way.
- **The PDF is slow where the HTML is fast, and the HTML is large where the PDF is small.** 10 000
  lines take half a minute and 1430 pages of PDF, or 3 seconds and 132 MB of HTML.
- **A rendering can be far larger than the document it renders**, and it takes no large document:
  every bound of `--limits` is about the input. The wide rows sit inside the default profile and
  cost minutes and hundreds of megabytes at about 6 000 and 14 000 pages. The last row is half a
  megabyte: one invoice number of 500 000 digits, laid out once per page because BT-1 is the title
  and the footer. It costs 213 pages and 248 seconds.
- **Two things stop a runaway rendering: the clock, and a bound on the output.** `esj render` arms
  `--max-runtime` at five minutes where you named none. That ended the 50-line document with exit 7
  and no file. A heap that runs out ends it with exit 3. `--max-pages` bounds what the renderer
  produces, not what it is given. A rendering that reaches it leaves with exit 7.

## What the numbers say

- **`-Xmx512m` is enough** for documents of ordinary size, `-Xmx256m` for everything the
  conformance corpus contains.
- **Size the container by the resident set, not by `-Xmx`.** A run that fills its heap ends up to
  about 200 MiB above the ceiling (measured +86 to +192 MiB). The jar, the metaspace, the compiled
  code and Saxon's structures are outside it.
- **An out-of-heap death is exit 3**, within a second, with the JVM's notice on the **standard
  output** and an empty error stream. The native executable writes its notice to the error stream
  instead. Treat either, and every code outside the table, as a crash.
- **The XSLT bootstrap is the ceiling, not the heap and not the format.** 50 MB through it costs
  minutes. The streaming reader, the default of both the command line and the API, reads 80 MB in
  two to four seconds.
- **Above that class, let the bound refuse the document.** The large profile's 256 MiB input bound
  answers a 450 MB file in a tenth of a second with exit 7 and names the switch that raises it.

## Reproducing this

```text
mvn -B -DskipTests package

python3 conformance/scale/generate.py \
    --source conformance/kosit/business-cases/standard/01.01a-INVOICE_ubl.xml \
    --target-bytes 50M --out conformance/scale/out/ubl-50mib.xml

/usr/bin/time -l java -Xmx1g -XX:+ExitOnOutOfMemoryError -jar esj-cli/target/esj.jar \
    convert --limits large --to esj conformance/scale/out/ubl-50mib.xml > /dev/null
```

The *Rendering* documents come from the same generator: `--lines 10000` for the one of 150 041
values, and `--text-bytes`, which pads the item name of every line, for the wide ones:

```text
python3 conformance/scale/generate.py \
    --source conformance/kosit/business-cases/standard/01.01a-INVOICE_ubl.xml \
    --lines 20 --text-bytes 1000k --out conformance/scale/out/ubl-20-wide.xml

java -Xmx4g -jar esj-cli/target/esj.jar convert --limits large --to esj \
    conformance/scale/out/ubl-20-wide.xml > conformance/scale/out/ubl-20-wide.esj.json

/usr/bin/time -l java -Xmx512m -XX:+ExitOnOutOfMemoryError -jar esj-cli/target/esj.jar \
    render conformance/scale/out/ubl-20-wide.esj.json --out /dev/null
```

The row of the 500 000-digit invoice number is `examples/minimal.esj.json` with `/BT-1` replaced by
that many digits. `conformance/scale/README.md` has the generator's other sizes. Every table above
*Rendering* ran its own last line for every combination of input, ceiling and command, three times
where it finished. The *Rendering* rows are one run each.

A test in `esj-cli` pins the *outcomes* of the smallest rows. It spawns the jar as a caller does:
the corpus converts at `-Xmx256m`, an input past the default bound leaves with exit 7, a heap too
small with exit 3. The timings belong to this machine and are asserted nowhere.
