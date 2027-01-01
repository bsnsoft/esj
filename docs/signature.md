# The domain signature

*Part of [EN16931 Semantic JSON](../README.md).*

An invoice arrives by e-mail. Did your supplier send it, and is the account number still the one they
wrote? The file does not say. With a domain signature it does: the issuer signs the XML with a key
of its own, and the public key stands in the DNS of its domain. `esj validate --check-signature`
tells the recipient which domain signed the file and whether a byte of it was changed. Mail servers
sign mail the same way (DKIM). No registry, no certificate and no service of a third party is
involved.

The signature is a **preview**: the format, the options and the Java API may still change
([`compatibility.md`](compatibility.md)). It is one XML comment in the file. A program that knows
nothing of it reads and validates the same invoice as before. It is no qualified electronic
signature, and it signs no PDF.

| You are | What you do |
|---|---|
| the one who receives invoices | `esj validate --check-signature invoice.xml` prints `Signature: intact — example.de signed exactly these bytes`, or what is wrong ([Checking an invoice](#checking-an-invoice)) |
| the one who sends them | make a key once, put one line into your DNS, sign each invoice as the last step ([Setting it up](#setting-it-up)) |

## Setting it up

**1. Make a key and publish it.** The command writes the private key to a file only you can read and
prints the record for your DNS:

```text
$ esj keys new --out 2027a.pem --domain example.de --selector 2027a --from 2027-01-01
The private key is in 2027a.pem. Keep it secret and keep a copy.

1. Publish the key, then sign with --domain example.de --selector 2027a:

2027a._esj.example.de. IN TXT "v=ESJ1; k=ed25519; p=11qYAYKxCrfVS/7TyWQHOg7hcvPapiMlrwIaaPcHURo=; from=2027-01-01"
...
```

Take the domain of the e-mail address your invoices name for the seller (BT-34 or BT-43), or a
parent of it. That is the domain a recipient can compare. Write the bare address into both terms,
`billing@example.de` and not `Billing <billing@example.de>`: from anything else no domain is read.
The selector is a name you choose; it lets a new key stand beside the old one. A form at your DNS
provider asks for the name `2027a._esj`, the type TXT and the text between the quotation marks.

**2. Sign every invoice as the last step.** The signature is over the bytes. A program that reads
the XML afterwards and writes it anew breaks it, even where it changes no value.

| Your invoice is | Command |
|---|---|
| a UBL or CII file | `esj sign invoice.xml --key 2027a.pem --domain example.de --selector 2027a --out signed.xml` |
| an ESJ document | `esj convert invoice.esj.json --to cii --out signed.xml` with the three options below |
| a ZUGFeRD or Factur-X PDF | `esj render … --embed cii` or `esj embed …` with the three options below |

`--sign-key 2027a.pem --sign-domain example.de --sign-selector 2027a` signs the XML the moment it is
written, and for a PDF before it goes in. A PDF that is finished cannot be signed any more.

**3. Once every invoice is signed, say so.** This is what makes a forgery without a signature stand
out. Publish the day from which it holds:

```text
_esj.example.de. IN TXT "v=ESJ1; all=2027-02-01"
```

From then on a recipient who gets an unsigned invoice with your address reads `missing`. Publish it
too early, or forget one system that sends invoices, and they read that about an invoice of yours.
Each of the two addresses counts for itself. If your invoices name two domains, only the one that
signs can say this.

**Later.** Leave the record of a key in the DNS as long as somebody may check an invoice signed with
it; without it the answer is `key-unknown`. To retire a key, make one with a new selector and add
`to` to the old record. Did somebody else get the key? Publish the record with an empty `p`:
then nothing signed with it counts any more, old invoices included. `esj keys show 2027a.pem
--domain example.de --selector 2027a` prints the records of a key again.

**A provider sends your invoices?** The provider makes the key and signs with *your* domain, and you
publish a CNAME that points `2027a._esj.example.de` to a record the provider keeps. A new key then
needs no change on your side. The domain of a mail provider, such as `gmail.com`, cannot be used: you
do not publish its DNS.

## Checking an invoice

```console
$ esj validate --check-signature conformance/signature/signed-ubl.xml
...
VALID

Signature:        intact — example.de signed exactly these bytes
  Signed by:                 example.de, key 2027a, 2027-01-04T09:12:33Z
  A signature shows which domain signed the file, not that this domain is the supplier:
  compare it with the domain you know.
$ echo $?
0
```

**Read the domain.** A forger has a domain too and can sign with it; `intact` then says that the
forger's file is unchanged. Compare the domain letter by letter with the one you know, from an
earlier invoice or the contract, not from this one. Where the invoice names another domain for the
seller as well, a second line shows it.

| Status | What it means | Exit code |
|---|---|---|
| `intact` | the named domain signed exactly these bytes, with a key that counted at that time | that of the verdict |
| `unsigned` | not signed, and nothing the seller's domain publishes says that it should be | that of the verdict |
| `broken` | the file or its signature was changed after signing | 10 |
| `key-unknown` | signed, but the named domain publishes no such key | 10 |
| `key-not-valid` | the key was withdrawn, did not count on the day of signing, or its record cannot be used | 10 |
| `missing` | the seller's domain says that it signs every invoice, and this one does not carry its signature | 10 |
| `not-checked` | the DNS gave no answer, the seller's e-mail address cannot be read, or the signature is of a version this program does not know | 10 |

The verdict on the invoice stays as it is: a forged invoice can be `VALID`, and a signed one
`INVALID`. Exit code 10 stands where the verdict alone would give 0. The codes 1, 2, 6, 7 and 9 win
over it, so a script that wants the status in every case reads it from `--output json`:

```json
"signature": {
  "status": "intact",
  "domain": "example.de",
  "selector": "2027a",
  "time": "2027-01-04T09:12:33Z",
  "sellerDomains": ["example.de"],
  "reason": "example.de signed exactly these bytes"
}
```

`esj view --check-signature` shows the answer to a person, in the browser beside the verdict or with
`--text` in the terminal, with what to do about it ([`view.md`](view.md#who-signed-it)).

`--report` puts the same into the HTML or PDF report, in German or English, with the answer directly
under the verdict.

| Option | What it does |
|---|---|
| `--check-signature` | check the signature; without it nothing is asked and nothing printed |
| `--received <day>` | the day the invoice arrived, which decides whether it should be signed; default today |
| `--dns-server <ip[:port]>` | ask this DNS server instead of those of `/etc/resolv.conf`; needed on Windows, which has no such file |

In the container image, start the check without `--network none`: it needs the DNS.

**Which domains are asked where the seller did not sign?** That of the electronic address BT-34 where
its scheme is `EM` or it holds an at sign, and that of the contact address BT-43, each with its
parent names down to two labels, until a record is found; five names at most for each. The same is
asked where a domain signed that does not speak for both: if the other one says that it signs every
invoice, the answer is `missing`, not `intact`. So a forger gains nothing with an address of their own
beside the supplier's.

**An address you can read and `esj` cannot** gives `not-checked` and exit code 10: a name around it,
a second address behind it, a character nobody sees. Look at the address and compare its domain
yourself. An invoice that names no address at all is `unsigned`, and the line says that there was no
domain to ask.

**The day of receipt decides, not the invoice date.** A forger can write any date into the invoice.
Where BT-2 lies before the day the domain names, the line mentions it.

**In a PDF** the embedded XML is checked, byte for byte. The pages are not covered. An ESJ document
carries no signature and is refused with exit code 2.

## What it does not prove

- **Who the supplier is.** The signature names a domain. That the domain belongs to the company on
  the invoice is what you know, or have to find out.
- **That an unsigned invoice is genuine.** `unsigned` is no all-clear. A forger writes an e-mail address
  of his own into the invoice, and then it is his domain that is asked. The line names the domain;
  read it as you read the one of a signature.
- **What the pages of a PDF say.** They can show another account or amount than the signed XML. The
  [esj checks](page-checks.md) name what of the XML is not on the pages, but a forger who knows them
  can get past them. Pay and book from the XML.
- **Anything on a network somebody else controls.** `esj` does not check DNSSEC. Whoever can forge
  the answers of your DNS server can forge a key.
- **Anything once the private key is stolen**, until the domain withdraws it. The thief can write
  any time of signing into the comment, so an expired key helps only against a careless one.
- **When it was signed.** The time is what the signer wrote.
- **That it was sent to you, or only once.** A signed invoice stays signed when somebody sends it
  again. A number you have booked before is still a duplicate.
- **That something is wrong** where the status is `broken`. A mail gateway or an archive that writes
  the XML anew breaks the signature as well. Ask for the original file.

**What leaves your machine.** The DNS server you ask learns the domains, and the domain that is asked
can see that somebody checks. The invoice chooses the names. A sender who writes another subdomain or
selector into every invoice sees which one was checked, and when. `--check-signature` and
`esj packs fetch` are the two things for which `esj` goes to a network.

## In Java

The module is `esj-sign`. It needs `esj-core` and nothing else.

```java
KeyPair key = SignatureKeys.read(Files.readString(keyFile));
InvoiceSigner signer = InvoiceSigner.of(key.getPrivate(), "example.de", "2027a");
byte[] signed = signer.sign(Files.readAllBytes(xmlFile));

SemanticDocument invoice = EsjReader.strict().read(Files.readAllBytes(esjFile));
SignatureResult result = SignatureCheck.of(DnsRecords.system())
        .check(signed, invoice, LocalDate.now());
String line = result.status().token() + ": " + result.message();
```

`invoice` is the document an importer built from the same XML; the check takes the seller's domains
and the invoice date from it. `EmbedOptions.withSigner(signer)` of `esj-pdf` signs the XML of a
hybrid PDF. `DomainRecords` is the interface to give your own lookup, for example one that
validates DNSSEC. A program that shows a result shows `result.domain()`.

## The format

Version 1. Everything another implementation needs stands here, and
[`conformance/signature`](../conformance/signature/README.md) holds it to the same answers.

### The comment

```text
<!-- esj-signature: v=1; a=ed25519; d=example.de; s=2027a; t=2027-01-04T09:12:33Z; b=9Ryk…kBA== -->
```

One comment in front of the root element of a UBL or CII file in UTF-8, with or without a byte order
mark. There is one space where one is shown, the members have this order, and there are no others.

| Member | Content |
|---|---|
| `v` | `1` |
| `a` | `ed25519` (RFC 8032, without a context) |
| `d` | the signing domain: lower case, at least two labels, no trailing dot, other letters in their `xn--` form |
| `s` | the selector: 1 to 63 lower case letters, digits and inner hyphens |
| `t` | the time of signing in UTC, to the second |
| `b` | the signature, 64 bytes in base64 with padding: 88 characters |

XML forbids two hyphens in a row inside a comment, and `xn--` has them. So in `d` and `s` a hyphen
that follows a hyphen is written `%2D`: `d=xn-%2Dmller-kva.example`. Nothing else is escaped, and a
reader refuses any other use of `%`. It also refuses base64 whose unused bits are not zero: decode,
encode again and compare.

### What is signed

The signature is over these bytes, in ASCII:

```text
esj-signature: v=1; a=ed25519; d=example.de; s=2027a; t=2027-01-04T09:12:33Z
ffba4295bd428531dffe37ec94c2256e92698cbfd63fc8c36443baa15b012b92
```

The first line is the comment from `esj-signature:` up to and without `; b=`, as it stands there. A
line feed follows. The second is the SHA-256 of the file without the comment, in lower case, without
a line feed behind it. "Without the comment" takes out `<!--` up to `-->` and no other byte.

The signer writes the comment directly behind the XML declaration, or without one, behind the byte
order mark, and adds no line end. Taking it out therefore gives the file that was signed, byte for
byte. A signer refuses a file in another encoding, one that is signed already, one with a document
type declaration and one that is not well-formed.

The bytes are signed, not a canonical form of the XML. That is a few lines in any language, it leaves
no room for a value two parsers read differently, and it covers what no reader maps. The price is
the one named above: XML that is written anew no longer checks.

### The records in the DNS

Both are TXT records.

| Name | Text |
|---|---|
| `<selector>._esj.<domain>` | `v=ESJ1; k=ed25519; p=<32 bytes of the public key in base64>; from=<day>; to=<day>` |
| `_esj.<domain>` | `v=ESJ1; all=<day>` |

- The character strings of one record are joined without a separator.
- A record counts where its first member is `v=ESJ1`. Every other TXT record at the name is somebody
  else's.
- White space around a member and around `=` does not count. An unknown member is passed over. A
  member that stands twice, a day that is none and a missing `k` or `p` make the record unusable.
- Two records at one name make both unusable.
- `from` and `to` are optional and inclusive. They are compared with the day of `t` in UTC.
- An empty `p` withdraws the key.

### Checking, step by step

1. Read the prolog: byte order mark, XML declaration, then comments, processing instructions and white
   space up to the root element. Do not search the file for the marker: inside a processing
   instruction, behind the root element or in a value it is ordinary text. A signature comment is one
   whose content starts with `esj-signature:`, white space in front of it aside.
2. More than one: `broken`. None: go to step 6.
3. An unknown `v` or `a`: `not-checked`. Not of the form above, or the file declares another encoding
   than UTF-8: `broken`.
4. Ask for the key record. No record: `key-unknown`. Unusable or withdrawn: `key-not-valid`. The
   signature does not verify: `broken`. The day of `t` outside `from` and `to`: `key-not-valid`. No
   answer: do step 5; `missing` there is the answer, and anything else is `not-checked`.
5. Leave out every domain of the seller that is `d` or lies below it. None is left, and every address
   could be read: `intact`. Otherwise do step 6 with the rest; `unsigned` there is `intact` here.
6. For each domain of the seller ask for `_esj.<domain>`, then for its parent names down to two labels,
   and stop at the first record. Ask for the domains themselves first and for the parents in turn.
   - One has an `all` not later than the day of receipt: `missing`, whatever the others gave.
   - Otherwise an address that could not be read, no answer, an unusable record or a sixth name for
     one domain: `not-checked`.
   - Otherwise `unsigned`.

**An address of the seller** is one bare address: letters, digits, marks on letters and
`` !#$%&'*+-/=?^_`{|}~. `` in front of one at sign, and behind it a domain of two labels at least. White
space around it does not count. A letter outside ASCII goes into the `xn--` form as it is written,
in lower case and composed (NFC); one that NFKC would change, such as a full-width letter, makes the
address unreadable. `vectors.json` has examples.

**An answer that did not come is never "there is none".** That a name does not exist, or has no TXT
record, says so. A timeout, `SERVFAIL`, `REFUSED`, an answer that is cut off or cannot be read, and an
empty one from a server that resolves nothing do not.
