# Sources of the vendored validation packs

Everything under `packs/` is third-party material, copied **unmodified** from a published
release of its owner. For every component you find here where it was published, which release
it is, under which licence it is distributed, the SHA-256 of the upstream archive and of each
vendored file, and the day the bytes were fetched.

This project writes the manifest `pack.json` and the `NOTICE` files of each pack instead of
copying them. The body of a `NOTICE` beside a schema set of XRechnung is the notice comment at
the head of the schema files themselves, quoted verbatim. Nothing else here is ours, except the
level tables of the Factur-X pack. The manifests of the XRechnung packs carry one body of
third-party material, the levels each profile gives rules, recorded below.

Every build checks the digests below. `PackContentsTest` in `esj-syntax` recomputes each one
over the packaged bytes and fails on any difference, on a missing file and on a file the
inventory of `pack.json` does not list.

---

## Pack `factur-x/1.10/2026-12-08`

Retrieved **2026-12-21**. 15 files, 3,006,863 bytes (2.87 MiB).

Factur-X 1.10 and ZUGFeRD 2.6 are one release under two names. The pack holds the schema and
the rules of its profiles BASIC and EXTENDED. For a document of one of them they are the whole
check: the schema is a selection of CII D25A of the profile's own, and the rule set contains
the rules of EN 16931 the profile keeps. The other profiles of the release are not here. EN
16931 and XRechnung are checked with the artefacts of CEN and KoSIT, and MINIMUM and BASIC WL
are no invoices of the standard.

| Item | Value |
|---|---|
| Publishers | Forum elektronische Rechnung Deutschland (FeRD) and FNFE-MPE |
| Published at | <https://www.ferd-net.de/publikationen-produkte/publikationen/detailseite/zugferd-26-deutsch> |
| Release | Factur-X 1.10.0 / ZUGFeRD 2.6.0, dated 2026-12-08, effective 2027-01-04 |
| Archive | `ZUGFeRD_2.6.0_EN.zip`, sha256 `035d540086ba7cfbbda582e9c53c9e68bf7fcb92fa964f3a3ab61dd12890e77a` |
| Archive taken from | <https://github.com/phax/phive-rules/raw/b98743fd5951d2dce3f25e9103608e37bf5b4c83/phive-rules-zugferd/docs/2.6/ZUGFeRD_2.6.0_EN.zip> |
| Compared with | the Schematron and code list files under tag `core-2.27.0` of <https://github.com/ZUGFeRD/mustangproject>: the same bytes |
| Licence | Apache License, Version 2.0, stated by FeRD for the technical artefacts on <https://www.ferd-net.de/ueber-uns/ressourcen-1/veroeffentlichungen/haftungsausschluss-und-nutzungsrechte>, read on 2026-12-21 |
| Licence file | `LICENSE`, with `NOTICE` beside it |
| Modified | no |

The files themselves carry no licence text, so the `NOTICE` of this pack names the source and
the licence. Each rule set reads the code list file beside it while it runs; the engine
answers that request from the pack and refuses every other one.

| File | sha256 |
|---|---|
| `basic/xsd/Factur-X_1.10.0_BASIC.xsd` | `2736730e6cba148469fe97d49d17f4c9e8f8961ead7b23e951f210e0aa49dbe7` |
| `basic/xsd/Factur-X_1.10.0_BASIC_urn_un_unece_uncefact_data_standard_QualifiedDataType_100.xsd` | `5d72dd3f0df511b2994ea41b199685f9cc538e9ce57d50c84d21988fe1455c6e` |
| `basic/xsd/Factur-X_1.10.0_BASIC_urn_un_unece_uncefact_data_standard_ReusableAggregateBusinessInformationEntity_100.xsd` | `65924f902968e6ecff9446abb18c21fde808bbbb6aa64fb9f17f27c97967138e` |
| `basic/xsd/Factur-X_1.10.0_BASIC_urn_un_unece_uncefact_data_standard_UnqualifiedDataType_100.xsd` | `0af0317f56fbc6bc4e110ea58627a86b15ddbf45d024501503b946948b8fd3a7` |
| `basic/schematron/FACTUR-X_BASIC.xslt` | `966c5c4adfd94586d49503f9675b0b835729ee26d9a182daa9ccb570024a7c8f` |
| `basic/schematron/FACTUR-X_BASIC_codedb.xml` | `3ccec3d440cd5ccb8727d62895ba3ce2c5e6ec9a7ae5aab7e98a927bb877091c` |
| `extended/xsd/Factur-X_1.10.0_EXTENDED.xsd` | `360dcbaebdf3f94b7c35fb250a1794515772fcb6941706e97d0beb76ecf887f1` |
| `extended/xsd/Factur-X_1.10.0_EXTENDED_urn_un_unece_uncefact_data_standard_QualifiedDataType_100.xsd` | `3c8f1ef3fcc277e86733d6f2ad25be321b4ab00c7a152bc02a6bd1df1292ffde` |
| `extended/xsd/Factur-X_1.10.0_EXTENDED_urn_un_unece_uncefact_data_standard_ReusableAggregateBusinessInformationEntity_100.xsd` | `8b9b6774b736c91fe499086a2b299a715c3b89cd841d297ac8a6815a7dc8f818` |
| `extended/xsd/Factur-X_1.10.0_EXTENDED_urn_un_unece_uncefact_data_standard_UnqualifiedDataType_100.xsd` | `950ff09e68232b8b7fb2aa126ed5f249ac39bf4b62c8ec8ccb2240cb4e494e69` |
| `extended/schematron/FACTUR-X_EXTENDED.xslt` | `1a393a03e4623accd4ee10755830732ea5357d9786647f7136a3cf53f5697622` |
| `extended/schematron/FACTUR-X_EXTENDED_codedb.xml` | `72f7acfccbf484b0f3efc1f884384309250e975fec2312a921d07299a904288a` |
| `LICENSE` | `cfc7749b96f63bd31c3c42b5c471bf756814053e847c10f3eb003417bc523d30` |
| `NOTICE` | `5087146f8ed7fcd0b7a4dc7d088866b756cd4462de895e43deb887b9686e2fd7` |

