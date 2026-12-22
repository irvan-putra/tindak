# A paired feed for another person's Instinct

This is for an Instinct that has to get a private list onto one phone, through a public site,
without an account, a server or a passphrase to type. It is the same shape this repository
uses for its own feed: one file of ciphertext on a static host, encrypted to a key the phone
made and never sent anywhere.

You do not need this repository's host, its Pages site or its owner. Copy two small scripts,
use your own repository and your own host, and the phone keeps the only key.

## What the other side supplies

1. **An app on the phone that reads the format.** For a reminder or todo list, the tindak app
   (`com.vanipy.tindak`) reads it. For a different kind of document, that app has to exist and
   implement the reader; `app/src/main/java/com/vanipy/tindak/Crypto.java` and
   `tools/encrypt_feed.py` are the two halves of the format, and both are small. The list app is
   released at <https://github.com/irvan-putra/tindak/releases>. tangkai's app
   is the same format carrying a different JSON document
   (<https://github.com/irvan-putra/tangkai>). tangkai also scaffolds that app for you:
   `tools/new_paired_app.py` copies it into a new repository under your package, label and feed
   address, and
   [docs/paired-app-for-another-instinct.md](https://github.com/irvan-putra/tangkai/blob/main/docs/paired-app-for-another-instinct.md)
   takes it from a JSON document to a signed APK.
2. **The public key from that app's pairing screen.** Base64url of an X.509 SubjectPublicKeyInfo
   for P-256, shown by the app with a copy button. It is not secret. The private half stays on
   the phone and never travels.
3. **A public https host for one static file.** Their own GitHub Pages site is enough. The phone
   refuses `http`, `file://` and an address without a host, so plain http is not an option even
   for a test.
4. **A repository to hold the ciphertext**, because the deploy reads it from there. Theirs, not
   yours.

## What this repository supplies

Two scripts and no keys:

- `tools/encrypt_feed.py PUBKEY_B64URL < feed.json` reads the plaintext on stdin, stamps a fresh
  `generated_at` in UTC, encrypts, and prints the bare payload. `tools/encrypt_feed.mjs` is the
  Node equivalent and does not stamp, so its caller must set the time.
- `tools/publish_feed.py` turns that output into the site file: `--out` picks the path, `--url`
  is the address printed back to you, and `--check` verifies a committed file instead of
  writing one.

Both are stdlib plus `cryptography` for the Python one. Copy them into the other repository's
`tools/` and run them from its root.

Always pass `--out` and `--url`. With no arguments the publisher writes this repository's own
path and names this repository's address, which are not yours.

## Steps

Two things come first. The phone has to exist and show its public key, because the key is what
the file is encrypted to; and the publisher needs `cryptography`:

```sh
pip install cryptography
```

The path in the commands is the file your deploy publishes, whatever directory that is:
`pages-base/feed/index.txt` in this repository, `site/feed/index.txt` in the scaffold.

```sh
# 1. in the other person's repository, with the two scripts in tools/
#    plaintext on stdin, one file out, the address it will be served at
python3 tools/encrypt_feed.py "$PUBKEY_B64URL" < feed.json \
  | python3 tools/publish_feed.py --out pages-base/feed/index.txt \
      --url https://example.com/feed/index.txt

# 2. verify the committed file: one payload, nothing appended
#    --url is what makes the line it prints name your address; without it the script says
#    "the address you serve it at" rather than guessing
python3 tools/publish_feed.py --check pages-base/feed/index.txt \
  --url https://example.com/feed/index.txt

# 3. commit and push, then wait for the deploy
git add pages-base/feed/index.txt && git commit -m 'feed: publish' && git push

# 4. give the phone the address, and have it sync
```

On the list app that is **Set up real feed** in the app menu: paste the address, tap **Sync
now**. A different app has its own way to take the address; tangkai's scaffolded app has it on
the pairing screen.

Then make the deploy run the check before it publishes, so a plaintext file committed by
mistake stops the deploy instead of being served. This repository does that in
`.github/workflows/review-pages.yml`; tangkai does it in `.github/workflows/pages.yml`.

## The plaintext

The wire format carries bytes, so the plaintext can be any JSON document the phone's app
expects. Two shapes are in use:

- **A feed** (`tools/feed.example.json`): `generated_at`, then sections of items with `id`,
  `title`, optional `note`, `when`, `category`. The app rejects a feed whose `generated_at` is
  not newer than the copy it holds, which is what stops a stale or replayed file from replacing
  a fresh list. Publish at least a second apart.
- **A document** (tangkai's map): whatever the app parses. It uses the same envelope and the
  same publisher, with `tools/publish_payload.py` in place of `publish_feed.py`.

## What the phone has to do

- Fetch the address over https, with the same redirect and size limits it applies to any feed,
  and refuse a body that carries no payload.
- Accept exactly one `IFW1.<payload>` line, and refuse a second line or anything appended.
- Decrypt with ECIES over P-256: ephemeral ECDH, HKDF-SHA256 with a 32-zero-byte salt and info
  `instinct-widget-feed-v1`, AES-256-GCM with a 12-byte nonce.
- Keep the last decrypted copy so the list opens offline, and keep the validator (ETag) so a
  second sync can reuse the bytes.

## What goes wrong

- **The host caches.** GitHub Pages serves the previous copy for up to ten minutes after a
  publish, so the phone may need one or two syncs. Say so instead of calling the first sync a
  failure.
- **History keeps every version.** The ciphertext sits in a public repository, so every publish
  stays fetchable. It is encrypted, but a leaked key opens the older versions too, not only the
  current one. A Files page has the same exposure in a different host.
- **Re-pairing breaks the old feed.** A new key on the phone needs a new publish before that
  phone can read anything, and it clears the copy it held.
- **The wrong key looks like a broken feed.** A file encrypted to another phone's key cannot be
  decrypted by this one, and the app reports a feed it cannot open rather than a wrong key. If
  the address is right and the list stays empty, check that the payload was made from the key
  this phone shows now.
- **The wrong address looks like a broken feed too.** A 404, or a page that is HTML rather than
  the file, comes back as a body that is not a payload. Fetch the address in a browser first:
  it must show one line starting `IFW1.`.
- **Size.** The reader refuses a body over 4 MiB rather than parsing it.
- **The placeholder.** `IFW0.awaiting-pairing` is the only placeholder the app understands; it
  reads as "not published yet", not as an error.

## Checklist

- [ ] The phone made a key and the publisher has its public key, not a private one.
- [ ] The plaintext file and the private key are outside the repository, and stay there.
- [ ] The payload is one `IFW1.` line, checked with `--check`.
- [ ] The deploy runs `--check` before it publishes.
- [ ] The address is https and the phone accepts it.
- [ ] The phone shows the list, and shows it again with the network off.
- [ ] Someone has been told that every version of the ciphertext stays in history.
