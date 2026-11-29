# Archived README, 29 November 2026

This is historical text, not current setup guidance. Old release assets and removed app features mentioned below are no longer available. Use the root README for current instructions.

---

# tindak

Personal reminder/todo tooling: **tindak for Android** (Android app + home-screen widget, `app/`).

**tindak for DeltaChat** (the webxdc shared-list mini-app, `webxdc/`) and **tindak for web** (the hosted review-canvas page source, `web/`) were removed on 2026-11-29. Tag `archive/webxdc-web-final` marks the last commit that still has them; the tagged `.xdc` releases stay published as historical artifacts. See "DeltaChat mini-app and web review canvas removed, 29 November 2026" below.


## Browser-local task page

The task page at `https://vanipy.com/tindak/tasks/` is the browser-local task app,
and the homepage opens it. It supports personal browser-local lists, task edits,
completion, archive/restore, separate fictional Demo tasks and JSON backup/import.
No account or phone sync is connected; dates do not send alerts. Keep unencrypted
backups private. Source and test details: [browser-tasks](browser-tasks/README.md).

## tindak - Android widget

A home-screen widget and companion app that shows my Instinct reminders and todos on my phone. The list syncs through an encrypted page that only the paired phone can read.

## Use tindak with your own Instinct (for friends)

tindak is not tied to one owner. To run it with your own Instinct:

1. Install the latest APK from this repo's Releases and open the app.
2. Tap "Create pairing key" and send the shown public key to your Instinct (the public key is not secret; the private key never leaves the phone).
3. Your Instinct writes your reminders and todos as feed JSON (shape: [`tools/feed.example.json`](tools/feed.example.json); an item may carry an optional `"category"` string, which shows as a small project label under its row, and an optional `"when"` string - an ISO date like `2026-01-12` or a datetime with offset like `2026-01-12T09:00:00+07:00` - which shows as the row's date line, so an upcoming row always carries its date) and encrypts it to that public key:

   ```
   pip install cryptography
   python3 tools/encrypt_feed.py PUBKEY_B64URL < feed.json
   ```

   `tools/encrypt_feed.mjs` is the Node twin. The script stamps a fresh UTC generation time on every run; the phone rejects a feed that is not strictly newer.
4. Your Instinct publishes the script's output on a link-public page as `IFW1.<output>` and hands you the page address. The in-app setup accepts feed pages hosted on `files.instinct.com` (every Instinct can publish its own File pages there).
5. In the app menu choose "Set up real feed", paste the page address, then tap "Sync now".

Anyone with the page link can fetch it, but the content is ciphertext only the paired phone can read.

## Status

Active test builds, published on this repository's Releases page. Per-version changes are in [CHANGELOG.md](CHANGELOG.md).

- **tindak for Android**: signed **v0.5.20** uses `com.vanipy.tindak`, a separate install from previous `com.vanipy.intodo`. See Releases for the actual APK and checksum. Public builds are unconfigured; generate a new on-device pairing key before requesting a feed switch. **v0.5.24** removed the menu's review-canvas prototype, history view and embedded DeltaChat bot (with its native runtime and permissions); pairing key, feed address and cached list survive the update. **v0.5.26** removed the in-app updater and its install-packages permission (self-update cancelled; updates are manual downloads from Releases) and adds the row date line from an item's optional `when` field.
- Branch `unfinished/log-access-v3` holds a partial, unfinished step in the wider log-access work: selectable bot-log text, nested scrolling that preserves vertical drags, and opening at the newest lines. It has been compiled but not run on a device, and is not part of any release - see `UNFINISHED-log-access-v3.md` on that branch.

## Android identity and fresh setup

Current source uses `com.vanipy.tindak` for the application ID, namespace and Android source packages. It is a separate install from previous `com.vanipy.intodo` and older `com.instinct.widget` builds. No export/import bridge or automatic configuration migration is included. A new installation creates a new private key on device. The existing encrypted feed remains paired to the old client until the new public key is supplied and switching is confirmed. Old app data, widgets and feed are not deleted or reset by publishing this release.

A first installation starts empty. If `com.vanipy.tindak` is already installed (including the earlier side-by-side candidate), a same-signer update keeps that installation's existing data; it does not reset it. Do not clear data or uninstall as part of setup. Create a pairing key only if the app is unpaired, share only its public key with your feed publisher, enter the resulting encrypted feed address and sync.

Historical release filename aliases remain. There is no in-app updater (removed in v0.5.26 with its install-packages permission): updating is a manual download from Releases, and Android keeps the app's data on a same-signer, same-package update.

## What is verified

Released code and phone-proven behavior are not the same thing; this section records which is which. "Phone-verified" means the behavior has run on a real phone.

- Feed sync, HTTPS fetch and on-device decryption: phone-verified since v0.3-test.
- App and widget list view: phone-verified.
- Background sync (30-minute WorkManager schedule, since v0.5.0): one scheduled-interval test passed on a phone; long-term reliability unverified.
- Sync footer showing last sync and last list change (v0.5.1): phone-verified.
- Download/list-sync progress and resume (v0.5.4): covered by automated tests; not separately phone-verified.
- Embedded DeltaChat bot runtime (removed in v0.5.24): basic operation was phone-verified with its own bot account.
- On-device witness for bot observations (v0.5.3, removed with the bot in v0.5.24): was off by default; never exercised in a real group.
- `tools/dc_relay` reply ledger: covered by unit tests; not yet proven against a live DeltaChat account.

## How it works

- The app pairs once: it creates an EC P-256 key pair on the phone and shows the public key. The private key never leaves the phone.
- A feed producer publishes the current reminders and todos to a link-public page, encrypted to that public key (ECDH + HKDF-SHA256 + AES-256-GCM, see `tools/encrypt_feed.py`). Anyone with the link can fetch the page, but the content is ciphertext.
- The app loads the page in a hidden WebView, pulls the encrypted payload out of the page bundle, decrypts it on-device, and displays it in the app and the home-screen widget.
- Every publish is stamped with a fresh UTC generation time; the phone rejects a feed that is not strictly newer (replay/stale protection).
- Sync runs on a 30-minute background schedule (WorkManager) and on demand: tap Sync in the app or the refresh button on the widget.

## Configuration

The personal feed URL is **not in this repository**. The app can read it at build time from `local.properties` (gitignored):

```
FEED_URL=https://your-own-encrypted-feed-page
```

Building without it works fine - the release APKs are unconfigured public builds of this source and let you enter a feed address in the app after install. A configured build differs only by the endpoint setting.

## Layout

- `app/` - the Android app (plain Java, minSdk 26). `SyncEngine` fetches the feed, `Crypto` decrypts it, `FeedParser` parses it, `WidgetProvider`/`WidgetService` render the home-screen widget.
- `tools/encrypt_feed.py` - the publisher side: encrypts a feed JSON to the phone's public key and stamps the generation time. `tools/encrypt_feed.mjs` is the Node twin.
- `tools/dc_relay/` - durable reply ledger library for bots (duplicate-safe replies across crashes and restarts), with tests.
- `tools/feed-consistency/` - generic consistency checks comparing a published projection against its source list.

## Build

Requires JDK 17, Android SDK (platform 34), and Gradle 8.5.

```
gradle assembleDebug
```

The debug APK lands in `app/build/outputs/apk/debug/` and is debug-signed. Public, unconfigured release APKs are attached to each GitHub release; they are signed with the project keystore (same signer across releases), so an update with the same package ID keeps that installation's data (pairing key and cached list). The package-ID change to `com.vanipy.tindak` is a separate install from the older ID, not an in-place upgrade.

## Known limits

- Test build; not Play-store hardened. No ProGuard.
- Background sync runs at roughly 30-minute intervals set by WorkManager; Android may delay or skip runs. Manual sync is still available in the app and on the widget.
- If a feed cannot be parsed at all, the freshness check cannot prove staleness (tracked for a future fix).
- The link-public feed page is ciphertext, but its existence and update cadence are visible to anyone who has the link.
- Public source aids inspection; it is not by itself a security guarantee. See "What is verified" for which behaviors have actually run on a phone.

## Privacy

- Feed sync only fetches the encrypted page; the app does not upload list data for sync.
- No reminders, todos, pairing keys, or personal endpoints are in this repository.

## Browser simulation demos

- [Two-phone shared-list simulation](https://vanipy.com/tindak/shared-list-simulation/) - a browser-local, invented-data demo of the original merge engine. It does not connect to DeltaChat or any real phone. Its controls do not generate a same-field conflict; see the limitations on the page and in the [source README](demos-shared-list-simulation/README.md). The archive download is historical v0.4, not a current release or an upgrade to an existing list.



- [Can a webxdc app use the Web Crypto API (`crypto.subtle`)?](docs/research/webxdc-secure-context-and-web-crypto.md) - source reading across clients; runtime behavior remains unverified.

- [GitHub as storage has limits](docs/research/github-storage-limits.md) - a brief on current repository-size and bandwidth policies, not a blanket endorsement of GitHub for encrypted storage.
- [Cloudflare Free plan and a long-lived chat bot](docs/research/cloudflare-free-plan-long-lived-bot.md) - current documented limits and open questions; nothing deployed or tested.
- [Free hosting for an always-on chat bot](docs/research/free-hosting-for-an-always-on-chat-bot.md) - dated vendor-page comparison; no candidate deployed or tested end to end.
- [Third-party licence notices for an Android app that bundles Python and a native Rust library](docs/research/third-party-notices-for-android-python-and-native-rpc.md) - a dated checklist, not a release inventory or legal minimum.
- [Upgrading a webxdc app and its state](docs/research/upgrading-a-webxdc-app-and-its-state.md) - forum reports and open questions; no Delta Chat version tested.

## Family naming and compatibility

The Android identity is **tindak**: `com.vanipy.tindak`, a separate install from historical `com.vanipy.intodo`, with fresh configuration and pairing. Old tagged releases retain their original bytes and filenames. Current downloads use `tindak-v<version>`.

## Historical Android 0.5.16 rename update (superseded)

The 0.5.16 historical release was a naming-only update that kept the previous package and paired data. That plan was superseded by the 0.5.20 identity reset below. Old tagged releases retain their original package and bytes. See `docs/releases/0.5.16.md` for the historical scope.


## Tindak identity reset, 20 November 2026

The project repository, Android package (`com.vanipy.tindak`), updater artifact names,
widget actions and browser/miniapp local storage now use tindak. The actual task app
is served at `/tindak/`, not a redirect. The review prototype and code canvas remain
separate under `/tindak/review/` and `/tindak/code-review/`.

Android 0.5.20 is a separate install from previous `com.vanipy.intodo` APKs. Existing
configuration and browser state are not migrated. Tagged historical releases remain
available unchanged. The new install needs its own on-device pairing key and feed
setup before it can decrypt reminders. This change does not re-pair the phone, alter
an existing bot account or publish/send a miniapp into a real chat. Reminder content
and the existing encrypted feed are not deleted or reset. Do not uninstall the old
app until you have finished any setup you still need. Browser tasks remain local,
without Android task sync or timed alerts.

## DeltaChat mini-app and web review canvas removed, 29 November 2026

At the owner's request, **tindak for DeltaChat** (the webxdc shared-list
mini-app, `webxdc/`) and **tindak for web** (the hosted review-canvas page
source, `web/`) are removed from this repository. Tag `archive/webxdc-web-final`
marks the last commit that still contains them and is the recovery path. The
source-review canvas at `/tindak/code-review/` is retired with them; the task
homepage at `/tindak/`, the review prototype at `/tindak/review/` and the
historical shared-list simulation at `/tindak/shared-list-simulation/` stay
live and unchanged. Tagged `.xdc` releases remain published as historical
artifacts; they do not update to anything new. The Android app, its releases,
the feed tooling and the browser task app are not affected.

---

Built with AI assistance (Instinct and others). Not everything has been reviewed by Irvan.