### The identifiers of the two profiles (`profile` of `pack.json`)

Each component and each table names the two identifiers that the code list file of its profile
admits for BT-24: the one of Factur-X, `…#urn:factur-x.eu:1p0:…`, and the one of ZUGFeRD 2.0,
`…#urn:zugferd.de:2p0:…`.

### Levels: rules of EN 16931 a profile does not carry (`levels` of `pack.json`)

These two tables are ours, and they are derived, not judged: each lists the rules of the
native pack `rules/en16931/1.3.17` for which the rule set of the profile has no assertion of
that identifier, at the level `information`. EXTENDED replaces or drops them, for example the
rules that add up every line, because it has lines that carry no amount of their own. Both
profiles check code lists under identifiers of their own. `FacturXLevelsTest` in `esj-cli`
computes the lists again from the two sources and fails on a difference.

| Table | Syntax | Profile | Rules |
|---|---|---|---|
| `factur-x-basic` | CII | BASIC | 24: `BR-51`, `BR-52`, `BR-CL-01`, `BR-CL-04`, `BR-CL-05`, `BR-CL-06`, `BR-CL-07`, `BR-CL-08`, `BR-CL-10`, `BR-CL-11`, `BR-CL-13`, `BR-CL-14`, `BR-CL-15`, `BR-CL-16`, `BR-CL-17`, `BR-CL-18`, `BR-CL-19`, `BR-CL-20`, `BR-CL-21`, `BR-CL-22`, `BR-CL-23`, `BR-CL-24`, `BR-CL-25`, `BR-CL-26` |
| `factur-x-extended` | CII | EXTENDED | 71: `BR-22`, `BR-23`, `BR-24`, `BR-26`, `BR-27`, `BR-28`, `BR-38`, `BR-44`, `BR-54`, `BR-AE-01`, `BR-AE-08`, `BR-CL-01`, `BR-CL-04`, `BR-CL-05`, `BR-CL-06`, `BR-CL-07`, `BR-CL-08`, `BR-CL-10`, `BR-CL-11`, `BR-CL-13`, `BR-CL-14`, `BR-CL-15`, `BR-CL-16`, `BR-CL-17`, `BR-CL-18`, `BR-CL-19`, `BR-CL-20`, `BR-CL-21`, `BR-CL-22`, `BR-CL-23`, `BR-CL-24`, `BR-CL-25`, `BR-CL-26`, `BR-CO-04`, `BR-CO-10`, `BR-CO-11`, `BR-CO-12`, `BR-CO-13`, `BR-CO-15`, `BR-CO-16`, `BR-CO-17`, `BR-CO-22`, `BR-CO-24`, `BR-E-01`, `BR-E-08`, `BR-G-01`, `BR-G-08`, `BR-IC-01`, `BR-IC-08`, `BR-IG-01`, `BR-IG-08`, `BR-IG-10`, `BR-IP-01`, `BR-IP-08`, `BR-IP-10`, `BR-O-01`, `BR-O-02`, `BR-O-03`, `BR-O-04`, `BR-O-08`, `BR-O-11`, `BR-O-12`, `BR-O-13`, `BR-O-14`, `BR-S-01`, `BR-S-08`, `BR-S-09`, `BR-S-10`, `BR-Z-01`, `BR-Z-08`, `BR-Z-10` |

### Names of the profiles (`profileNames` of `pack.json`)

Written by this project: the four identifiers of BASIC and EXTENDED, with the name each publisher
gives them. The pack names no known defect.

### What was left out

The specification, the spreadsheets and the example invoices, which are published under other
terms; the Schematron sources; and the schemas and rules of the other three profiles.

---

## Pack `xrechnung/3.0.2/2026-10-12`

Retrieved **2026-10-18**. 28 files, 2,823,816 bytes (2.69 MiB).

