#!/usr/bin/env python3
"""Tests of dist/maven-repository.py and dist/central-upload.py, with a throwaway key
and a stand-in for the Portal on this machine. Nothing leaves it.

  python3 dist/maven-repository-test.py

Needs Python 3.9 and gpg. Copyright 2026 BSNSoft Solutions GmbH. Author: Christian
Bürckert. Licensed under the Apache License, Version 2.0.
"""

import hashlib
import http.server
import json
import os
import pathlib
import re
import subprocess
import sys
import tempfile
import threading
import unittest
import xml.etree.ElementTree as xml
import zipfile

HERE = pathlib.Path(__file__).resolve().parent
GROUP = "de/bsnsoft/esj"


def run(script, *arguments, **environment):
    return subprocess.run([sys.executable, str(HERE / script), *map(str, arguments)],
                          capture_output=True, text=True, env={**os.environ, **environment})


class Key:
    """An ed25519 key without a passphrase, in a keyring of its own."""

    def __init__(self, home, name):
        home.mkdir(mode=0o700)
        self.gpg = ["gpg", "--batch", "--homedir", str(home)]
        self.home = home
        subprocess.run([*self.gpg, "--quiet", "--passphrase", "", "--quick-gen-key",
                        f"{name} <{name}@example.invalid>", "ed25519", "sign", "1d"],
                       check=True, capture_output=True)
        listing = subprocess.run([*self.gpg, "--with-colons", "--list-keys"],
                                 check=True, capture_output=True, text=True).stdout
        self.fingerprint = re.search(r"^fpr:+([0-9A-F]{40}):", listing, re.M)[1]

    def public(self):
        return subprocess.run([*self.gpg, "--export"], check=True, capture_output=True).stdout

    def sign(self, content):
        return subprocess.run([*self.gpg, "--armor", "--detach-sign"], input=content,
                              check=True, capture_output=True).stdout

    def close(self):
        subprocess.run(["gpgconf", "--homedir", str(self.home), "--kill", "gpg-agent"],
                       capture_output=True)


