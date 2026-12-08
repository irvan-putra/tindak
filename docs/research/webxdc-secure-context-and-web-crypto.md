# webxdc and Web Crypto: tindak's note

Status: the cross-client reading (MDN secure contexts, the webxdc docs issue, deltachat-desktop PR #3413, WebxdcActivity.java) moved to Kaji on 8 Dec 2026: [webxdc: upgrading an app and keeping its state, and Web Crypto availability](https://vanipy.com/kaji/webxdc/) ([source note](https://github.com/irvan-putra/kaji/blob/main/docs/webxdc.md)). Pages read 16 Nov 2026; no webxdc app was run.

## What tindak takes from it

Feature-detect the specific operation needed (for example `globalThis.crypto?.subtle`) before relying on it. If security depends on that operation, fail closed and mark the feature unsupported on that client rather than substituting something else. A non-security checksum is a separate question and is not addressed there.
