#!/usr/bin/env node
// Measures what the browser task page runs when it is used.
//
//     node tools/coverage.mjs
//
// The page is served at /tindak/tasks/, the path its module import uses, from
// browser-tasks/, with the rest of the repository behind /tindak/. The harness
// loads it in headless Chrome, switches to the demo list, adds a task through
// the page's own dialog, completes it, filters, and opens the drawer, then
// prints the ranges V8 executed in app.mjs and model.mjs. Exits non-zero when a
// check fails, so a run that breaks the page is red.
//
// Needs Node 22 or newer (the CDP client is the global WebSocket) and a
// Chrome/Chromium binary (CHROME_PATH overrides the search).

import { readFile } from 'node:fs/promises';
import { createServer } from 'node:http';
import { createRequire } from 'node:module';
import { dirname, extname, join, normalize } from 'node:path';
import { fileURLToPath } from 'node:url';

const require = createRequire(import.meta.url);
const { collect } = require('./v8-coverage.cjs');

const ROOT = join(dirname(fileURLToPath(import.meta.url)), '..');
const TYPES = {
  '.html': 'text/html; charset=utf-8',
  '.mjs': 'text/javascript; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.png': 'image/png',
  '.svg': 'image/svg+xml',
};

// The page asks for /tindak/tasks/app.mjs, so the server answers that prefix from
// browser-tasks/ and everything else from the repository root.
const server = createServer(async (request, response) => {
  let path = normalize(decodeURIComponent(new URL(request.url, 'http://x').pathname));
  let file;
  if (path.startsWith('/tindak/tasks/')) {
    path = path.slice('/tindak/tasks'.length);
    file = join(ROOT, 'browser-tasks', path === '/' ? 'index.html' : path);
  } else {
    path = path.replace(/^\/tindak/, '');
    file = join(ROOT, path === '/' || path === '' ? 'browser-tasks/index.html' : path);
  }
  try {
    const body = await readFile(file);
    response.writeHead(200, { 'content-type': TYPES[extname(file)] || 'application/octet-stream' });
    response.end(body);
  } catch {
    response.writeHead(404);
    response.end('not found');
  }
});
await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
const base = `http://127.0.0.1:${server.address().port}/tindak/tasks/`;

const checks = [];
function check(name, ok, detail) {
  checks.push({ name, ok, detail });
}

async function evaluate(cdp, sessionId, expression) {
  const result = await cdp.send(
    'Runtime.evaluate',
    { expression, returnByValue: true, awaitPromise: true },
    sessionId
  );
  if (result.exceptionDetails) {
    throw new Error(result.exceptionDetails.exception?.description || result.exceptionDetails.text);
  }
  return result.result.value;
}

async function waitFor(cdp, sessionId, sleep, expression, done, tries = 200) {
  let value = '';
  for (let i = 0; i < tries; i += 1) {
    value = await evaluate(cdp, sessionId, expression);
    if (done(value)) return value;
    await sleep(100);
  }
  return value;
}

