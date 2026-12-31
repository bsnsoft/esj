# Vectors of the domain signature

*Part of [EN16931 Semantic JSON](../../README.md).*

An implementation of the signature of [`docs/signature.md`](../../docs/signature.md) gives the answers
of `vectors.json`. The format is a preview.

**The key is public.** `throwaway-key.pem` is the first test key of RFC 8032, section 7.1. Anybody can
sign with it. Never publish it for a domain of yours.

Each entry of `vectors` is one check:

| Member | What it is |
|---|---|
| `file` | the file to check, in this directory |
| `sellerDomains` | the domains of the seller's e-mail addresses, BT-34 before BT-43, given here so that no invoice has to be read |
| `unreadableAddresses` | the terms of the seller whose content is no bare e-mail address; absent where there are none |
| `invoiceDate`, `received` | BT-2 and the day of receipt |
| `records` | what the DNS says, by name: a list of TXT records with their strings joined, `null` where there is none, `"failed"` where no answer comes. Every name that may be asked for is here, and each is asked for once |
| `expected.status` | the answer |
| `expected.reason` | which case it is, by the name this project gives it (`SignatureReason`); informative |

`signedBytes` is the text the signature of `signed-ubl.xml` is over, for the first try. `addresses` says
which domain is read from an e-mail address, and `null` where it cannot be read as one.

| Files | How they were made |
|---|---|
| `invoice-ubl.xml`, `invoice-cii.xml` | one invoice, written in both syntaxes, not signed |
| `signed-*.xml` | an invoice signed on 2027-01-04T09:12:33Z: for `example.de` with the selector `2027a`; `signed-idn.xml` for `xn--mller-kva.example` with `a--b`; `signed-by-another.xml` for `other.example` with `k1` |
| `moved.xml` | the signature comment further back in the prolog |
| `changed-*.xml`, `split.xml`, `two-signatures.xml` | `signed-ubl.xml`, changed as the name says |
| `behind-root.xml`, `in-instruction.xml` | the comment where it is no signature |
| `version-2.xml`, `other-algorithm.xml` | a signature nobody can check yet |
| `latin-1.xml` | a file in ISO-8859-1 with a signature that fits its bytes, which no signer writes |

The files are bytes: a tool that changes their line ends breaks them, which is what `.gitattributes`
prevents. `VectorFilesTest` of `esj-sign` makes every file but the two invoices and compares it with the one
here; `SignatureVectorsTest` runs the vectors.
