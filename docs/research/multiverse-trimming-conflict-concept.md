# Multiverse trimming conflict concept

Status: a UI concept, not built. The three screens were rendered 12 November 2026 for the
local-first widget design discussion and are carried here unchanged from the hosted page that
held them, moved on 21 December 2026. The concept makes no outside factual claim, so nothing
was re-checked when it moved; only the screens themselves are the evidence.

How the app could resolve edits made offline on two phones: every offline edit becomes a
branch, you pick the timeline that survives, and the other is trimmed into History, never
deleted. This is the conflict UI for [issue #4](https://github.com/irvan-putra/tindak/issues/4),
the version-history-apart-from-conflicts item.

## The flow

1. Conflict surfaces inline: the item keeps its place in the list and gets a "2 versions"
   badge. No popup, no lost edit.
2. Tap it and both timelines appear as branches with their device and offline time. The fate
   of each branch is stated before you confirm: the pick becomes active on both phones, the
   other moves to History, recoverable.
3. After the trim, both phones show one winner, a toast offers Undo, and History keeps the
   trimmed branch with Restore. Nothing is silently overwritten.

## Screen 1: the badge

![Reminders list with the Pay electricity bill item carrying a 2 versions badge](../../assets/illustrations/multiverse-trimming-1-inline-conflict.png)

The item stays in place. A badge is the whole interruption.

## Screen 2: the multiverse

![Branch view of the two offline edits, each with its value, device and time, and the keep-this-timeline choices](../../assets/illustrations/multiverse-trimming-2-timelines.png)

Each branch card says what happens to it before you confirm. Keep both splits the item
instead of choosing.

The conflict screen states its audience: this example is the Personal profile, visible only
to the owner. In a shared profile co-managed with friends, the same view would show their
devices' branches too, and the pick applies only inside that profile. Private profiles never
appear there.

## Screen 3: nothing is destroyed

![Resolved list with a toast offering Undo and a History section holding the trimmed branch with Restore](../../assets/illustrations/multiverse-trimming-3-history.png)

Trimmed means archived, not deleted.

## Design constraints

**What this concept does not claim.** No sync transport, storage provider or network is
chosen or depicted. No merge algorithm is promised beyond the visual metaphor. Local
editing, merging and write-back are design directions under research, not implemented
features.

## What it leaves open

- What makes a conflict genuine in the app's own terms, and what the person is choosing
  between. The screens show the same field edited on two phones while offline as the case
  worth a choice; they do not define the rule. That question is open on issue #4.
- Whether ordinary history is shown at all before two-way editing exists, also open on
  issue #4.
- How branches are exchanged and stored. Not addressed here.

## Relation to the shared-list simulation

The historical two-phone simulation in
[`demos-shared-list-simulation/`](../../demos-shared-list-simulation/README.md) carries an
earlier trim UI from the same design discussion. That folder is a working merge engine with a
conflict-history trim screen; this note is the later screen flow drawn over it, not code.

## Caveats

The screens are concepts, not screenshots of the app: no device ran them, and nothing in the
app implements them today. All items and names in them are invented.

Concept screens rendered 12 November 2026 for the local-first widget design discussion.

Built with AI assistance. Not everything has been reviewed by the repository owner.
