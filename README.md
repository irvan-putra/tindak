# tindak

An Android app and home-screen widget that show the reminders and todos your Instinct publishes for you. The real list is encrypted for your paired phone. A built-in fictional demo works offline without setup.

The roadmap is the [Roadmap](#roadmap): one line per item, each pointing at its issue.

## Install or update

Get the APK from [Releases](https://github.com/irvan-putra/tindak/releases). Only the current release is kept; older git tags remain as source history.

- **First install:** open the app and follow the pairing steps below.
- **Already using `com.vanipy.tindak`:** install the APK over the existing app. A same-package, same-signer update keeps its pairing key, feed address and cached list. Do not uninstall or clear app data to update.
- **Updates are manual.** The app has no in-app updater and does not download or install APKs.

Requires Android 8.0 or later.

## Pair with your Instinct

1. Open the app and create a pairing key if it is not already paired. Send **only the displayed public key** to your Instinct. The private key stays on the phone.
2. Your Instinct prepares your list, encrypts it for that public key and gives you an encrypted feed page address.
3. In the app menu, choose **Set up real feed**, enter the address your Instinct gave you and tap **Sync now**. The address must be https: either a Files page on `files.instinct.com`, or a plain payload file on any host - this project's own Pages site, or a friend's. `http`, `file://` and addresses without a host are refused.
4. Add the Tindak widget to your home screen if you want it there too.

Do not choose **Re-pair this phone** for a routine update or sync. Replacing the key requires a newly encrypted feed before that phone can read the list again.

## Daily use

- **Sync now** fetches the latest published list. Background sync is scheduled roughly every 30 minutes, but Android may delay it. The widget also has a refresh button.
- The feed fetch is conditional where the host allows it: the app keeps the validator (ETag), the bytes and the payload of the last response that carried a payload, sends the validator back, and a 304 reuses those bytes instead of downloading the feed again (his review choice 2026-12-11). A viewer that serves a new address per revision never answers 304, so nothing changes there; the page itself is still loaded by the viewer's own flow. The Pages feed file is an ordinary static file: it answers with an ETag, and GitHub Pages caches it for up to ten minutes, so a fresh publish can take one or two syncs to appear on the phone.
- The app shows the groups supplied by the feed, such as Today and Upcoming. Tap a group header to fold or unfold it; this choice is remembered on the device. The widget stays flat.
- A row shows a date/time when its feed item has `when`, and a project label when it has `category`. Missing fields produce no invented date or label.
- **Demo** shows bundled fictional items, separate from the real list.

The Android app mirrors the published feed. It is not a two-way task editor or an alarm scheduler. An offline cached list is not proof that a reminder notification fired.

## For the Instinct publishing the feed

Use [`tools/encrypt_feed.py`](tools/encrypt_feed.py). The [example JSON](tools/feed.example.json) shows the feed shape.

```sh
pip install cryptography
python3 tools/encrypt_feed.py PUBKEY_B64URL < feed.json
```

Publish `IFW1.<script output>` on the feed page, then give the paired user that page's address. [`tools/encrypt_feed.mjs`](tools/encrypt_feed.mjs) is the Node equivalent.
- `when` is optional: an ISO date (`2026-01-12`) or an offset datetime (`2026-01-12T09:00:00+07:00`). It supplies the visible date line; a date buried in `note` does not.
- `category` is an optional string for an existing project or type label. Leave it out when no label is known.
- **Every changed publication needs a strictly newer `generated_at`.** The Python script stamps a fresh UTC generation time when run. The Node script encrypts the input as-is, so its caller must update `generated_at` first. Reusing a cached timestamp makes the phone keep its previous list, even if the new encrypted payload contains different fields. Publish runs at least a second apart.

Anyone with the page link can fetch the ciphertext. Only the paired private key can decrypt it. Keep plaintext feed files and private keys out of this repository.

### Where to publish it

Any https address the paired phone can reach will do. Two shapes, and the app reads both:

- **A plain payload file** - the body is the feed itself, so any static host works: this project's Pages site (`pages-base/feed/index.txt`, served at <https://vanipy.com/tindak/feed/index.txt>), a friend's own Pages site, or any other https host. This repository owns the Pages route:

  ```sh
  python3 tools/encrypt_feed.py PUBKEY_B64URL < feed.json | python3 tools/publish_feed.py
  ```

  then commit and push `pages-base/feed/index.txt`. The publish-site workflow republishes the site from `pages-base/` on main. `tools/publish_feed.py --check` verifies the committed file is one payload and no plaintext, and that workflow runs it before deploying. From the first publish on, every version of the ciphertext is in this repository's history and anyone can fetch it, so a leaked key would open the older lists too, not only the current one. A friend publishing on their own host makes the same choice there.
- **A Files page** on `files.instinct.com`: put `IFW1.<script output>` on the page and hand out its address.

The payload format, the key and the freshness rule are the same either way; only the address changes. To repoint a phone that is already paired, choose **Set up real feed** and enter the new address - the pairing key and the cached list are kept. See [docs/feed-on-pages.md](docs/feed-on-pages.md) for what each shape does differently.

## Privacy and limits

- The private pairing key stays on the phone. Feed sync fetches the encrypted page; it does not upload the phone's list.
- The page's existence and update cadence are visible to anyone with its link.
- Background sync is best effort. Public source and automated tests are not a security guarantee or proof of long-term phone reliability.
- Uninstalling or clearing data can lose the pairing key and cached list.

## Browser task page, separate from Android

[Browser-local tasks](https://vanipy.com/tindak/tasks/) lets you edit lists in that browser. It does **not** sync with Android or your Instinct feed, and its dates do not send alerts. Browser storage and JSON backups are unencrypted; keep private backups private. See [its own guide](browser-tasks/README.md).

## Roadmap

Ideas, not built yet.

- **Due-now pill (idea).** On Android 16, while a feed item is actually due, show a Live Update (promoted ongoing notification): the item's title as the status-bar chip and one action that opens the list. It must hang on a real due item, never a re-engagement ping, so it appears only while something is due and clears when nothing is. Below Android 16 it degrades to the normal ongoing notification. Background: [Continue Reading pill](https://vanipy.com/kaji/continue-reading-pill/). Nothing built. Tracked as issue #2.
- **Phone-side storage adapters (idea).** Add optional phone-side storage adapters one at a time, easiest first, so the list can live in more than one place. No new account, paid service or expanded access without asking first. Nothing built. Tracked as issue #3.
- **Version history apart from conflicts (idea).** If the app ever edits items two-way, show an item's ordinary version history, including your own edits, separately from genuine conflicts that need a choice; a normal version is never labelled a conflict. Nothing built. Tracked as issue #4.

## Development

- [`app/`](app/): Java Android app and widget. Build with JDK 17, Android SDK 34 and `./gradlew assembleDebug`; run unit tests with `./gradlew testDebugUnitTest`.
- [`CHANGELOG.md`](CHANGELOG.md): version-by-version changes.
- [`docs/`](docs/) and [`tools/`](tools/): research, publisher scripts and developer checks. Some tools concern retired experiments, not current app features.

Built with AI assistance. Not everything has been reviewed by the repository owner.