This pack combines 2 bundles of different dates. Its EN 16931 Schematron is release 1.3.17
of the CEN validation artefacts, published 2026-10-12 and effective from 2026-11-15, end of
day. The pack takes its release date from that bundle, the newer of the two. Everything else
is the KoSIT validator configuration of 2026-08-31: the XRechnung Schematron, both schema sets
and the level tables, byte for byte the files of the pack `xrechnung/3.0.2/2026-08-31` below,
taken from the same archive. On the day this pack was made, KoSIT had published no
configuration that carries release 1.3.17. The pack `xrechnung/3.0.2/2026-08-31` stays
bundled; choose it with `--pack xrechnung/3.0.2/2026-08-31`.

### Upstream archives

| Archive | URL | sha256 |
|---|---|---|
| `en16931-ubl-1.3.17.zip` | <https://github.com/ConnectingEurope/eInvoicing-EN16931/releases/download/validation-1.3.17/en16931-ubl-1.3.17.zip> | `bf02a0e3f6cbe692a4a28e70be7bdcaded5612b4169b543e13d6cb4f33c29e92` |
| `en16931-cii-1.3.17.zip` | <https://github.com/ConnectingEurope/eInvoicing-EN16931/releases/download/validation-1.3.17/en16931-cii-1.3.17.zip> | `e5f3235824b6b38454b1d54cf3f14e01efb5b33971fbefc4e64997d0ef619e89` |
| `LICENSE.txt` of the same tag | <https://raw.githubusercontent.com/ConnectingEurope/eInvoicing-EN16931/validation-1.3.17/LICENSE.txt> | `fc22ec1dcd8bee4636a395fb332e2308cde870fb3fdc71a2e260b919877cdef5` |
| `xrechnung-3.0.2-validator-configuration-2026-08-31.zip` | <https://github.com/itplr-kosit/validator-configuration-xrechnung/releases/download/v2026-08-31/xrechnung-3.0.2-validator-configuration-2026-08-31.zip> | `2530cd107c414511c5d0462ec10f886910395abfca820db82e83d70bf01221a8` |
| `LICENSE` of the same tag | <https://raw.githubusercontent.com/itplr-kosit/validator-configuration-xrechnung/v2026-08-31/LICENSE> | `73f2898ad26e1fcb9ec4649cdf8466ea0bda47644b7c12efc10a703bdfb94a9f` |

The digests of the two CEN archives are the ones GitHub records for the release assets of the
tag `validation-1.3.17`. The licence file of that tag has the same bytes as the one of
`validation-1.3.16`.

### Component: EN 16931 Schematron, compiled (`cen/1.3.17/`)

| Item | Value |
|---|---|
| Publisher | CEN/TC 434 via the Connecting Europe eInvoicing project |
| Project | <https://github.com/ConnectingEurope/eInvoicing-EN16931> |
| Release | `validation-1.3.17`, "EN16931 Validation artefacts v1.3.17", published 2026-10-12 |
| Taken from | `xslt/` of the two release archives above |
| Licence | European Union Public Licence (EUPL) v1.2, SPDX `EUPL-1.2` |
| Licence file | `cen/1.3.17/LICENSE` |
| Modified | no |

The release notes of 1.3.17 state the same licence as those of 1.3.16. ESJ executes the
stylesheets as data, as in the pack below.

| File | sha256 |
|---|---|
| `cen/1.3.17/EN16931-UBL-validation.xslt` | `fc4e6cfa8596bba0c2abd19038a98960c6ee9fc1f44566787c115efd4f4aca7c` |
| `cen/1.3.17/EN16931-CII-validation.xslt` | `0757f07909938b1b297b8356ab7b66406c89f1b342325385d6a2def998c817f0` |
| `cen/1.3.17/LICENSE` | `fc22ec1dcd8bee4636a395fb332e2308cde870fb3fdc71a2e260b919877cdef5` |

### Components of the KoSIT configuration of 2026-08-31

The XRechnung Schematron 2.6.0, the UBL 2.1 and the UN/CEFACT CII D16B schema modules, their
licence and notice files and the level tables are those of the pack
`xrechnung/3.0.2/2026-08-31`. Same archive, same files, same digests, same 56 levels in the
same 8 tables. That section records their publishers, licences and the reasons for the two
`NOTICE` files, and they hold here unchanged. None of the 56 levels names a rule that release
1.3.17 renamed or removed; all 18 rule identifiers they name are in the compiled CEN
stylesheets of 1.3.17. The `NOTICE` of the UBL schema modules carries the Notices section of
the UBL 2.1 OS specification as copied on 2026-09-19.

