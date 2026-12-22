#!/usr/bin/env python3
"""Tests for tools/publish_feed.py, the script that writes the site's feed file.

Run from the repository root:

    python3 -m unittest tools/test_publish_feed.py

The round-trip tests need the `cryptography` package, the same one the encryptor
needs. Without it those two are skipped and the rest still run.
"""
import base64
import io
import json
import os
import subprocess
import sys
import tempfile
import unittest
from contextlib import redirect_stdout
from pathlib import Path

TOOLS = Path(__file__).resolve().parent
sys.path.insert(0, str(TOOLS))
import publish_feed  # noqa: E402

BODY = "A" * 64
ONE = "IFW1." + BODY


def publish(args, stdin_text=""):
    """Run publish_feed.main() with argv and stdin replaced, returning (code, stdout)."""
    saved = sys.stdin
    sys.stdin = io.StringIO(stdin_text)
    out = io.StringIO()
    try:
        with redirect_stdout(out):
            code = publish_feed.main(["publish_feed.py"] + args)
    finally:
        sys.stdin = saved
    return code, out.getvalue()


def run(args, stdin_text="", pubkey=None):
    """Publish a payload. With a pubkey, encrypt the plaintext first, as a person would."""
    if pubkey is None:
        return publish(args, stdin_text)
    encrypt = subprocess.run([sys.executable, str(TOOLS / "encrypt_feed.py"), pubkey],
                             input=stdin_text.encode(), capture_output=True, check=True)
    return publish(args, encrypt.stdout.decode())


class AsPayload(unittest.TestCase):
    def test_accepts_one_payload(self):
        self.assertEqual(publish_feed.as_payload(ONE + "\n", "t"), ONE)

    def test_adds_the_prefix_to_a_bare_payload(self):
        self.assertEqual(publish_feed.as_payload(BODY, "t"), ONE)

    def test_accepts_the_awaiting_placeholder(self):
        self.assertEqual(publish_feed.as_payload(publish_feed.AWAITING, "t"), publish_feed.AWAITING)

    def test_refuses_two_lines(self):
        with self.assertRaises(SystemExit):
            publish_feed.as_payload(ONE + "\n" + ONE, "t")

    def test_refuses_appended_bytes(self):
        with self.assertRaises(SystemExit):
            publish_feed.as_payload(ONE + "\nnot a payload", "t")

    def test_refuses_plaintext_feed(self):
        with self.assertRaises(SystemExit):
            publish_feed.as_payload('{"generated_at":"2026-01-01T00:00:00Z","sections":[]}', "t")

    def test_refuses_another_placeholder(self):
        with self.assertRaises(SystemExit):
            publish_feed.as_payload("IFW0.something-else", "t")

    def test_refuses_non_base64_characters(self):
        with self.assertRaises(SystemExit):
            publish_feed.as_payload(ONE + "!", "t")

    def test_refuses_an_empty_file(self):
        with self.assertRaises(SystemExit):
            publish_feed.as_payload("   \n", "t")

    def test_refuses_a_body_over_the_reader_limit(self):
        with self.assertRaises(SystemExit):
            publish_feed.as_payload("IFW1." + "A" * (publish_feed.MAX_BYTES + 1), "t")


class Writing(unittest.TestCase):
    def setUp(self):
        self.dir = tempfile.TemporaryDirectory()
        self.addCleanup(self.dir.cleanup)
        self.path = Path(self.dir.name) / "feed" / "index.txt"

    def test_writes_one_line_with_a_newline(self):
        code, out = run(["--out", str(self.path)], ONE)
        self.assertEqual(code, 0)
        self.assertEqual(self.path.read_text(encoding="utf-8"), ONE + "\n")
        self.assertIn(str(self.path), out)

    def test_creates_the_folder_it_writes_into(self):
        run(["--out", str(self.path)], ONE)
        self.assertTrue(self.path.parent.is_dir())

    def test_reports_the_address_it_was_given(self):
        _, out = run(["--out", str(self.path), "--url", "https://example.com/feed/index.txt"], ONE)
        self.assertIn("https://example.com/feed/index.txt", out)

    def test_a_bare_run_reports_this_repository_s_address(self):
        # With no path of its own named, the file is this repository's and so is the address.
        here = os.getcwd()
        with tempfile.TemporaryDirectory() as cwd:
            try:
                os.chdir(cwd)
                _, out = run([], ONE)
                self.assertIn(publish_feed.URL, out)
                self.assertTrue(Path(publish_feed.DEFAULT_PATH).is_file())
            finally:
                os.chdir(here)

    def test_another_repository_s_file_is_not_given_this_address(self):
        # A file written for someone else's host used to report this repository's address, which
        # sends the reader to a feed that is not theirs.
        _, out = run(["--out", str(self.path)], ONE)
        self.assertNotIn(publish_feed.URL, out)
        self.assertIn("the address you serve it at", out)

    def test_accepts_the_equals_form_of_a_flag(self):
        _, out = run(["--out=" + str(self.path), "--url=https://example.com/x"], ONE)
        self.assertIn("https://example.com/x", out)
        self.assertTrue(self.path.is_file())

    def test_writes_the_placeholder_on_purpose(self):
        code, _ = run(["--out", str(self.path), "--awaiting-pairing"], "")
        self.assertEqual(code, 0)
        self.assertEqual(self.path.read_text(encoding="utf-8"), publish_feed.AWAITING + "\n")

    def test_the_placeholder_flag_wins_over_stdin(self):
        run(["--out", str(self.path), "--awaiting-pairing"], ONE)
        self.assertEqual(self.path.read_text(encoding="utf-8"), publish_feed.AWAITING + "\n")

    def test_refuses_the_placeholder_by_accident(self):
        with self.assertRaises(SystemExit):
            run(["--out", str(self.path)], publish_feed.AWAITING)
        self.assertFalse(self.path.exists())

    def test_refuses_plaintext_and_leaves_no_file(self):
        with self.assertRaises(SystemExit):
            run(["--out", str(self.path)], '{"sections": []}')
        self.assertFalse(self.path.exists())

    def test_refuses_a_bare_path_argument_for_writing(self):
        with self.assertRaises(SystemExit):
            run([str(self.path)], ONE)

    def test_refuses_an_unknown_flag(self):
        with self.assertRaises(SystemExit):
            run(["--force"], ONE)

    def test_refuses_a_flag_with_no_value(self):
        with self.assertRaises(SystemExit):
            run(["--out"], ONE)