let result;
try {
  result = await collect({
    url: base,
    settleMs: 300,
    setup: async ({ cdp, sessionId, sleep }) => {
      const start = await evaluate(
        cdp,
        sessionId,
        'JSON.stringify([document.getElementById("mode").textContent, document.getElementById("notice").textContent, document.getElementById("storage-status").textContent])'
      );
      const [mode, notice, storage] = JSON.parse(start);
      check('the page opens on the reader\'s own tasks, saved in the browser', mode === 'My tasks' && notice.includes('stay in this browser') && storage.includes('Saved only in this browser'), start);

      await evaluate(cdp, sessionId, 'document.getElementById("mode").click()');
      const demo = await waitFor(
        cdp,
        sessionId,
        sleep,
        'JSON.stringify([document.getElementById("mode").textContent, document.getElementById("notice").textContent, document.querySelectorAll("#tasks li").length])',
        (v) => JSON.parse(v)[0] === 'Demo tasks'
      );
      const [demoMode, demoNotice, demoRows] = JSON.parse(demo);
      check('the demo list loads with fictional tasks', demoMode === 'Demo tasks' && demoNotice.includes('Fictional demo') && demoRows > 0, demo);

      await evaluate(cdp, sessionId, 'document.getElementById("add").click()');
      const opened = await evaluate(cdp, sessionId, 'JSON.stringify([document.getElementById("editor").open, document.getElementById("editor-title").textContent])');
      check('the task dialog opens for a new task', JSON.parse(opened)[0] === true && JSON.parse(opened)[1] === 'New task', opened);

      const added = await evaluate(
        cdp,
        sessionId,
        '(function () { document.getElementById("title").value = "call the printer"; document.getElementById("note").value = "before friday"; document.getElementById("task-form").dispatchEvent(new Event("submit", {cancelable: true, bubbles: true})); return JSON.stringify([document.getElementById("editor").open, document.getElementById("tasks").textContent.indexOf("call the printer") !== -1]); })()'
      );
      check('a saved task appears in the list', JSON.parse(added)[0] === false && JSON.parse(added)[1] === true, added);

      // The list is re-rendered on every change, and a completed task leaves the active filter, so
      // the row is looked for again after the click rather than held from before it.
      const completed = await evaluate(
        cdp,
        sessionId,
        '(function () { var find = function () { return Array.prototype.find.call(document.querySelectorAll("#tasks li"), function (x) { return x.textContent.indexOf("call the printer") !== -1; }); }; find().querySelector("button.check").click(); return JSON.stringify([find() === undefined, document.getElementById("message").textContent]); })()'
      );
      check(
        'completing a task takes it out of the active list and says so',
        JSON.parse(completed)[0] === true && JSON.parse(completed)[1].includes('Task completed.'),
        completed
      );

      const filtered = await evaluate(
        cdp,
        sessionId,
        '(function () { var f = document.getElementById("filter"); f.value = "done"; f.dispatchEvent(new Event("change", {bubbles: true})); var li = Array.prototype.find.call(document.querySelectorAll("#tasks li"), function (x) { return x.textContent.indexOf("call the printer") !== -1; }); return JSON.stringify([li ? li.className : "<gone>", document.getElementById("tasks").textContent.indexOf("call the printer") !== -1]); })()'
      );
      check(
        'the done filter shows it as completed',
        JSON.parse(filtered)[1] === true && JSON.parse(filtered)[0].includes('done'),
        filtered
      );

      const drawer = await evaluate(
        cdp,
        sessionId,
        '(function () { document.getElementById("menu").click(); return JSON.stringify([document.getElementById("drawer").hidden, document.getElementById("menu").getAttribute("aria-expanded")]); })()'
      );
      check('the menu opens and says it is expanded', JSON.parse(drawer)[0] === false && JSON.parse(drawer)[1] === 'true', drawer);
    },
  });
} finally {
  server.close();
}

for (const { name, ok, detail } of checks) {
  console.log(`${ok ? 'PASS' : 'FAIL'} ${name}${ok ? '' : ' :: got ' + detail}`);
}

const totals = new Map();
for (const entry of result.scripts) {
  if (!entry.url) continue;
  let covered = 0;
  let total = 0;
  for (const fn of entry.functions) {
    for (const range of fn.ranges) {
      total += 1;
      if (range.count > 0) covered += 1;
    }
  }
  const previous = totals.get(entry.url) || { covered: 0, total: 0 };
  totals.set(entry.url, { covered: previous.covered + covered, total: previous.total + total });
}
const files = [...totals.entries()]
  .map(([url, counts]) => ({ url, ...counts }))
  .sort((a, b) => a.url.localeCompare(b.url));
const covered = files.reduce((n, f) => n + f.covered, 0);
const total = files.reduce((n, f) => n + f.total, 0);
console.log(`browser coverage (tindak browser-tasks): ${files.length} scripts, ranges ${covered}/${total}`);
for (const f of files) console.log(`  ${new URL(f.url).pathname} ${f.covered}/${f.total}`);
for (const error of result.consoleErrors) console.error(`page error: ${error}`);

process.exit(checks.every((c) => c.ok) ? 0 : 1);
