# Changelog

Per-version changes, newest first. "Phone-verified" means the behavior has
run on a real phone; anything not marked that way is verified only by build,
tests, code review or local harnesses. See README.md "What is verified".

## Repository changes (not versioned releases)

- **2026-11-29** - Removed **tindak for DeltaChat** (the webxdc shared-list
  mini-app, `webxdc/`) and **tindak for web** (the hosted review-canvas page
  source, `web/`) at the owner's request. Tag `archive/webxdc-web-final` is the
  last commit that has them and the recovery path. The `/tindak/code-review/`
  page is retired; the task homepage, the `/tindak/review/` prototype and the
  shared-list simulation stay live. Tagged `.xdc` releases remain published
  unchanged as historical artifacts. The sections below keep their historical
  entries.

## tindak (Android app + home-screen widget)

- **v0.5.28** - Any https feed address is accepted, so the feed no longer has to be a Files page. The owner moved his own feed to this project's Pages site (`pages-base/feed/index.txt`, <https://vanipy.com/tindak/feed/index.txt>) on 2026-12-21, and a friend can publish a plain payload file on any https host, their own Pages included. The setup dialog takes any https address and refuses `http`, `file://` and anything without a host (`SyncEngine.isAcceptedFeedAddress`). A Files page is still read through its viewer; any other address is read as a plain payload file, fetched by the sync itself with the same redirect handling, byte cap and ETag reuse (`SyncEngine.isStaticFeed`). The payload pattern is checked before anything is parsed, and a body that carries no payload is refused (`SyncEngine.payloadIn`). Payload format, pairing key and freshness rule are unchanged, and existing Files addresses keep working. Covered by FeedAddressTest and the existing suite, and phone-checked for the sync on the owner's phone on 2026-12-21: the Pages feed address synced. His own device and his own feed only.

- **v0.5.27** - Rebuild of v0.5.26 with a new version number so the upgrade-survival check has a second signed APK. No app change. Not phone-verified.
- **v0.5.26** - Two owner-requested changes (2026-11-29). The in-app updater is removed with its REQUEST_INSTALL_PACKAGES permission (self-update cancelled; updates are manual downloads from Releases): UpdateCheck, UpdateInstall, InstallStatusReceiver, ProgressPump and net/Resumable go, and no install prompt can appear. And every dated row can show its date: an item may carry an optional `when` field (ISO date or datetime with offset), rendered as a date line ("Mon Jan 12" or "Mon Jan 12, 09:00") in the app and on the widget; rows without it render as before, and the note is unchanged. Covered by the remaining unit suite plus new WhenTextTest; not phone-verified.

- **v0.5.25** - Group behavior (owner review 2026-11-29, choice C: date groups first, project label per row, collapsed groups remembered on the device; design only, no date, notification, pairing or data changes). Tapping a group header folds it to the header line with its full count and tapping again unfolds; the fold choice is remembered per feed mode on this device. Feed items may carry an optional `category` string, shown as a small label under the row in the app and the widget (rows without one show no label). The widget stays a flat, active-only list. Covered by FeedViewTest; not phone-verified.
- **v0.5.24** - Menu slimmed to what a friend's phone needs: the review canvas (prototype), Show history and DeltaChat bot entries are removed, together with the in-app canvas, the embedded Python DeltaChat bot runtime and the unused Java merge engine (owner request 2026-11-29: the entries confused friends using the app with their own Instinct). No native code remains, so the app no longer declares the foreground-service, boot, notification or battery-exemption permissions (WorkManager still merges in its own boot/wake-lock permissions for background sync) and one APK runs on any CPU. Nothing on the phone is deleted: pairing key, feed address and cached list (finished rows included) survive; the old bot account data stays in app storage, unreachable. Feed format and publisher tools are unchanged. Covered by the remaining unit suite; not phone-verified.
- **v0.5.23** - Active view and grouping. The app and widget no longer show finished rows (completed, done, canceled, archived, deleted); rows repeated by id show once. The home screen groups items under the feed's section titles with counts. New menu entry "Show history (finished items)" lists only finished rows, and "Back to active items" returns. The widget stays a flat, active-only list. Covered by FeedViewTest; not phone-verified.
- **v0.5.12 (source preparation, not yet released)** - Use `com.vanipy.tindak` consistently for the current Android application ID, namespace and source/test packages. Fresh-start install beside the old app, no migration or reset. Keep existing app names, versioned downloads and same-package/signer update checks. Update active CI selectors/source generators and the icon version. Refresh persisted background sync to the renamed worker without resetting its schedule. Existing home-screen widgets from the earlier new-ID candidate may need re-adding because their provider class changed. Previous source remains in Git history.

- **v0.5.7** - Fix widget host inflation and list copying.
- **v0.5.6** - List view fills the app and the widget.
- **v0.5.5** - Remove "Instinct" wording from visible app copy.
- **v0.5.4** - Download and list-sync progress with byte counts; interrupted
  downloads resume from partial data (covered by automated tests).
- **v0.5.3** - On-device witness for bot observations: an independent bot can
  compare what arrived in a DeltaChat group with what the publisher claims.
  Off by default; not yet exercised in a real group.
- **v0.5.2** - Launcher icon version badge update.
- **v0.5.1** - Sync footer shows last sync and last list change, and surfaces
  failures (phone-verified). Bot display-name rename.
- **v0.5.0** - 30-minute periodic background feed sync (WorkManager); one
  scheduled-interval test passed on a phone, long-term reliability unverified.
- **v0.4.9** - Compact bot controls and status.
- **v0.4.8** - Bot publish and restore flow in the app.
- **v0.4.7** - r12 bot runtime, app-side publishing, ownerless trust model.
- **v0.4.3 - v0.4.6** - Iterated bot runtime, publishing and widget fixes;
  see git history.
- **v0.4-test and earlier** - Initial pairing, encrypted feed sync and widget
  layout; see git history.

## tindak (webxdc shared list for DeltaChat) - historical, removed 2026-11-29

- **v0.4.7** - Icon version badge correction. Separate app instance from
  0.4.6; existing instances and their edit histories are unchanged.
- **v0.4.6** - Fix chat notice links so tapping a notice opens the webxdc app
  entry instead of requesting a missing root path.
- **v0.4.5** - Seed timestamp ordering fix; safe restore and render checks.
  Verified with local test harnesses and render checks; not tested on a phone.

## Tools and review site (not versioned releases)

- `tools/dc_relay`: durable reply ledger library (unit-tested) so bot replies
  are not duplicated across crashes and restarts.
- `tools/feed-consistency`: generic checker comparing a published projection
  against its source list.
- `tools/encrypt_feed.mjs`: Node twin of the Python feed encryptor.
- tindak review canvas: C4 views (context/container/component, dynamic and
  deployment), Diataxis labels, published through GitHub Pages Actions.
  Removed 2026-11-29; see the repository-changes section above.
- Removed the unused Turso storage adapter.
