# The pages, by what you want to do

*Part of [EN16931 Semantic JSON](../README.md).* New here? Start with
[the first hour](getting-started.md) or the [FAQ](faq.md) ([auf Deutsch](faq-de.md)).

## Store invoices and search them

- [In PostgreSQL, step by step](storage.md).
- [Turn a file into the one invoice](cli.md): `esj convert`, `esj get`, `esj diff`.

## Build it in

- [Java](java-api.md): every snippet a test.
- [TypeScript](bindings-ts.md) and [C#](bindings-csharp.md).
- [The command line](cli.md): every command, option and exit code.
- [What a release may change](compatibility.md).

## Send invoices from your software

- [The first hour](getting-started.md): from invoice data to a checked PDF.
- [The invoice as a letter](letter-layout.md), on [your letterhead](templates.md).
- [The PDF with the invoice inside](pdf-output.md) and [the HTML page](rendering.md).
- [Gross prices for consumers](b2c.md).
- [Editions of the standard](editions.md), and `esj upgrade`.

## Check an invoice you received

- [What the answers mean](answer.md): *Valid e-invoice*, *Correction needed*, *Possible fraud* and the others.
- [`esj view`](view.md): one page about an invoice file, and *Open with* on your desktop.
- [Which invoices ESJ reads](formats.md): XRechnung, ZUGFeRD, Factur-X, Peppol, old versions.
- [Does the PDF show the invoice?](page-checks.md): account, amounts and dates of the PDF against its data.
- [PDF files](pdf-input.md): which invoice in a PDF ESJ reads, and which PDFs it refuses.
- [What a check runs and what a verdict promises](validation.md).
- [Who signed it](signature.md): sign an invoice with your domain, and check one.
- [German law](legal-de.md): § 14 UStG and the letters of the BMF.

## Run it as a service

- [Install](install.md): Homebrew, apt, dnf, Docker, archives and the jar.
- [Call `esj` from a service](deployment.md), with [its measurements](deployment-measurements.md).
- [REST, OpenAPI and MCP for AI agents](serve.md): `esj serve` and `esj mcp`.

## Know how it works

- [The format](../SPEC.md), normative.
- [How ESJ was measured](conformance.md), and [what each check costs](validation-measurements.md).
- [UBL and CII, read and written](bindings.md).
- [Why ESJ exists](why.md), [the trade-offs](design-decisions.md) and [the neighbours](related-work.md).
- [Every source and its licence](sources.md).

## Contribute

- [What a useful contribution looks like](../CONTRIBUTING.md).
- [How a version is cut](releasing.md).
- [Report a vulnerability](../SECURITY.md).