class RepositoryTest(unittest.TestCase):

    @classmethod
    def setUpClass(cls):
        # A short path: the socket of gpg-agent lies in the home of a key.
        cls.work = tempfile.TemporaryDirectory(prefix="mvnt", dir="/tmp")
        root = pathlib.Path(cls.work.name)
        cls.key, cls.other = Key(root / "a", "release"), Key(root / "b", "other")

    @classmethod
    def tearDownClass(cls):
        cls.key.close()
        cls.other.close()
        cls.work.cleanup()

    def setUp(self):
        self.root = pathlib.Path(tempfile.mkdtemp(dir=self.work.name))
        self.site = self.root / "site"
        self.site.mkdir()
        (self.site / "bsnsoft-esj.gpg").write_bytes(self.key.public())
        (self.site / "CNAME").write_text("apt.example.invalid\n")

    def files(self, version, key=None, text="one"):
        """The files of a release of one library and the bill of materials."""
        primary = {f"{GROUP}/esj-bom/{version}/esj-bom-{version}.pom": b"<project/>"}
        stem = f"{GROUP}/esj-core/{version}/esj-core-{version}"
        for tail in (".pom", ".jar", "-sources.jar", "-javadoc.jar"):
            primary[stem + tail] = f"{text} {version} {tail}".encode()
        files = {}
        for name, content in primary.items():
            files[name] = content
            files[f"{name}.asc"] = (key or self.key).sign(content)
            for checksum in ("md5", "sha1", "sha512"):
                files[f"{name}.{checksum}"] = hashlib.new(checksum, content).hexdigest().encode()
        return files

    def bundle(self, files):
        path = self.root / f"bundle-{len(list(self.root.iterdir()))}.zip"
        with zipfile.ZipFile(path, "w") as out:
            for name, content in files.items():
                out.writestr(name, content)
        return path

    def add(self, files, key=None):
        return run("maven-repository.py", "add", self.bundle(files), self.site,
                   "--key", key or self.key.fingerprint)

    def state(self):
        return {path.relative_to(self.site).as_posix(): path.read_bytes()
                for path in self.site.rglob("*") if path.is_file()}

    def refused(self, files, reason, key=None):
        before = self.state()
        done = self.add(files, key)
        self.assertEqual(1, done.returncode, done.stdout + done.stderr)
        self.assertIn(reason, done.stderr)
        self.assertEqual(before, self.state(), "a refused bundle leaves the site as it was")

    def test_a_version_is_added_once_and_never_replaced(self):
        files = self.files("1.4.0")
        done = self.add(files)
        self.assertEqual(0, done.returncode, done.stderr)
        state = self.state()
        for name, content in files.items():
            self.assertEqual(content, state[f"maven/{name}"])
        self.assertEqual(b"apt.example.invalid\n", state["CNAME"])

        # The same jars signed again, as a second build of the tag makes them.
        done = self.add(self.files("1.4.0"))
        self.assertEqual(0, done.returncode, done.stderr)
        self.assertIn("there already", done.stdout)
        self.assertEqual(state, self.state())

        self.refused(self.files("1.4.0", text="two"), "never replaced")
        self.refused({name: content for name, content in self.files("1.4.0").items()
                      if "esj-bom" not in name}, "never replaced")

    def test_the_index_names_every_version_in_order(self):
        for version in ("1.10.0", "1.4.0", "2.0.0-rc.10", "2.0.0-rc.2"):
            self.assertEqual(0, self.add(self.files(version)).returncode)
        path = self.site / "maven" / GROUP / "esj-core" / "maven-metadata.xml"
        index = xml.parse(path).getroot()
        self.assertEqual(["1.4.0", "1.10.0", "2.0.0-rc.2", "2.0.0-rc.10"],
                         [version.text for version in index.iter("version")])
        self.assertEqual("de.bsnsoft.esj", index.findtext("groupId"))
        self.assertEqual("2.0.0-rc.10", index.findtext("versioning/latest"))
        self.assertEqual("1.10.0", index.findtext("versioning/release"))
        self.assertEqual(hashlib.sha1(path.read_bytes()).hexdigest(),
                         path.with_name("maven-metadata.xml.sha1").read_text())

    def test_what_is_no_signed_release_is_refused(self):
        files = self.files("1.4.0")
        jar = f"{GROUP}/esj-core/1.4.0/esj-core-1.4.0.jar"
        self.refused(self.files("1.4.0", key=self.other), "is not signed by")
        self.refused(files, "is not signed by", key=self.other.fingerprint)
        self.refused(files, "full fingerprint", key=self.key.fingerprint[-16:])
        tampered = {**files, jar: b"other"}
        for checksum in ("md5", "sha1", "sha512"):
            tampered[f"{jar}.{checksum}"] = hashlib.new(checksum, b"other").hexdigest().encode()
        self.refused(tampered, "is not signed by")
        self.refused({**files, f"{jar}.sha1": b"0" * 40}, "does not match")
        self.refused({name: files[name] for name in files if name != f"{jar}.asc"}, "has no .asc")
        self.refused({name: files[name] for name in files if "-javadoc" not in name},
                     "has no javadoc jar")
        self.refused(self.files("1.4.1-SNAPSHOT"), "is no file of a release")
        self.refused({**files, **self.files("1.4.1")}, "one version")
        for name in (f"{GROUP}/../../index.html", "/index.html", "org/example/a/1.0.0/a-1.0.0.jar",
                     f"{GROUP}/esj-core/1.4.0/run.sh", f"{GROUP}/esj-core/1.4.0/esj-core-1.4.1.jar"):
            self.refused({**files, name: b"x"}, "is no file of a release")

    def test_maven_central_is_sent_the_published_files(self):
        self.add(self.files("1.3.0"))
        self.add(self.files("1.4.0"))
        out = self.root / "central.zip"
        done = run("maven-repository.py", "bundle", self.site, "1.4.0", out)
        self.assertEqual(0, done.returncode, done.stderr)
        state = self.state()
        with zipfile.ZipFile(out) as bundle:
            # Five files, each with its signature and the two required checksums.
            self.assertEqual(20, len(bundle.namelist()))
            for name in bundle.namelist():
                self.assertIn("/1.4.0/", name)
                self.assertEqual(state[f"maven/{name}"], bundle.read(name))
        done = run("maven-repository.py", "bundle", self.site, "1.5.0", self.root / "no.zip")
        self.assertEqual(1, done.returncode)
        self.assertIn("not in the repository", done.stderr)


