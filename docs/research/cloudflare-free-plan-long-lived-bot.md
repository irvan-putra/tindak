# Cloudflare Free plan: tindak's note

Status: the documented Free-plan limits (Workers, TCP sockets, Durable Objects, Containers, D1) moved to Kaji on 8 Dec 2026: [Free hosting and storage: what the vendor pages say](https://vanipy.com/kaji/free-hosting/). Limits were re-read 16 Nov 2026; nothing deployed or tested. This file keeps tindak's open questions.

## Open questions for tindak

- Whether a bot that holds an outbound mail connection (IMAP or similar) can be kept alive on a Durable Object under Free plan limits. Not tested.
- Whether Workers, Durable Objects with WebSockets, scheduled polling, or Containers fits is not settled by the pages read. A polling design avoids a held connection.
- A 2026-11-12 reading reported outbound port 25 as blocked; not re-checked.
