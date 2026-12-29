#!/usr/bin/env python3
"""The Maven repository of the libraries at https://apt.bsnsoft.de/maven.

It lies under maven/ in the branch gh-pages, beside the apt and dnf repositories
(dist/repositories.sh), and holds the signed files of every version published from
1.4.0 on. publish.yml puts a version here first and then sends the same files to
Maven Central, so both serve the same bytes, and a version Maven Central does not
take yet can be used from here.

  maven-repository.py add <bundle.zip> <site> --key <fingerprint>
      Takes the bundle central-publishing-maven-plugin writes. Everything in it is
      checked before the site changes: each path is one of this group and of one
      version, which is no snapshot; each POM and jar has a signature by the key and
      the checksums it names. The public key is read from bsnsoft-esj.gpg at the root
      of the site; the fingerprint decides. A published version is never replaced: a
      bundle with the same jars and POMs changes nothing, one with others is refused.

  maven-repository.py index <site>
      Writes maven-metadata.xml of every module from the versions present. add does
      it too; run it after versions were deleted by hand.

  maven-repository.py bundle <site> <version> <out.zip>
      Writes the bundle for Maven Central from the files published here: POMs, jars,
      signatures, MD5 and SHA-1. Maven Central counts files against a monthly limit
      and requires no other checksum.

Needs Python 3.9 and, for add, gpg. Copyright 2026 BSNSoft Solutions GmbH. Author:
Christian Bürckert. Licensed under the Apache License, Version 2.0.
"""

import argparse
import datetime
import hashlib
import pathlib
import re
import subprocess
import sys
import tempfile
import zipfile

GROUP = "de/bsnsoft/esj"
VERSION = r"[0-9]+\.[0-9]+\.[0-9]+(?:-[0-9A-Za-z.]+)?"
ENTRY = re.compile(
    rf"{GROUP}/(?P<artifact>[a-z0-9][a-z0-9-]*)/(?P<version>{VERSION})/"
    r"(?P<file>(?P=artifact)-(?P=version)(?:\.pom|(?:-sources|-javadoc)?\.jar))"
    r"(?P<beside>\.asc|\.md5|\.sha1|\.sha256|\.sha512)?")
CHECKSUMS = ("md5", "sha1", "sha256", "sha512")
MAX_BYTES = 200_000_000


def fail(message):
    sys.exit(f"maven-repository: {message}")


def say(message):
    print(f"maven-repository: {message}")


def read_bundle(path):
    """The files of the bundle by their path, every path and checksum checked."""
    files, versions = {}, set()
    with zipfile.ZipFile(path) as bundle:
        entries = [entry for entry in bundle.infolist() if not entry.is_dir()]
        if sum(entry.file_size for entry in entries) > MAX_BYTES:
            fail(f"{path} unpacks to more than {MAX_BYTES} bytes")
        for entry in entries:
            match = ENTRY.fullmatch(entry.filename)
            if not match or match["version"].endswith("-SNAPSHOT"):
                fail(f"{entry.filename!r} is no file of a release of {GROUP}")
            if entry.filename in files:
                fail(f"{entry.filename} is in the bundle twice")
            versions.add(match["version"])
            files[entry.filename] = bundle.read(entry)
    if len(versions) != 1:
        fail(f"a bundle carries one version, not {sorted(versions)}")
    published = [name for name in files if ENTRY.fullmatch(name)["beside"] is None]
    for name in published:
        for beside in ("asc", "md5", "sha1"):
            if f"{name}.{beside}" not in files:
                fail(f"{name} has no .{beside}")
    for name in files:
        beside = ENTRY.fullmatch(name)["beside"]
        if beside and name[:-len(beside)] not in files:
            fail(f"{name} belongs to no file of the bundle")
        if beside and beside[1:] in CHECKSUMS:
            digest = hashlib.new(beside[1:], files[name[:-len(beside)]]).hexdigest()
            if files[name].decode("ascii", "replace").strip().lower() != digest:
                fail(f"{name} does not match its file")
    folders = {name.rpartition("/")[0] for name in published}
    for folder in folders:
        stem = "/".join((folder, "-".join(folder.split("/")[-2:])))
        if f"{stem}.pom" not in files:
            fail(f"{folder} has no POM")
        if f"{stem}.jar" in files:
            for classifier in ("sources", "javadoc"):
                if f"{stem}-{classifier}.jar" not in files:
                    fail(f"{folder} has no {classifier} jar")
    return versions.pop(), files, sorted(published)


def check_signatures(files, published, public_key, fingerprint):
    """Every POM and jar carries a good signature by the key of that fingerprint."""
    wanted = fingerprint.replace(" ", "").upper()
    if not re.fullmatch(r"[0-9A-F]{40}", wanted):
        fail("--key takes the full fingerprint, 40 hexadecimal digits")
    if not public_key.is_file():
        fail(f"no public key at {public_key}")
    # A short path: gpg-agent puts its socket into the home.
    with tempfile.TemporaryDirectory(prefix="mvnr") as work:
        home = pathlib.Path(work, "gpg")
        home.mkdir(mode=0o700)
        gpg = ["gpg", "--batch", "--no-autostart", "--homedir", str(home), "--status-fd", "1"]
        done = subprocess.run([*gpg, "--import", str(public_key)], capture_output=True, text=True)
        if done.returncode:
            fail(f"gpg does not read {public_key}: {done.stderr.strip()}")
        signed, signature = pathlib.Path(work, "file"), pathlib.Path(work, "file.asc")
        for name in published:
            signed.write_bytes(files[name])
            signature.write_bytes(files[f"{name}.asc"])
            done = subprocess.run([*gpg, "--verify", str(signature), str(signed)],
                                  capture_output=True, text=True)
            # VALIDSIG ends with the fingerprint of the primary key.
            keys = [line.split()[-1] for line in done.stdout.splitlines()
                    if line.startswith("[GNUPG:] VALIDSIG ")]
            if done.returncode or keys != [wanted]:
                fail(f"{name} is not signed by {wanted}: {done.stderr.strip()}")


