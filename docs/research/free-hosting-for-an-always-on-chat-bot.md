# Free hosting for an always-on chat bot: tindak's note

Status: the vendor comparison moved to Kaji on 8 Dec 2026: [Free hosting and storage: what the vendor pages say](https://vanipy.com/kaji/free-hosting/) ([source note](https://github.com/irvan-putra/kaji/blob/main/docs/free-hosting.md)). This file keeps only the tindak-specific context.

## The assumed profile

A small long-running process that keeps an IMAP connection open, sends over ports 465 or 587, needs a disk that survives restarts, and needs no inbound traffic. Memory use of such a stack was about 22.5 MB idle on a laptop in an earlier test (2026-11-12; a one-off, not repeated on any host).

## tindak's state

No candidate was shown to work end to end, and nothing was signed up for or deployed. DeltaChat remains the transport. Any hosting decision is still open and would need its own approval before any signup.

Vendor facts (Google Cloud, Oracle, Render, PythonAnywhere, Fly.io, Vercel), dated 16 Nov 2026: see the Kaji page above. Free-tier terms are the vendors' to change; re-read the page before relying on one.
