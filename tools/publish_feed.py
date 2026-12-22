#!/usr/bin/env python3
"""Put an encrypted feed payload where the site serves it.

The feed is one plain file, by default pages-base/feed/index.txt, published as
https://vanipy.com/tindak/feed/index.txt by the "publish site" workflow (that
workflow republishes whenever a push touches pages-base/). The file holds a
single line, IFW1.<payload>, and nothing else. It is ciphertext for one paired
phone; the plaintext feed and the private key never come near this repository.

Usage, from the repository root:

    python3 tools/encrypt_feed.py PUBKEY_B64URL < feed.json | python3 tools/publish_feed.py

That runs the existing encryptor (which stamps a fresh generated_at, so the
phone accepts the new list) and writes its output straight into the site.

    python3 tools/publish_feed.py --check

checks the committed file instead of writing it: exactly one payload, no
plaintext, nothing appended. The publish-site workflow runs this before it
deploys, so a plaintext feed committed by mistake stops the deploy.

For another person's repository and host, two options move the file and change
the address the script reports; nothing else changes:

    python3 tools/publish_feed.py --out site/feed/index.txt \
        --url https://example.com/feed/index.txt

Before the first real publish the file holds IFW0.awaiting-pairing, which the
app already understands as "your list has not been published yet"; write it on
purpose with --awaiting-pairing.

Only the payload is written. Nothing here reads or prints the plaintext.
"""
import re
import sys
from pathlib import Path

DEFAULT_PATH = Path("pages-base/feed/index.txt")
URL = "https://vanipy.com/tindak/feed/index.txt"
AWAITING = "IFW0.awaiting-pairing"
# 40+ base64url characters is the reader's own minimum; the real payload is ~30 KB.
PAYLOAD = re.compile(r"^IFW1\.[A-Za-z0-9_-]{40,}$")
MAX_BYTES = 4 * 1024 * 1024  # the app refuses a body larger than this


def fail(message):
    sys.stderr.write("publish_feed: %s\n" % message)
    raise SystemExit(1)


def as_payload(text, source):
    """Return the one payload line in text, refusing anything that is not just that."""
    stripped = text.strip()
    if not stripped:
        fail("no payload on %s" % source)
    if "\n" in stripped or "\r" in stripped:
        fail("%s holds more than one line; the feed file is one payload and nothing else" % source)
    if stripped == AWAITING:
        return stripped
    if stripped.startswith("IFW0."):
        fail("%s is an IFW0 placeholder other than %s" % (source, AWAITING))
    if not stripped.startswith("IFW1."):
        # The encryptor prints the bare payload; the file needs the prefix.
        if "{" in stripped or '"' in stripped or "sections" in stripped:
            fail("%s looks like plaintext feed JSON, not ciphertext; refusing to publish it" % source)
        stripped = "IFW1." + stripped
    if not PAYLOAD.match(stripped):
        fail("%s is not a single IFW1 payload (base64url characters only)" % source)
    if len(stripped) > MAX_BYTES:
        fail("%s is larger than the reader's %d-byte body limit" % (source, MAX_BYTES))
    return stripped


def address(url, explicit_path):
    """The address to report: the one given, this repository's own, or an honest stand-in.

    A file written or checked at a path someone named may belong to another repository and
    another host, so this repository's address is never printed for it: that would send the
    reader to a feed that is not theirs. The real address is always available with --url.
    """
    if url:
        return url
    if explicit_path:
        return "the address you serve it at"
    return URL


def check(path, url, explicit_path):
    if not path.exists():
        fail("%s is missing; publish a feed first" % path)
    payload = as_payload(path.read_text(encoding="utf-8"), str(path))
    state = "awaiting-pairing placeholder" if payload == AWAITING else "one IFW1 payload"
    sys.stdout.write("publish_feed: %s holds %s (%d bytes) served at %s\n"
                     % (path, state, len(payload), address(url, explicit_path)))
    return 0


def write(path, url, allow_awaiting, explicit_path):
    if allow_awaiting:
        # The flag names the file's content, so stdin is not consulted and the
        # placeholder cannot be written by accident.
        payload = AWAITING
    else:
        payload = as_payload(sys.stdin.read(), "stdin")
        if payload == AWAITING:
            fail("stdin is the awaiting-pairing placeholder; pass --awaiting-pairing to write that on purpose")
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(payload + "\n", encoding="utf-8")
    sys.stdout.write("publish_feed: wrote %s (%d bytes)\n"
                     "  served at %s after the site republishes\n"
                     "  commit and push %s, then wait for the publish run\n"
                     "  (GitHub Pages caches for up to 10 minutes, so the phone may need two syncs)\n"
                     % (path, len(payload) + 1, address(url, explicit_path), path))
    return 0


def parse(argv):
    """Read the small flag set by hand so the old forms keep working unchanged."""
    opts = {"check": False, "awaiting": False, "out": None, "url": None, "path": None}
    rest = argv[1:]
    index = 0
    while index < len(rest):
        arg = rest[index]
        if arg == "--check":
            opts["check"] = True
        elif arg == "--awaiting-pairing":
            opts["awaiting"] = True
        elif arg in ("--out", "--url"):
            if index + 1 >= len(rest):
                fail("%s needs a value" % arg)
            opts[arg[2:]] = rest[index + 1]
            index += 1
        elif arg.startswith("--out=") or arg.startswith("--url="):
            key, value = arg[2:].split("=", 1)
            opts[key] = value
        elif arg.startswith("-"):
            fail("unknown option %s" % arg)
        else:
            if opts["path"] is not None:
                fail("unexpected extra argument %s" % arg)
            opts["path"] = arg
        index += 1
    return opts


def main(argv):
    opts = parse(argv)
    explicit_path = opts["path"] is not None or opts["out"] is not None
    url = opts["url"]
    if opts["check"]:
        return check(Path(opts["path"] or opts["out"] or DEFAULT_PATH), url, explicit_path)
    if opts["path"]:
        fail("usage: publish_feed.py [--check [PATH]] [--out PATH] [--url URL] "
             "[--awaiting-pairing] (payload on stdin)")
    path = Path(opts["out"] or DEFAULT_PATH)
    return write(path, url, opts["awaiting"], explicit_path)


if __name__ == "__main__":
    sys.exit(main(sys.argv))