| File | sha256 |
|---|---|
| `xrechnung-schematron/2.6.0/XRechnung-UBL-validation.xsl` | `e32d831668facbbd5136cc0119bf1dd6f92ac20738aa3b3f021586f5a305c738` |
| `xrechnung-schematron/2.6.0/XRechnung-CII-validation.xsl` | `ec54f662803a87f527ec606d1320bc404f1657a848af6a76f37f32905e4aac40` |
| `xrechnung-schematron/2.6.0/LICENSE` | `73f2898ad26e1fcb9ec4649cdf8466ea0bda47644b7c12efc10a703bdfb94a9f` |
| `xsd/ubl-2.1/maindoc/UBL-Invoice-2.1.xsd` | `3a5aacd823f0e5b8f25ae7b5191c2002d5333ba351d87de9371ed62dca2b2b0c` |
| `xsd/ubl-2.1/maindoc/UBL-CreditNote-2.1.xsd` | `1e117b6c1ab713604b29b0d685442a81a0c78a82575445ee8c43e6050cda7454` |
| `xsd/ubl-2.1/common/CCTS_CCT_SchemaModule-2.1.xsd` | `dd546e4809df86b6445589f69f0d6c9df162840ae386574ddfc1da7638103e15` |
| `xsd/ubl-2.1/common/UBL-CommonAggregateComponents-2.1.xsd` | `580b5af6f68f7f556bd15945ba0e819cbf561442c81694f9b9468036ebedec4d` |
| `xsd/ubl-2.1/common/UBL-CommonBasicComponents-2.1.xsd` | `a3b349bf92e5cff26e303d2f05b7e00c884dcafcfd9e12755fb80289abf5e22e` |
| `xsd/ubl-2.1/common/UBL-CommonExtensionComponents-2.1.xsd` | `ad7a4e490978adfbcfc5ec0bb20941cf11ac960ccf0c4de8791a7c731a8dbe87` |
| `xsd/ubl-2.1/common/UBL-CommonSignatureComponents-2.1.xsd` | `4fa9e2370100040fe14c43e135ef77e2eb66b21cb8dbfc2ffb8d82ae991fe92e` |
| `xsd/ubl-2.1/common/UBL-ExtensionContentDataType-2.1.xsd` | `fcee77a11870208e6377ea6311b9f2a050bca24bdad8606ea02d71e9f9e72f8d` |
| `xsd/ubl-2.1/common/UBL-QualifiedDataTypes-2.1.xsd` | `7dcb156e610239c97ae70940cf4653b88e48c3595bf5f56a2204a32e2893e6cf` |
| `xsd/ubl-2.1/common/UBL-SignatureAggregateComponents-2.1.xsd` | `9234c2ca48dbfa9a22a786112bb075c5922a305170920eaab1e3c04fa0b7344b` |
| `xsd/ubl-2.1/common/UBL-SignatureBasicComponents-2.1.xsd` | `0fbe2d7afff0c1e11164b8ec83e13f18801021c3c87e390a9d76f9cf862f6a64` |
| `xsd/ubl-2.1/common/UBL-UnqualifiedDataTypes-2.1.xsd` | `09052d406b4293e2a5f9c2bfee6df10ad4d8d5f0b36e24a6349d7f7936d89eb6` |
| `xsd/ubl-2.1/common/UBL-XAdESv132-2.1.xsd` | `a4f726bcf8cc3f7d9ffa4dab99e005535a8e8b60dced1e5d94578d2e05afa96e` |
| `xsd/ubl-2.1/common/UBL-XAdESv141-2.1.xsd` | `1fa4625e9cefcb7a9abb5ac1b64315547450031eece8a55bd584e4ba4b79dbc1` |
| `xsd/ubl-2.1/common/UBL-xmldsig-core-schema-2.1.xsd` | `101909c9f06456d61ddcc4fb982f1d40dc357b439f393b1a2eb46e42acd60809` |
| `xsd/ubl-2.1/NOTICE` | `8e844cbf09aea02acc352b5403129d066c6a4f165e88fbf1ba6abd79e3587e39` |
| `xsd/cii-d16b/CrossIndustryInvoice_100pD16B.xsd` | `3baf143b90f289d62c5dfb086aa51fa183490a2d0b38a40c6b31dcae0760f2ba` |
| `xsd/cii-d16b/CrossIndustryInvoice_QualifiedDataType_100pD16B.xsd` | `6649215914728652e883662bec1d3eab008c215e86a59f3bb417db9723ee8c5c` |
| `xsd/cii-d16b/CrossIndustryInvoice_ReusableAggregateBusinessInformationEntity_100pD16B.xsd` | `1c42244298a863bcc0b5196983ff0a5d084fcabe58aea77ef82b242e7cd0ddfd` |
| `xsd/cii-d16b/CrossIndustryInvoice_UnqualifiedDataType_100pD16B.xsd` | `04fce6f6f28521886731294be18a4e6bb5cb3003456457d99ad5c4d3e652f497` |
| `xsd/cii-d16b/NOTICE` | `78e16375c69f86b807b3db5bfbac8a1be61c22951d61224d9faa3a9b2c62f2c2` |

### Known defects and names (`knownDefects`, `profileNames` of `pack.json`)

