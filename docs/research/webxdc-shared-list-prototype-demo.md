# The webxdc shared-list prototype demo: what each version proved

Status: historical. This note records the browser demo that ran the shared-list prototype, moved
here on 21 December 2026 from the hosted page that held it. The demo's code is already in this
repository, as [`demos-shared-list-simulation/`](../../demos-shared-list-simulation/README.md) in
its current naming: the hosted page was an older published copy of the same simulation, so nothing
of the demo itself was missing. What the page carried that the repository did not was the
prototype's own record of what each version changed and what had actually been verified, in one
place. That record is below, as the demo page and the review canvas of that period stated it in
November 2026. Nothing was re-run when the note moved.

The demo: two simulated phones on one page, each with its own copy of the merge engine, a
synchronous in-page bus standing in for Delta Chat's transport, and invented sample items. What you
check, add or delete on one phone appears on the other through the same update flow the real
mini-app used. A row edited on both phones gets a version badge that opens the trim panel, where
one version is kept and the other is trimmed into history. No DeltaChat client, network or real
phone is involved.

## What each version changed and how it was verified

| Version | What changed | Verification recorded at the time |
|---|---|---|
| v0.1 | First build. | Failed its first real cross-client test: add, delete and done did nothing, because the page never loaded the webxdc API script. |
| v0.2 | Loads the webxdc API script. | Real DeltaChat and ArcaneChat profiles synced on a real device on 12 November 2026: add, done and delete all synced. |
| v0.3 | Named chat notices and conflict-history controls. | Passed a 24-check two-peer simulator test. The on-device retest was still pending. |
| v0.3.1 | Fixed the history display toggles. | Not stated. |
| v0.4 | The review canvas prototype, and the notice fix: every action sends its notice with a harmless link anchor, so Delta Chat keeps each notice as its own message instead of replacing the previous one. | Simulator-verified: the 24-check two-peer suite plus assertions on the outbound link. Two things stayed unverified: whether Delta Chat keeps those notices on a real phone, which was the retest the build was waiting for, and the native canvas on Android, compile-tested only with no visual proof. |

## The upgrade caveat the page carried

Each `.xdc` message is a separate app instance. Sharing a new `.xdc` into a chat starts a new, empty
list: items in earlier `.xdc` messages do not carry over, because Delta Chat has no in-place
upgrade. Keep the old app messages in the chat. Their items and history live in those messages, and
deleting them loses that history. The platform reading behind this is in
[Upgrading a webxdc app and its state](upgrading-a-webxdc-app-and-its-state.md).

## What the demo did not show

- No DeltaChat transport and no real phone: both phones are simulated on one page.
- Invented sample items only.
- The wrapper has add, check and delete controls but no title-edit control, so adding distinct
  items does not itself create a same-field conflict. A single old version can surface through the
  engine heuristic even without a concurrent conflict. The simulation's own README carries the same
  limitation.

## Preview

![Two simulated phones side by side, each showing the same invented list with add and check controls](../../demos-shared-list-simulation/preview-1280.png)

![The same simulation at phone width](../../demos-shared-list-simulation/preview-390.png)

These are renders of the simulation, not a real device. They were re-rendered on 21 December 2026
from the bundle in `demos-shared-list-simulation/`, because the earlier previews still showed a
retired project name.

## Where the code is now

- The simulation: [`demos-shared-list-simulation/`](../../demos-shared-list-simulation/README.md),
  also published as the [two-phone shared-list simulation](https://vanipy.com/tindak/shared-list-simulation/).
- The mini-app itself was removed from this repository on 29 November 2026. Tag
  `archive/webxdc-web-final` is the last commit that has it, and the archived v0.4 package kept
  beside the simulation is for reproduction only, not a current release and not an upgrade to an
  existing list.

## Caveats

The version record above is dated, and its claims were not re-checked when it moved. The hosted
page labelled everything with a retired project name; this note uses the current one throughout.

Built with AI assistance. Not everything has been reviewed by the repository owner.
