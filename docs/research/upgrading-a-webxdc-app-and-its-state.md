# Upgrading a webxdc app: tindak's note

Status: the platform reading (Delta Chat forum thread, sendUpdate spec) moved to Kaji on 8 Dec 2026: [webxdc: upgrading an app and keeping its state, and Web Crypto availability](https://vanipy.com/kaji/webxdc/) ([source note](https://github.com/irvan-putra/kaji/blob/main/docs/webxdc.md)). The forum thread was read 16 Nov 2026 and is discussion, not a specification.

## What tindak takes from it

- Sending a new version of the app file into the same chat is treated as starting a new instance, unless confirmed otherwise on the target Delta Chat version. The thread supports that reading but is not an official statement for every version.
- If tindak's webxdc pieces need to survive upgrades, plan an export and import path in the app itself, and design update messages so newer versions can ignore fields they do not know.
- The prototype never carried items from one `.xdc` message to the next, and its demo page told people to keep the old app messages because their items and history live in them. The record of that, version by version, is in [the prototype demo note](webxdc-shared-list-prototype-demo.md).