This project writes both members; neither comes from an upstream archive. `knownDefects` names
`BR-CO-09` in both rule sets, which refuses the prefix `EL`
([#532](https://github.com/ConnectingEurope/eInvoicing-EN16931/issues/532)), and `BR-IP-05` to
`BR-IP-07` in the CII rule set, which refuse IGIC at 0 %
([#533](https://github.com/ConnectingEurope/eInvoicing-EN16931/issues/533)). `profileNames`
names the three XRechnung identifiers. [`README.md`](README.md#the-manifest) says what the members do.

### What was left out

The same as for the pack below. From the CEN release archives of 1.3.17, the pack leaves out
the Schematron sources under `schematron/`, including the preprocessed and abstract rule
files, and the example instances under `examples/`.

---

## Pack `xrechnung/3.0.2/2026-08-31`

Retrieved **2026-09-19**. 28 files, 2,815,537 bytes (2.69 MiB).

### Upstream archives

| Archive | URL | sha256 |
|---|---|---|
| `en16931-ubl-1.3.16.zip` | <https://github.com/ConnectingEurope/eInvoicing-EN16931/releases/download/validation-1.3.16/en16931-ubl-1.3.16.zip> | `bafada015efbc5248bf5e05ad2191e1d9833ef96e9dd5f4bce420a747342da85` |
| `en16931-cii-1.3.16.zip` | <https://github.com/ConnectingEurope/eInvoicing-EN16931/releases/download/validation-1.3.16/en16931-cii-1.3.16.zip> | `1cd53cb8a84d38aedc82c0caede217da983a7934dd663f793a092fd66443c561` |
| `LICENSE.txt` of the same tag | <https://raw.githubusercontent.com/ConnectingEurope/eInvoicing-EN16931/validation-1.3.16/LICENSE.txt> | `fc22ec1dcd8bee4636a395fb332e2308cde870fb3fdc71a2e260b919877cdef5` |
| `xrechnung-3.0.2-validator-configuration-2026-08-31.zip` | <https://github.com/itplr-kosit/validator-configuration-xrechnung/releases/download/v2026-08-31/xrechnung-3.0.2-validator-configuration-2026-08-31.zip> | `2530cd107c414511c5d0462ec10f886910395abfca820db82e83d70bf01221a8` |
| `LICENSE` of the same tag | <https://raw.githubusercontent.com/itplr-kosit/validator-configuration-xrechnung/v2026-08-31/LICENSE> | `73f2898ad26e1fcb9ec4649cdf8466ea0bda47644b7c12efc10a703bdfb94a9f` |

The 2 licence files come from the source tree at the same tag, because neither release archive
carries one.

### Component: EN 16931 Schematron, compiled (`cen/1.3.16/`)

| Item | Value |
|---|---|
| Publisher | CEN/TC 434 via the Connecting Europe eInvoicing project |
| Project | <https://github.com/ConnectingEurope/eInvoicing-EN16931> |
| Release | `validation-1.3.16`, "EN16931 Validation artefacts v1.3.16" |
| Taken from | `xslt/` of the two release archives above |
| Licence | European Union Public Licence (EUPL) v1.2, SPDX `EUPL-1.2` |
| Licence file | `cen/1.3.16/LICENSE` |
| Modified | no |

The licence file opens with the sentence

> Licensed under European Union Public Licence (EUPL) version 1.2.

and the release notes of 1.3.16 repeat it. The stylesheets are the publisher's own
compilation of the Schematron rules of that release. ESJ executes them as data, and nothing in
this repository derives from the XPath expressions inside them.

| File | sha256 |
|---|---|
| `cen/1.3.16/EN16931-UBL-validation.xslt` | `39f9d282867f1a49e7708d9e29a53da89643e1ee56f10cec1ebcf1277595fcbd` |
| `cen/1.3.16/EN16931-CII-validation.xslt` | `0b234dea2bbfee739b7761e607a992c17fab88773014ef56355b6158cfb1cc53` |
| `cen/1.3.16/LICENSE` | `fc22ec1dcd8bee4636a395fb332e2308cde870fb3fdc71a2e260b919877cdef5` |

The XRechnung validator configuration of the same date ships its own compilation of the same
1.3.16 rules. This pack takes the CEN artefacts from the CEN release instead, so the EN 16931
rules in your report are the ones their own publisher released. The two compilations differ
in bytes because different Schematron compilers produced them.

### Component: XRechnung Schematron, compiled (`xrechnung-schematron/2.6.0/`)

| Item | Value |
|---|---|
| Publisher | Koordinierungsstelle für IT-Standards (KoSIT) / XStandards Einkauf |
| Rules project | <https://projekte.kosit.org/xrechnung/xrechnung-schematron> |
| Rules version | 2.6.0, as named in the component table of the XRechnung 3.0.2 bundle of 2026-08-31 |
| Distributed in | <https://github.com/itplr-kosit/validator-configuration-xrechnung>, release `v2026-08-31` |
| Taken from | `resources/xrechnung/3.0.2/xsl/` of that archive |
| Licence | Apache License, Version 2.0, SPDX `Apache-2.0`, with an addendum about the standard text |
| Licence file | `xrechnung-schematron/2.6.0/LICENSE` |
| Modified | no |

The licence file is the Apache License 2.0 followed by an addendum in German. The Apache text
grants use under the sentence

> Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file
> except in compliance with the License.

The addendum concerns the standard behind the rules, not the rules themselves. It states that
XRechnung falls under the licence agreement between the European Commission and CEN, and that
the copyright in EN 16931 rests with CEN. It adds that the national standards bodies, in
Germany DIN, distribute copies of the standard, and that CEN and DIN permit the reproduction of
XRechnung as an implementation of that data model and give no warranty for such derivatives.
The licence file of every KoSIT XRechnung component carries the same addendum.

| File | sha256 |
|---|---|
| `xrechnung-schematron/2.6.0/XRechnung-UBL-validation.xsl` | `e32d831668facbbd5136cc0119bf1dd6f92ac20738aa3b3f021586f5a305c738` |
| `xrechnung-schematron/2.6.0/XRechnung-CII-validation.xsl` | `ec54f662803a87f527ec606d1320bc404f1657a848af6a76f37f32905e4aac40` |
| `xrechnung-schematron/2.6.0/LICENSE` | `73f2898ad26e1fcb9ec4649cdf8466ea0bda47644b7c12efc10a703bdfb94a9f` |

### Component: UBL 2.1 schema modules (`xsd/ubl-2.1/`)

| Item | Value |
|---|---|
| Publisher | OASIS Open |
| Published at | <http://docs.oasis-open.org/ubl/os-UBL-2.1/> |
| Version | Universal Business Language 2.1 OS, release date 04 November 2013 |
| Obtained from | `resources/ubl/2.1/xsd/` of the XRechnung validator configuration archive |
| Licence | OASIS material. The permission is the Notices section of the UBL 2.1 OS specification, under the OASIS IPR Policy; SPDX `LicenseRef-OASIS-UBL-2.1` resolves to it |
| Notice file | `xsd/ubl-2.1/NOTICE` |
| Modified | no |

Every file carries its notice in a comment at its head. That comment grants nothing; it is an
identification block ending in

> Copyright (c) OASIS Open 2013. All Rights Reserved.

The permission to copy and redistribute stands in the Notices section of the UBL 2.1 OS
specification (<http://docs.oasis-open.org/ubl/os-UBL-2.1/UBL-2.1.html>, retrieved 2026-09-19).
It permits copying and distribution, in whole or in part, **provided that the copyright notice
and that section accompany the copies**. So both travel with these files, and both are in
`xsd/ubl-2.1/NOTICE`: the file header verbatim, and the Notices section verbatim after it. The
component next door needs no such addition only because UN/CEFACT put its permission paragraph
inside its own files.

SPDX has no identifier for the terms OASIS publishes its standards under, so the manifest uses
the name `LicenseRef-OASIS-UBL-2.1`. It resolves to that Notices section as carried in
`xsd/ubl-2.1/NOTICE`.

The 15 files are the transitive `schemaLocation` closure of `UBL-Invoice-2.1.xsd` and
`UBL-CreditNote-2.1.xsd`, the two document schemas the syntax engine validates against. They
are not the whole UBL schema library. The closure is computed from the files, not listed by
hand.

| File | sha256 |
|---|---|
| `xsd/ubl-2.1/maindoc/UBL-Invoice-2.1.xsd` | `3a5aacd823f0e5b8f25ae7b5191c2002d5333ba351d87de9371ed62dca2b2b0c` |
| `xsd/ubl-2.1/maindoc/UBL-CreditNote-2.1.xsd` | `1e117b6c1ab713604b29b0d685442a81a0c78a82575445ee8c43e6050cda7454` |
| `xsd/ubl-2.1/common/CCTS_CCT_SchemaModule-2.1.xsd` | `dd546e4809df86b6445589f69f0d6c9df162840ae386574ddfc1da7638103e15` |
| `xsd/ubl-2.1/common/UBL-CommonAggregateComponents-2.1.xsd` | `580b5af6f68f7f556bd15945ba0e819cbf561442c81694f9b9468036ebedec4d` |
| `xsd/ubl-2.1/common/UBL-CommonBasicComponents-2.1.xsd` | `a3b349bf92e5cff26e303d2f05b7e00c884dcafcfd9e12755fb80289abf5e22e` |
| `xsd/ubl-2.1/common/UBL-CommonExtensionComponents-2.1.xsd` | `ad7a4e490978adfbcfc5ec0bb20941cf11ac960ccf0c4de8791a7c731a8dbe87` |
| `xsd/ubl-2.1/common/UBL-CommonSignatureComponents-2.1.xsd` | `4fa9e2370100040fe14c43e135ef77e2eb66b21cb8dbfc2ffb8d82ae991fe92e` |
| `xsd/ubl-2.1/common/UBL-ExtensionContentDataType-2.1.xsd` | `fcee77a11870208e6377ea6311b9f2a050bca24bdad8606ea02d71e9f9e72f8d` |
| `xsd/ubl-2.1/common/UBL-QualifiedDataTypes-2.1.xsd` | `7dcb156e610239c97ae70940cf4653b88e48c3595bf5f56a2204a32e2893e6cf` |
| `xsd/ubl-2.1/common/UBL-SignatureAggregateComponents-2.1.xsd` | `9234c2ca48dbfa9a22a786112bb075c5922a305170920eaab1e3c04fa0b7344b` |
| `xsd/ubl-2.1/common/UBL-SignatureBasicComponents-2.1.xsd` | `0fbe2d7afff0c1e11164b8ec83e13f18801021c3c87e390a9d76f9cf862f6a64` |
| `xsd/ubl-2.1/common/UBL-UnqualifiedDataTypes-2.1.xsd` | `09052d406b4293e2a5f9c2bfee6df10ad4d8d5f0b36e24a6349d7f7936d89eb6` |
| `xsd/ubl-2.1/common/UBL-XAdESv132-2.1.xsd` | `a4f726bcf8cc3f7d9ffa4dab99e005535a8e8b60dced1e5d94578d2e05afa96e` |
| `xsd/ubl-2.1/common/UBL-XAdESv141-2.1.xsd` | `1fa4625e9cefcb7a9abb5ac1b64315547450031eece8a55bd584e4ba4b79dbc1` |
| `xsd/ubl-2.1/common/UBL-xmldsig-core-schema-2.1.xsd` | `101909c9f06456d61ddcc4fb982f1d40dc357b439f393b1a2eb46e42acd60809` |
| `xsd/ubl-2.1/NOTICE` | `8e844cbf09aea02acc352b5403129d066c6a4f165e88fbf1ba6abd79e3587e39` |

### Component: UN/CEFACT CII D16B schema modules (`xsd/cii-d16b/`)

| Item | Value |
|---|---|
| Publisher | UN/CEFACT |
| Published at | <https://unece.org/trade/uncefact/xml-schemas> |
| Version | Cross Industry Invoice, schema version 100.D16B, schema date 10 October 2016 |
| Obtained from | `resources/cii/16b/xsd/` of the XRechnung validator configuration archive |
| Licence | UN/CEFACT copyright notice in the files, SPDX `LicenseRef-UN-CEFACT-D16B` |
| Notice file | `xsd/cii-d16b/NOTICE` |
| Modified | no |

The notice in the files permits copying and redistribution provided the copyright notice and
the permission paragraph travel with the copies. It forbids modifying the documents. This
pack meets both conditions: the files are byte for byte the published ones, the notice is
inside each of them, and `xsd/cii-d16b/NOTICE` quotes it verbatim beside them. Its copyright
line reads

> Copyright (C) UN/CEFACT (2016). All Rights Reserved.

The 4 files are the transitive import closure of `CrossIndustryInvoice_100pD16B.xsd`.

| File | sha256 |
|---|---|
| `xsd/cii-d16b/CrossIndustryInvoice_100pD16B.xsd` | `3baf143b90f289d62c5dfb086aa51fa183490a2d0b38a40c6b31dcae0760f2ba` |
| `xsd/cii-d16b/CrossIndustryInvoice_QualifiedDataType_100pD16B.xsd` | `6649215914728652e883662bec1d3eab008c215e86a59f3bb417db9723ee8c5c` |
| `xsd/cii-d16b/CrossIndustryInvoice_ReusableAggregateBusinessInformationEntity_100pD16B.xsd` | `1c42244298a863bcc0b5196983ff0a5d084fcabe58aea77ef82b242e7cd0ddfd` |
| `xsd/cii-d16b/CrossIndustryInvoice_UnqualifiedDataType_100pD16B.xsd` | `04fce6f6f28521886731294be18a4e6bb5cb3003456457d99ad5c4d3e652f497` |
| `xsd/cii-d16b/NOTICE` | `78e16375c69f86b807b3db5bfbac8a1be61c22951d61224d9faa3a9b2c62f2c2` |

### Levels: what the profiles say about rules of those artefacts (`levels` of `pack.json`)

| Item | Value |
|---|---|
| Publisher | Koordinierungsstelle für IT-Standards (KoSIT) / XStandards Einkauf |
| Distributed in | <https://github.com/itplr-kosit/validator-configuration-xrechnung>, release `v2026-08-31` |
| Taken from | `scenarios.xml` of that archive, whose SHA-256 is in the table of archives above |
| Licence | Apache License, Version 2.0, as the packaging of that release |
| Form here | transcribed into the `levels` member of `pack.json`; the file itself is not vendored |

A compiled Schematron artefact flags each of its rules; that flag is what the artefact says
about the rule in general. The specification behind a profile may say something else about a
rule for documents of its own profile, and it is the body entitled to say it: it decides what
makes a document of its profile unacceptable. XRechnung states these levels in the
`customLevel` elements of the scenarios of its validator configuration. The official
validator applies them when it decides whether to accept a document, and reports the
artefact's own flag beside each finding. The syntax engine does the same, so a finding here
carries both levels.

Only here does this project take a fact out of `scenarios.xml` instead of vendoring the file.
The rest of it configures the KoSIT validator engine: which artefact runs for which document,
in which order. This project decides that itself from the syntax and the customization
identifier. The levels are what the specification says about its own rules,
not engine configuration; a report without them describes rules nobody published in that form.

56 entries in 8 tables, transcribed verbatim, with the level names of the configuration mapped
to those of a report: `error` is `fatal`, `warning` is `warning`, `information` is
`information`.

| Table | Syntax | Profile | Levels |
|---|---|---|---|
| `xrechnung-ubl-invoice` | UBL Invoice | XRechnung 3.0 | `BR-CL-21` warning, `BR-CL-23` warning, `UBL-CR-646` fatal |
| `xrechnung-extension-ubl-invoice` | UBL Invoice | XRechnung 3.0 Extension | `BR-CL-10` information, `BR-CL-11` information, `BR-CL-21` information, `BR-CL-23` warning, `BR-CL-24` information, `BR-CL-25` information, `BR-CL-26` information, `BR-CO-16` information, `UBL-CR-470` information, `UBL-CR-646` information |
| `xrechnung-cvd-ubl-invoice` | UBL Invoice | XRechnung 3.0 CVD | `BR-CL-13` information, `BR-CL-21` warning, `BR-CL-23` warning, `UBL-CR-646` fatal |
| `xrechnung-ubl-creditnote` | UBL CreditNote | XRechnung 3.0 | `BR-CL-21` warning, `BR-CL-23` warning |
| `xrechnung-cvd-ubl-creditnote` | UBL CreditNote | XRechnung 3.0 CVD | `BR-CL-13` information, `BR-CL-21` warning, `BR-CL-23` warning, `UBL-CR-646` fatal |
| `xrechnung-cii` | CII | XRechnung 3.0 | `BR-CL-21` warning, `BR-CL-23` warning, `CII-SR-452` fatal, `CII-SR-453` fatal, `CII-SR-454` fatal, `CII-SR-465` fatal, `CII-SR-466` fatal, `CII-SR-475` information, `CII-SR-476` information |
| `xrechnung-extension-cii` | CII | XRechnung 3.0 Extension | `BR-CL-10` information, `BR-CL-11` information, `BR-CL-21` information, `BR-CL-23` warning, `BR-CL-24` information, `BR-CL-25` information, `BR-CL-26` information, `CII-SR-452` fatal, `CII-SR-453` fatal, `CII-SR-454` fatal, `CII-SR-465` fatal, `CII-SR-466` fatal, `CII-SR-475` information, `CII-SR-476` information |
| `xrechnung-cvd-cii` | CII | XRechnung 3.0 CVD | `BR-CL-13` information, `BR-CL-21` warning, `BR-CL-23` warning, `CII-SR-452` fatal, `CII-SR-453` fatal, `CII-SR-454` fatal, `CII-SR-465` fatal, `CII-SR-466` fatal, `CII-SR-475` information, `CII-SR-476` information |

The configuration has no scenario for a UBL CreditNote of the extension profile, and this pack
no table. The flags of the artefacts stand for that combination.

`conformance/syntax/ledger.md` records what these tables come to over the conformance corpus
and the mutation set, and what the verdicts would be without them.

### Known defects and names (`knownDefects`, `profileNames` of `pack.json`)

Written by this project. `knownDefects` names `BR-AF-05` to `BR-AF-07` in the CII rule set, which
refuse IGIC at 0 % ([#533](https://github.com/ConnectingEurope/eInvoicing-EN16931/issues/533)).
`BR-CO-09` of 1.3.16 admits `EL`. `profileNames` is the same as in the newer release.

### What was left out

The XRechnung validator configuration archive holds 113 files, 5,696,701 bytes unpacked. The
pack takes from it the 2 XRechnung stylesheets and the 19 schema modules above. It does not
take as files:

- `scenarios.xml` and the scenario schema, which configure the KoSIT validator engine. This
  project selects the artefacts itself from the syntax and the customization identifier of the
  document, and takes from `scenarios.xml` only the levels recorded above;
- the report stylesheets and the report schema, which produce that engine's report format;
- the archive's own copy of the compiled CEN stylesheets, for the reason given above;
- the `CHANGELOG.md`, `README.md` and `docs/`, and the UBL and CII schema modules no invoice
  document imports.

The KoSIT validator engine is not part of the archive and is not used here. Not taken from the CEN release archives: the Schematron sources under `schematron/`, including
the preprocessed and abstract rule files, and the example instances under `examples/`.

## Why the artefacts are vendored rather than fetched

Neither a build nor a run resolves these files over the network. `git clone` followed by
`mvn verify` works offline, behind a proxy that does not know `github.com`, and in 5 years
when a release asset has moved. A digest in git is also the only form of "this is the
artefact that ran" that survives. A report names a pack and a release, and `SOURCES.md` says
exactly which bytes that was.

The obligations are the same either way. The self-contained jar of `esj-cli` distributes these
files whether the build downloaded them or found them here. Vendoring adds no licence condition
that redistribution did not already impose; it only makes the conditions visible in the tree.
The licences permit it: EUPL-1.2 and Apache-2.0 for the two Schematron sets, and the notices
of OASIS and UN/CEFACT for the schemas. Each notice asks to travel with the copy, so the
notices stand beside the files and in the `NOTICE` of this repository.

Running a stylesheet is not deriving from it. The Java in this repository executes these files
as data and translates no rule, expression or message from them into code. The project holds
that line, and so the EUPL of the CEN artefacts and the Apache-2.0 of this project sit side by
side without either reaching into the other.