class Portal(http.server.BaseHTTPRequestHandler):
    """Answers as https://central.sonatype.org/publish/publish-portal-api/ describes."""

    def do_POST(self):
        server = self.server
        body = self.rfile.read(int(self.headers["Content-Length"]))
        server.requests.append((self.path, self.headers["Authorization"], body))
        if self.path.startswith("/api/v1/publisher/upload?"):
            code, answer = server.upload
        else:
            state = server.states.pop(0) if len(server.states) > 1 else server.states[0]
            code, answer = 200, json.dumps({"deploymentState": state, "errors": server.errors})
        self.send_response(code)
        self.end_headers()
        self.wfile.write(answer.encode())

    def log_message(self, *_):
        pass


class UploadTest(unittest.TestCase):
    ID = "28570f16-da32-4c14-bd2e-c1acc0782365"

    def send(self, upload=(201, ID), states=("PUBLISHED",), errors=None):
        with http.server.ThreadingHTTPServer(("127.0.0.1", 0), Portal) as server, \
                tempfile.TemporaryDirectory() as work:
            server.requests, server.upload = [], upload
            server.states, server.errors = list(states), errors or {}
            threading.Thread(target=server.serve_forever, daemon=True).start()
            bundle = pathlib.Path(work, "bundle.zip")
            bundle.write_bytes(b"PK\r\n--bytes")
            done = run("central-upload.py", bundle, "ESJ 1.4.0", CENTRAL_USER="user",
                       CENTRAL_PASSWORD="secret", CENTRAL_PAUSE="0.01",
                       CENTRAL_URL=f"http://127.0.0.1:{server.server_port}")
            server.shutdown()
        self.assertNotIn("secret", done.stdout + done.stderr)
        self.assertNotIn("dXNlcjpzZWNyZXQ=", done.stdout + done.stderr)
        return done, server.requests

    def test_a_validated_deployment_is_a_success(self):
        done, requests = self.send(states=("PENDING", "VALIDATING", "VALIDATED", "PUBLISHING"))
        self.assertEqual(0, done.returncode, done.stderr)
        path, token, body = requests[0]
        self.assertEqual("/api/v1/publisher/upload?name=ESJ+1.4.0&publishingType=AUTOMATIC", path)
        self.assertEqual("Bearer dXNlcjpzZWNyZXQ=", token)
        self.assertIn(b'name="bundle"; filename="central-bundle.zip"', body)
        self.assertIn(b"\r\n\r\nPK\r\n--bytes\r\n--", body)
        self.assertEqual(f"/api/v1/publisher/status?id={self.ID}", requests[1][0])
        self.assertEqual(5, len(requests))

    def test_a_refused_deployment_says_why_and_is_not_repeated(self):
        why = "Publishing blocked: your organization has reached its monthly file count limit."
        done, requests = self.send(states=("VALIDATING", "FAILED"), errors={"common": [why]})
        self.assertEqual(1, done.returncode)
        self.assertIn(why, done.stderr)
        self.assertEqual(1, sum("/upload?" in path for path, _, _ in requests))

    def test_a_refused_upload_is_not_repeated(self):
        for answer in ((401, "Invalid token"), (429, "Too many requests"), (200, "<html>")):
            done, requests = self.send(upload=answer)
            self.assertEqual(1, done.returncode)
            self.assertIn(answer[1], done.stderr)
            self.assertEqual(1, len(requests))


if __name__ == "__main__":
    unittest.main()
