# The feed on this project's Pages site

The real list is one encrypted file. Until 2026-12-21 it lived on an Instinct
Files page; it can also be served as a plain file by this repository's own Pages
site, and that is now the address Irvan's phone uses. Same payload format, same
pairing key, same freshness rule - only the address changed. Since 0.5.28 the app
takes any https address, so a friend can publish a plain payload file on their
own host and use the same app.

## The addresses

| | Address | What serves it |
|---|---|---|
| Pages feed file | <https://vanipy.com/tindak/feed/index.txt> | `pages-base/feed/index.txt` on main, deployed by the "publish site" workflow |
| Files feed page | `https://files.instinct.com/<id>-<name>` | an Instinct File page, published by the Instinct that owns the feed |
| Any other https host | whatever the publisher chose | a static file holding the payload, the way this repository's Pages site does it |

The file is one line, `IFW1.<payload>`, and nothing else. Before the first
publish it holds `IFW0.awaiting-pairing`, which the app already reports as
"your list has not been published yet".

## Publishing

```sh
python3 tools/encrypt_feed.py PUBKEY_B64URL < feed.json | python3 tools/publish_feed.py
git add pages-base/feed/index.txt
git commit -m 'feed: publish <what changed>'
git push
```

`encrypt_feed.py` stamps a fresh `generated_at` (every publish must be strictly
newer, or the phone keeps its previous list) and prints the bare payload;
`publish_feed.py` adds the `IFW1.` prefix, refuses anything that is not a single
payload, and writes the site file. `python3 tools/publish_feed.py --check`
verifies the committed file, and the publish-site workflow runs that check
before it deploys, so a plaintext feed committed by mistake stops the deploy
instead of being served.

The plaintext feed JSON, the private key and the passphrase are never written
here. The public key may be passed on the command line but does not belong in
the repository either.

## What the app needs

Feed sync is a hidden WebView that loads the address and looks for
`IFW1.<payload>` in the response bytes. Until 0.5.27 it only accepted responses
from `files.instinct.com`, `api.instinct.com` and `*.instinctusercontent.com`,
and the setup dialog rejected any address that did not start with
`https://files.instinct.com/` - a Files page is a viewer around the payload, and
the app drove that viewer.

0.5.28 takes any https address and reads two shapes:

- **A Files page** (host `files.instinct.com`) is still driven through its
  viewer, and the payload is picked up from the viewer's content response.
- **Anything else** is read as a plain payload file: the sync fetches the body
  itself, with the same redirect handling, byte cap and ETag reuse.

What stays refused is what was never about the host: `http`, `file://` and
addresses without a host; a response body with no payload in it; and anything
outside the feed's own origin plus the Files origins, which are still the only
hosts the sync will follow a redirect to or fetch a subresource from.

## How the two hosts differ

- **Files page.** Content is served through a viewer lease on a per-revision
  host, `cache-control: no-store`, and the viewer writes `?preview=<revision>`
  into the address bar (the app drops that pin). Every publish is a new content
  address.
- **Pages file.** An ordinary static file with an `ETag`,
  `access-control-allow-origin: *` and `cache-control: max-age=600`. Conditional
  fetch works, and GitHub Pages can serve the previous copy for up to ten
  minutes after a publish, so the phone may need a second sync to see a fresh
  list. The address never changes.

## Tradeoff

The ciphertext sits in a public repository, so every published version stays in
git history and anyone can fetch it. It is still encrypted to the phone's public
key, but a leaked key would open every version, not just the current feed. The
Files page has the same exposure in a different host: its revisions are also
fetchable by anyone with the link.

## Moving a phone to the new address

1. Install 0.5.28 or later over the existing app (same package, same signer: the
   pairing key and cached list survive).
2. Open the menu, choose **Set up real feed**, enter
   `https://vanipy.com/tindak/feed/index.txt`, tap **Sync now**.
3. Confirm the list arrives. The Files page can then be left alone or retired;
   nothing in the app reads it once the address is changed.