def order(version):
    """Sorts 1.0.0-rc.2 before 1.0.0-rc.10 and both before 1.0.0."""
    base, _, candidate = version.partition("-")
    parts = [(0, int(part), "") if part.isdigit() else (1, 0, part)
             for part in candidate.split(".")]
    return [int(part) for part in base.split(".")], not candidate, parts


def write_index(root):
    """maven-metadata.xml of every module, from the versions present."""
    now = datetime.datetime.now(datetime.timezone.utc).strftime("%Y%m%d%H%M%S")
    for module in sorted(path for path in (root / GROUP).glob("*") if path.is_dir()):
        versions = sorted((path.name for path in module.iterdir()
                           if (path / f"{module.name}-{path.name}.pom").is_file()), key=order)
        target = module / "maven-metadata.xml"
        if not versions:
            fail(f"{module} holds no version; delete the directory")
        releases = [version for version in versions if "-" not in version]
        lines = "\n".join(f"      <version>{version}</version>" for version in versions)
        head = f"""<?xml version="1.0" encoding="UTF-8"?>
<metadata>
  <groupId>{GROUP.replace("/", ".")}</groupId>
  <artifactId>{module.name}</artifactId>
  <versioning>
    <latest>{versions[-1]}</latest>
    <release>{(releases or versions)[-1]}</release>
    <versions>
{lines}
    </versions>
"""
        if target.is_file() and target.read_text("utf-8").startswith(head):
            continue
        text = f"{head}    <lastUpdated>{now}</lastUpdated>\n  </versioning>\n</metadata>\n"
        target.write_text(text, "utf-8")
        for name in ("md5", "sha1"):
            digest = hashlib.new(name, text.encode("utf-8")).hexdigest()
            target.with_name(f"{target.name}.{name}").write_text(digest, "ascii")


def add(bundle, site, key):
    version, files, published = read_bundle(bundle)
    check_signatures(files, published, site / "bsnsoft-esj.gpg", key)
    root = site / "maven"
    present = sorted(path.relative_to(root).as_posix()
                     for path in (root / GROUP).glob(f"*/{version}/*")
                     if path.suffix in (".pom", ".jar"))
    if present:
        changed = [name for name in published
                   if name not in present or (root / name).read_bytes() != files[name]]
        if changed or present != published:
            fail(f"{version} is published with other contents, and a published version is never "
                 f"replaced: {', '.join(changed or sorted(set(present) - set(published)))}")
        say(f"{version} is there already")
    else:
        for name, content in files.items():
            target = root / name
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_bytes(content)
        say(f"{version} added: {len(files)} files, "
            f"{sum(map(len, files.values())) / 1e6:.1f} MB")
    write_index(root)


def write_bundle(site, version, out):
    if not re.fullmatch(VERSION, version) or version.endswith("-SNAPSHOT"):
        fail(f"{version!r} is no version of a release")
    root = site / "maven"
    names = []
    for path in sorted((root / GROUP).glob(f"*/{version}/*")):
        name = path.relative_to(root).as_posix()
        match = ENTRY.fullmatch(name)
        if not match:
            fail(f"{name} is no file of a release")
        if match["beside"] not in (".sha256", ".sha512"):
            names.append(name)
    if not names:
        fail(f"{version} is not in the repository")
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as bundle:
        for name in names:
            bundle.writestr(zipfile.ZipInfo(name), (root / name).read_bytes(),
                            zipfile.ZIP_DEFLATED)
    # What is sent is read back under the rules a bundle is taken in by.
    read_bundle(out)
    say(f"{version}: {len(names)} files in {out}")


def main():
    parser = argparse.ArgumentParser(
        description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    commands = parser.add_subparsers(dest="command", required=True)
    command = commands.add_parser("add")
    command.add_argument("bundle", type=pathlib.Path)
    command.add_argument("site", type=pathlib.Path)
    command.add_argument("--key", required=True)
    command = commands.add_parser("index")
    command.add_argument("site", type=pathlib.Path)
    command = commands.add_parser("bundle")
    command.add_argument("site", type=pathlib.Path)
    command.add_argument("version")
    command.add_argument("out", type=pathlib.Path)
    given = parser.parse_args()
    if not given.site.is_dir():
        fail(f"{given.site} is not a directory")
    if given.command == "add":
        add(given.bundle, given.site, given.key)
    elif given.command == "index":
        write_index(given.site / "maven")
    else:
        write_bundle(given.site, given.version, given.out)


if __name__ == "__main__":
    main()
