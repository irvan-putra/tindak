# Working in this repository

For an agent or a person making a change here. Read the tree before you describe it, and run
the checks that cover the part you touched.

## What this repository is

An Android app and home-screen widget (`com.vanipy.tindak`) that mirrors an encrypted feed on a
paired phone, the project's GitHub Pages site, and the publisher that writes the feed. The
README is the user-facing account; this file is the working one.

## Ground rules

- **Commit identity:** author and committer `irvan-putra <irvan.putra@gmail.com>`. No other
  address, no `agent@` or `vanipy.com` placeholder. patuh fails a repository whose default
  branch carries one.
- **Branch:** `main` only. No side branches left behind, no pull requests for routine work.
- **No new repositories** without his explicit approval. Review pages and notes go in `kaji`,
  not in a new repo.
- **No secrets, ever**, in the repo, a workflow file, a log, an artifact, a commit message or an
  agent message: keystore, passwords, feed plaintext, private keys, a concrete feed address.
- **Don't claim what you did not check.** A green run says what it measured. If a check did not
  run, say which and why (the rule and its worked example: cetakan's `REPORTS.md`).

## Checks

These run here, without a phone or an emulator:

```sh
./gradlew testDebugUnitTest                                  # the app suite (JDK 17 + Android SDK 34)
node --test browser-tasks/model.test.mjs                     # the task page model
python3 tools/publish_feed.py --check                        # the committed feed is one payload
python3 -m unittest tools/test_publish_feed.py               # the publisher's own tests (the round-trip
                                                             # ones skip, and say so, without `cryptography`)
python3 tools/release/test_verify_apk.py                     # the release APK verifier
python3 -m unittest discover -s tools/feed-consistency/tests -p 'test_*.py'
python3 -m unittest discover -s tools/dc_relay -p 'test_*.py'
```

What CI actually runs, which is less than the list above:

- **On every push to `main`:** `patuh-gate.yml` (family consistency on the pushed tree) and
  `compact-widget-check` (the app's unit suite and its 100% coverage gate).
- **On a push that touches the site folders:** `review-pages.yml` stages and deploys the site
  and runs the publisher's `--check`; `task-web-checks.yml` runs the task page model test.
- **Manual dispatch only:** `builtin-demo-check`, `compact-check`, `family-name-check` (full
  unit suite plus the verifier test), `family-smoke`, `render-check`, `upgrade-proof`,
  `key-backup`, and `release`.

So a change to `app/` that lowers coverage, or breaks a test, fails the push after the fact
rather than before it. Run `./gradlew testDebugUnitTest` yourself first anyway, and say in the
report that it passed.

## The release path

`.github/workflows/release.yml`, manual, two inputs: `version_name` (dotted numeric) and
`version_code` (above the checked-in one and above the published tag).

1. The patuh gate runs on the tree being released.
2. The version is stamped into `app/build.gradle`, `tools/version_icons.py` redraws the icon
   badge from it, and that commit lands **before** the tag, so every tag's source reproduces
   its binary. A re-run of the same version reuses the commit instead of stamping twice.
3. `python3 tools/release/test_verify_apk.py` and the unit suite run.
4. The APK is built unsigned, signed with the keystore from Actions secrets, and verified
   (`tools/release/verify_apk.py`: package, label, version, signer against the previous
   release, checksum). The verify output is logged, never shipped.
5. patuh checks the built APK's bytes, then one GitHub Release is published with the APK and
   the notes from `docs/releases/<version>.md`, then patuh verifies the live release.

What a release must not carry: a ZIP, a `.sha256` or `SHA256SUMS` sidecar (GitHub publishes
each asset's digest), an in-app updater, or notes for another version. Write
`docs/releases/<version>.md` before the run; the workflow reads it.

The keystore exists in two places and nowhere else: the four Actions secrets
(`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) and the encrypted backup
in the private `cadang` repo, made by `key-backup.yml`. Lose it and the app can never be
updated under its package name again.

## The feed

`pages-base/feed/index.txt` is written only by `tools/publish_feed.py`, which refuses anything
that is not exactly one `IFW1.<payload>` line, and `review-pages.yml` runs its `--check` before
deploying, so a plaintext feed committed by mistake stops the deploy instead of being served.
The plaintext feed, the private key and a concrete feed address never enter the repository; the
release workflow scans both the source and the built APK for a concrete `files.instinct.com`
address and refuses to ship one.

Every published version of the ciphertext stays in git history, so a leaked pairing key opens
the older lists too. Say that when explaining the feed to anyone.

## What not to touch

- **`app/src/main/res/` icons:** the launcher icon and the version badge are drawn by
  `tools/version_icons.py` during a release. Edit the generator, not the PNGs.
- **The patuh pin:** the workflow SHA in `patuh-gate.yml` and `release.yml` is moved for every
  repo by one script. Do not bump it by hand.
- **`local.properties`:** build-time config, gitignored. `FEED_URL` belongs there, never in
  source.
- **Tag `archive/webxdc-web-final`:** the recovery path for the DeltaChat mini-app and the
  review canvas removed on 2026-11-29. Do not delete it.
- **`UNFINISHED-log-access-v3.md`:** a note about the bot log view, and the DeltaChat bot went
  with 0.5.24. It is not a description of current code.
- **`SOURCES.md`:** links Irvan sent, with the date and where the repo uses them. Add to it,
  do not rewrite it.

## Where the docs live

- `README.md`: what the app is, how to install and pair it, what is verified.
- `CHANGELOG.md`: one entry per version, each marked phone-verified or not.
- `docs/releases/<version>.md`: the release notes the workflow publishes.
- `docs/feed-on-pages.md`: the two feed hosts and how they differ.
- `docs/paired-feed-for-another-instinct.md`: publishing for someone else's phone.
- `browser-tasks/README.md`, `tools/release/README.md`, `tools/feed-consistency/README.md`,
  `tools/dc_relay/README.md`, `tools/feed-crypto-node.md`: the folder-level notes.
- `SOURCES.md`: every external link Irvan sent that belongs to this repo's subject.
- `AI-DECLARATION.md`: what the AI disclosure covers, and what it does not.
