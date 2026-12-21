# Free storage options: tindak's note

Status: the vendor comparison moved to Kaji on 8 Dec 2026: [Free hosting and storage: what the vendor pages say](https://vanipy.com/kaji/free-hosting/) ([source note](https://github.com/irvan-putra/kaji/blob/main/docs/free-hosting.md)). This file keeps only tindak's own read of it. Vendor allowances were checked 16 Nov 2026 and go stale.

## tindak's short version

- DeltaChat stays the encrypted transport. Every hosted option is an optional extra for the native app or a relay, never a requirement.
- Best database candidates for this app: Turso, Neon and Cloudflare D1. Firebase Firestore is the Android-native pick. Turso's SQLite-everywhere model matches the local-first core best; D1 pairs with Workers for a small vendor-specific sync API; Neon wakes fast enough for occasional widget sync; Firestore adds an offline cache and free FCM push but its server functions need the paid plan.
- Public GitHub works as an encrypted backup and mirror, not as a live database.
- The webxdc boundary stands: the official [webxdc spec](https://webxdc.org/docs/spec/messenger.html) requires messengers to deny mini-apps all internet access, so these databases and servers are options for the native app or a separate relay process, never for code inside the `.xdc`.

## Choices kept open

Nothing here needs an answer now. The open forks:

1. Git storage: public repo with encrypted payloads, a private repo that also hides metadata, or no Git storage at all.
2. Whether to add an always-online relay at all. DeltaChat alone may already cover the app's devices and groups.
3. If a relay: a managed database such as Turso, Neon or D1, the Android-native Firebase route, or a self-hosted relay on Oracle.
4. Whether card-required providers such as Oracle are acceptable, or no-card providers only.
