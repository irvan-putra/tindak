#!/bin/sh
# Package the .xdc (a zip). Dev/test files are NOT included.
set -e
cd "$(dirname "$0")"
rm -f tindak-v0.4.xdc
zip -X tindak-v0.4.xdc manifest.toml icon.png index.html canvas.html js/mergedoc.js js/canvas-math.js js/canvas.js js/app.js js/webxdc-mock.js >/dev/null
unzip -l tindak-v0.4.xdc