class Checking(unittest.TestCase):
    def setUp(self):
        self.dir = tempfile.TemporaryDirectory()
        self.addCleanup(self.dir.cleanup)
        self.path = Path(self.dir.name) / "index.txt"

    def test_check_reads_the_file_it_is_given(self):
        self.path.write_text(ONE + "\n", encoding="utf-8")
        code, out = run(["--check", str(self.path)])
        self.assertEqual(code, 0)
        self.assertIn("one IFW1 payload", out)
        self.assertIn(str(self.path), out)

    def test_check_reports_the_placeholder_as_such(self):
        self.path.write_text(publish_feed.AWAITING + "\n", encoding="utf-8")
        _, out = run(["--check", str(self.path)])
        self.assertIn("awaiting-pairing placeholder", out)

    def test_check_accepts_the_out_path_instead(self):
        self.path.write_text(ONE + "\n", encoding="utf-8")
        code, _ = run(["--check", "--out", str(self.path)])
        self.assertEqual(code, 0)

    def test_check_fails_on_a_missing_file(self):
        with self.assertRaises(SystemExit):
            run(["--check", str(self.path)])

    def test_check_fails_on_plaintext(self):
        self.path.write_text('{"sections": []}', encoding="utf-8")
        with self.assertRaises(SystemExit):
            run(["--check", str(self.path)])


try:
    from cryptography.hazmat.primitives import hashes, serialization
    from cryptography.hazmat.primitives.asymmetric import ec
    from cryptography.hazmat.primitives.ciphers.aead import AESGCM
    from cryptography.hazmat.primitives.kdf.hkdf import HKDF
    HAVE_CRYPTO = True
except ImportError:  # pragma: no cover - only on a box without the package
    HAVE_CRYPTO = False


def b64url(raw):
    return base64.urlsafe_b64encode(raw).decode().rstrip("=")


def phone_keypair():
    phone = ec.generate_private_key(ec.SECP256R1())
    pubkey = b64url(phone.public_key().public_bytes(
        serialization.Encoding.DER, serialization.PublicFormat.SubjectPublicKeyInfo))
    return phone, pubkey


def open_payload(payload, phone):
    """Decrypt the way the app does, so the test proves the format, not just the file."""
    body = payload[len("IFW1."):]
    raw = base64.urlsafe_b64decode(body + "=" * (-len(body) % 4))
    point, nonce, ciphertext = raw[:65], raw[65:77], raw[77:]
    ephemeral = ec.EllipticCurvePublicKey.from_encoded_point(ec.SECP256R1(), point)
    shared = phone.exchange(ec.ECDH(), ephemeral)
    key = HKDF(algorithm=hashes.SHA256(), length=32, salt=b"\x00" * 32,
               info=b"instinct-widget-feed-v1").derive(shared)
    return AESGCM(key).decrypt(nonce, ciphertext, None)


@unittest.skipUnless(HAVE_CRYPTO, "needs the cryptography package, the encryptor's own dependency")
class RoundTrip(unittest.TestCase):
    def setUp(self):
        self.dir = tempfile.TemporaryDirectory()
        self.addCleanup(self.dir.cleanup)
        self.path = Path(self.dir.name) / "feed" / "index.txt"
        self.phone, self.pubkey = phone_keypair()

    def test_the_written_file_opens_with_the_phone_key(self):
        sections = [{"id": "today", "items": [{"id": "a", "title": "Water the plants"}]}]
        plaintext = json.dumps({"generated_at": "2026-01-01T00:00:00Z", "sections": sections})
        code, _ = run(["--out", str(self.path)], plaintext, pubkey=self.pubkey)
        self.assertEqual(code, 0)
        payload = self.path.read_text(encoding="utf-8").strip()
        self.assertTrue(payload.startswith("IFW1."))
        opened = json.loads(open_payload(payload, self.phone))
        self.assertEqual(opened["sections"], sections)
        self.assertNotEqual(opened["generated_at"], "2026-01-01T00:00:00Z",
                            "the encryptor stamps a fresh generation time")

    def test_the_stamped_generated_at_replaces_an_old_one(self):
        run(["--out", str(self.path)], '{"generated_at":"1999-01-01T00:00:00Z","sections":[]}',
            pubkey=self.pubkey)
        opened = open_payload(self.path.read_text(encoding="utf-8").strip(), self.phone).decode()
        self.assertNotIn("1999-01-01", opened)
        self.assertIn('"generated_at"', opened)

    def test_a_second_key_cannot_open_it(self):
        run(["--out", str(self.path)], '{"sections":[]}', pubkey=self.pubkey)
        other, _ = phone_keypair()
        with self.assertRaises(Exception):
            open_payload(self.path.read_text(encoding="utf-8").strip(), other)


if __name__ == "__main__":
    unittest.main()
