#!/usr/bin/env python3
"""Sends a bundle to Maven Central and waits for the verdict of the Portal.

  central-upload.py <bundle.zip> <deployment name>

The bundle is the one dist/maven-repository.py writes. It is uploaded once, for
publication as soon as it is validated (https://central.sonatype.org/publish/publish-portal-api/).
Nothing is uploaded twice: a deployment the Portal refuses ends the run with what the
Portal says, and so does an upload whose answer never came, because the Portal may
have it nevertheless.

The user token of the Portal is read from CENTRAL_USER and CENTRAL_PASSWORD, and
CENTRAL_URL names another host for a test.

Exit code 0: validated, and on its way to Maven Central. 1: refused, or no answer.

Needs Python 3.9. Copyright 2026 BSNSoft Solutions GmbH. Author: Christian Bürckert.
Licensed under the Apache License, Version 2.0.
"""

import base64
import json
import os
import pathlib
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid

URL = os.environ.get("CENTRAL_URL", "https://central.sonatype.com").rstrip("/")
PAUSE = float(os.environ.get("CENTRAL_PAUSE", "10"))
PATIENCE = 30 * 60


def fail(message):
    sys.exit(f"central-upload: {message}")


def say(message):
    print(f"central-upload: {message}", flush=True)


def post(path, query, token, body=b"", content_type=None, timeout=60):
    request = urllib.request.Request(
        f"{URL}/api/v1/publisher/{path}?{urllib.parse.urlencode(query)}", data=body, method="POST")
    request.add_header("Authorization", f"Bearer {token}")
    if content_type:
        request.add_header("Content-Type", content_type)
    with urllib.request.urlopen(request, timeout=timeout) as answer:
        return answer.read().decode("utf-8", "replace")


def upload(bundle, name, token):
    boundary = uuid.uuid4().hex
    body = b"".join((
        f"--{boundary}\r\nContent-Disposition: form-data; name=\"bundle\"; "
        "filename=\"central-bundle.zip\"\r\n"
        "Content-Type: application/octet-stream\r\n\r\n".encode(),
        bundle.read_bytes(),
        f"\r\n--{boundary}--\r\n".encode()))
    try:
        answer = post("upload", {"name": name, "publishingType": "AUTOMATIC"}, token, body,
                      f"multipart/form-data; boundary={boundary}", 600).strip()
    except urllib.error.HTTPError as error:
        fail(f"the upload was refused with HTTP {error.code}: "
             f"{error.read().decode('utf-8', 'replace').strip()[:2000]}")
    except OSError as error:
        fail(f"no answer to the upload ({error}); look for the deployment on the Portal "
             "before you start again")
    if not re.fullmatch(r"[0-9A-Za-z-]{8,64}", answer):
        fail(f"the upload was answered with no deployment id: {answer[:500]}")
    return answer


def verdict(deployment, token):
    """Asks until the deployment is validated or refused."""
    seen, silent, until = None, 0, time.monotonic() + PATIENCE
    while time.monotonic() < until:
        try:
            status = json.loads(post("status", {"id": deployment}, token))
            silent = 0
        except (OSError, ValueError) as error:
            silent += 1
            if silent == 10:
                fail(f"no status of deployment {deployment}: {error}")
            time.sleep(PAUSE)
            continue
        state = status.get("deploymentState")
        if state != seen:
            say(f"deployment {deployment}: {state}")
            seen = state
        if state == "FAILED":
            fail("the Portal refused the deployment: "
                 + json.dumps(status.get("errors"), ensure_ascii=False, indent=2))
        if state in ("PUBLISHING", "PUBLISHED"):
            return
        time.sleep(PAUSE)
    fail(f"deployment {deployment} is still {seen} after {PATIENCE // 60} minutes")


def main():
    if len(sys.argv) != 3 or sys.argv[1] in ("-h", "--help"):
        sys.exit(__doc__)
    bundle, name = pathlib.Path(sys.argv[1]), sys.argv[2]
    user, password = os.environ.get("CENTRAL_USER"), os.environ.get("CENTRAL_PASSWORD")
    if not user or not password:
        fail("CENTRAL_USER and CENTRAL_PASSWORD hold the user token of the Portal")
    if not bundle.is_file():
        fail(f"{bundle} is not a file")
    token = base64.b64encode(f"{user}:{password}".encode()).decode()
    deployment = upload(bundle, name, token)
    say(f"uploaded {name}, {bundle.stat().st_size / 1e6:.1f} MB, deployment {deployment}")
    verdict(deployment, token)


if __name__ == "__main__":
    main()
