# tindak

An Android app and home-screen widget that mirror the reminders and todos your Instinct
publishes for you. The list is encrypted for one paired phone: anyone can fetch the file, and
only that phone can read it. A built-in fictional demo works offline with no setup.

This repository also serves the project's site and holds the publisher that writes the
encrypted feed, so another person's Instinct can publish their own list the same way.

The roadmap is [below](#roadmap): one line per item, each pointing at its issue.

## What is in this repository

| Path | What it is |
| --- | --- |
| `app/` and the Gradle files at the root | the Android app and widget, `com.vanipy.tindak` |
| `pages-base/` | the site base: the review prototype page, its images, and `feed/index.txt` |
| `browser-tasks/` | the browser-local task page, served as the site's homepage and at `/tasks/` |
| `review-prototype/` | the static review prototype, served at `/review/` |
| `demos-shared-list-simulation/` | the historical two-phone shared-list simulation, kept as an archive |
| `tools/` | the publishers, the icon generator, the release scripts, the feed-consistency checks, the reply ledger |
| `ci/upgrade_proof.sh` | the script the upgrade proof runs |
| `docs/` | release notes, the feed and publishing notes, research notes |
| `.github/workflows/` | the site deploy, the release, the patuh gate, the upgrade proof, the key backup, the focused checks |

## Install or update

Get the APK from [Releases](https://github.com/irvan-putra/tindak/releases).

- **First install:** open the app and pair it with your Instinct (below).
- **Already using `com.vanipy.tindak`:** install the APK over the existing app. A same-package,
  same-signer update keeps the pairing key, the feed address and the cached list. Do not
  uninstall or clear app data to update.
- **Updates are manual.** The app has no in-app updater and does not download or install APKs.

Releases keeps the current APK and the two before it: the previous one stays until the next
release passes the upgrade proof, and `v0.5.26` is the signing reference the release workflow
downloads. Older tags stay as source history.

Requires Android 8.0 or later. A public build ships without a feed address, because the address
is build-time config and not source: it reports "feed URL not configured" until you set one in
the app.

## Pair with your Instinct

1. Open the app and create a pairing key if it is not already paired. Send **only the displayed
   public key** to your Instinct. The private key stays on the phone.
2. Your Instinct prepares your list, encrypts it for that public key and gives you an encrypted
   feed address.
3. In the app menu, choose **Set up real feed**, enter the address your Instinct gave you and
   tap **Sync now**. The address must be https: either a Files page on `files.instinct.com`, or
   a plain payload file on any host, this project's own Pages site included. `http`, `file://`
   and addresses without a host are refused.
4. Add the tindak widget to your home screen if you want it there too.

Do not choose **Re-pair this phone** for a routine update or sync. Replacing the key requires a
newly encrypted feed before that phone can read the list again.

## Daily use

- **Sync now** fetches the latest published list. Background sync is scheduled about every 30
  minutes, but Android decides when it actually runs. The widget has its own refresh button.
- The fetch is conditional where the host allows it: the app keeps the validator (ETag), the
  bytes and the payload of the last response that carried one, sends the validator back, and a
  304 reuses those bytes instead of downloading the feed again. A viewer that serves a new
  address per revision never answers 304. The Pages feed file is an ordinary static file: it
  answers with an ETag, and GitHub Pages can serve the previous copy for up to ten minutes after
  a publish, so a fresh publish can take one or two syncs to appear on the phone.
- The app shows the groups supplied by the feed, such as Today and Upcoming. Tap a group header
  to fold or unfold it; the choice is remembered on the device. The widget stays flat.
- A row shows a date or time when its feed item has `when`, and a project label when it has
  `category`. A missing field produces no invented date or label.
- **Demo** shows bundled fictional items, separate from the real list.

The app mirrors the published feed. It is not a two-way task editor and not an alarm scheduler.
An offline cached list is not proof that a reminder notification fired.

## What is verified

"Phone-verified" means the behavior ran on a real phone. Everything else was covered by a
build, a unit test or a local harness, and says so.

- **Phone-verified, owner's phone only:** installing 0.5.28 over 0.5.27, and syncing the list
  from the Pages feed address (2026-12-21). His device, his feed.
- **Unit tests:** the JVM suite under `app/src/test/` covers the feed parser, the freshness rule,
  the cache, the separate real and demo feeds, the widget layouts and the main screens. It runs
  on Robolectric, which simulates Android on a desktop JVM, not on a phone.
- **Not verified:** the upgrade proof has not been run for 0.5.27 to 0.5.28, so nothing here
  shows that a user's own data survives an update. Background sync timing is Android's choice.
  The widget has not been checked on a launcher other than the owner's.

`CHANGELOG.md` marks each version the same way.

## For the Instinct publishing the feed

Use [`tools/encrypt_feed.py`](tools/encrypt_feed.py). The [example JSON](tools/feed.example.json)
shows the feed shape.

```sh
pip install cryptography
python3 tools/encrypt_feed.py PUBKEY_B64URL < feed.json
```

Publish `IFW1.<script output>` as the file your host serves, or let
[`tools/publish_feed.py`](tools/publish_feed.py) write it into the repository for you, then give
the paired user that file's address. [`tools/encrypt_feed.mjs`](tools/encrypt_feed.mjs) is the
Node equivalent.

- `when` is optional: an ISO date (`2026-01-12`) or an offset datetime
  (`2026-01-12T09:00:00+07:00`). It supplies the visible date line; a date buried in `note`
  does not.
- `category` is an optional string for an existing project or type label. Leave it out when no
  label is known.
- **Every changed publication needs a strictly newer `generated_at`.** The Python script stamps
  a fresh UTC generation time when it runs. The Node script encrypts the input as-is, so its
  caller must update `generated_at` first. Reusing a cached timestamp makes the phone keep its
  previous list, even when the new payload carries different fields. Publish runs at least a
  second apart.

Anyone with the page link can fetch the ciphertext. Only the paired private key can decrypt it.
Keep plaintext feed files and private keys out of this repository.

To publish for someone else's phone, in their own repository and on their own host, follow
[docs/paired-feed-for-another-instinct.md](docs/paired-feed-for-another-instinct.md). It lists
what they have to supply and the two scripts to copy. The app that reads the payload can be
scaffolded from tangkai, which takes it from a JSON document to a signed APK:
[docs/paired-app-for-another-instinct.md](https://github.com/irvan-putra/tangkai/blob/main/docs/paired-app-for-another-instinct.md).

### Where to publish it

Any https address the paired phone can reach will do. Two shapes, and the app reads both:

- **A plain payload file.** The body is the feed itself, so any static host works: this
  project's Pages site (`pages-base/feed/index.txt`, served at
  <https://vanipy.com/tindak/feed/index.txt>), a friend's own Pages site, or any other https
  host. This repository owns the Pages route:

  ```sh
  python3 tools/encrypt_feed.py PUBKEY_B64URL < feed.json | python3 tools/publish_feed.py
  ```

  then commit and push `pages-base/feed/index.txt`. The publish-site workflow republishes the
  site from `pages-base/` on main, and runs `tools/publish_feed.py --check` before it deploys.
  From the first publish on, every version of the ciphertext is in this repository's history,
  so a leaked key would open the older lists too, not only the current one. A friend publishing
  on their own host makes the same choice there.
- **A Files page** on `files.instinct.com`: put `IFW1.<script output>` on the page and hand out
  its address.

The payload format, the key and the freshness rule are the same either way; only the address
changes. To repoint a phone that is already paired, choose **Set up real feed** and enter the
new address: the pairing key and the cached list are kept. See
[docs/feed-on-pages.md](docs/feed-on-pages.md) for how the two hosts behave.

## The site

The site is one Pages deployment from `pages-base/`, plus the pages staged from source folders
on every push that touches them. Nothing is served from a `gh-pages` branch.

| Address | Served from |
| --- | --- |
| <https://vanipy.com/tindak/> and `/tasks/` | `browser-tasks/`, the browser-local task page |
| <https://vanipy.com/tindak/review/> | `review-prototype/` |
| <https://vanipy.com/tindak/shared-list-simulation/> | `demos-shared-list-simulation/`, an archive |
| <https://vanipy.com/tindak/feed/index.txt> | `pages-base/feed/index.txt`, the ciphertext |

## Browser task page, separate from Android

[Browser-local tasks](https://vanipy.com/tindak/tasks/) lets you edit lists in that browser. It
does **not** sync with Android or your Instinct feed, and its dates do not send alerts. Browser
storage and JSON backups are unencrypted; keep private backups private. See
[its own guide](browser-tasks/README.md).

## Privacy and limits

- The private pairing key stays on the phone. Feed sync fetches the encrypted page; it does not
  upload the phone's list.
- The page's existence and update cadence are visible to anyone with its link.
- Background sync is best effort. Public source and automated tests are not a security
  guarantee or proof of long-term phone reliability.
- Uninstalling or clearing data can lose the pairing key and the cached list.

## Roadmap

Ideas, not built yet.

- **Coverage from the browser task page (built).** `tools/coverage.mjs` serves the page at
  `/tindak/tasks/`, adds and completes a task through its own dialog and filters the list in headless
  Chrome, printing the ranges V8 executed in `app.mjs` and `model.mjs` (66/119). The gate that reads
  the figure is not built. Tracked as issue #7.

- **Due-now pill (idea).** On Android 16, while a feed item is actually due, show a Live Update
  (promoted ongoing notification): the item's title as the status-bar chip and one action that
  opens the list. It must hang on a real due item, never a re-engagement ping, so it appears only
  while something is due and clears when nothing is. Below Android 16 it degrades to the normal
  ongoing notification. Background: [Continue Reading pill](https://vanipy.com/kaji/continue-reading-pill/).
  Nothing built. Tracked as issue #2.
- **Phone-side storage adapters (idea).** Add optional phone-side storage adapters one at a
  time, easiest first, so the list can live in more than one place. No new account, paid service
  or expanded access without asking first. Nothing built. Tracked as issue #3.
- **Version history apart from conflicts (idea).** If the app ever edits items two-way, show an
  item's ordinary version history, including your own edits, separately from genuine conflicts
  that need a choice; a normal version is never labelled a conflict. Nothing built. Tracked as
  issue #4.

- [#5 Android checks: the app's own code under a 100% coverage gate](https://github.com/irvan-putra/tindak/issues/5)
- [#6 The 100% coverage gate fails on every run by design, so a red check here no longer means anything](https://github.com/irvan-putra/tindak/issues/6)
- [#8 Mutation testing: PIT on the JVM unit tests, the gate and the first measurement](https://github.com/irvan-putra/tindak/issues/8)
- [#2 Due-now pill](https://github.com/irvan-putra/tindak/issues/2)
- [#3 Phone-side storage adapters](https://github.com/irvan-putra/tindak/issues/3)
- [#4 Version history apart from conflicts](https://github.com/irvan-putra/tindak/issues/4)
- [#5 Android checks: the app's own code under a 100% coverage gate](https://github.com/irvan-putra/tindak/issues/5)
- [#6 The 100% coverage gate fails on every run by design, so a red check here no longer means anything](https://github.com/irvan-putra/tindak/issues/6)
- [#8 Mutation testing: PIT on the JVM unit tests, the gate and the first measurement](https://github.com/irvan-putra/tindak/issues/8)

## Development

After cloning, run `sh ci/install-hooks.sh` once, so the identity check runs
before every commit.

- [`app/`](app/): Java Android app and widget. JDK 17, Android SDK 34, `./gradlew
  assembleDebug` and `./gradlew testDebugUnitTest`.
- [`tools/`](tools/): the publishers (`encrypt_feed.py`, `encrypt_feed.mjs`,
  `publish_feed.py`), `version_icons.py`, the release scripts and the release APK verifier,
  the generic `feed-consistency` checks and the `dc_relay` reply ledger. Some tools concern
  retired experiments rather than current app features.
- [`ci/upgrade_proof.sh`](ci/upgrade_proof.sh): installs one published APK over another and
  compares the app's first-launch data.
- [`docs/`](docs/): `docs/releases/` holds one note per release, which the release workflow
  reads; `docs/feed-on-pages.md` covers the two feed hosts; `docs/research/` holds notes that
  are not current features.

Checks that run without an emulator or a phone:

```sh
./gradlew testDebugUnitTest                                  # the app suite (needs JDK 17 and the Android SDK)
node --test browser-tasks/model.test.mjs                     # the task page model
python3 tools/publish_feed.py --check                        # the committed feed is one payload
python3 -m unittest tools/test_publish_feed.py               # the publisher
python3 tools/release/test_verify_apk.py                     # the release verifier
python3 -m unittest discover -s tools/feed-consistency/tests -p 'test_*.py'
python3 -m unittest discover -s tools/dc_relay -p 'test_*.py'
```

The release is `.github/workflows/release.yml`, manual, with a version name and a version code.
It runs the patuh gate, stamps the version into `app/build.gradle` and redraws the icon badge
before the tag, builds unsigned, signs with the keystore held in Actions secrets, verifies the
signed APK, checks the built bytes with patuh, and publishes one GitHub Release with the APK and
the notes from `docs/releases/<version>.md`. [AGENTS.md](AGENTS.md) is the short version of how
to work in this repository.

## License

AGPL-3.0-or-later. See [LICENSE](LICENSE) for the full text.

Third-party components keep their own licences. The APK ships the AndroidX libraries
(WorkManager, DrawerLayout, SwipeRefreshLayout), which are Apache-2.0. Robolectric (MIT) and
JUnit (EPL-1.0) are test dependencies and are not in the APK. The shared-list simulation bundles
React and ReactDOM (MIT) and carries their notices in its `THIRD_PARTY_LICENSES.txt`. The DejaVu
Sans Bold font under `tools/assets/fonts/` has its own license beside it. Apache-2.0 and MIT are
compatible with AGPL-3.0; JUnit's EPL-1.0 is not GPL-compatible, which is why it stays a test
dependency.

Built with AI assistance. Not everything has been reviewed by the repository owner.
