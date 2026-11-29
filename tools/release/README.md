# tools/release - checked site publication and release verification

Small scripts that make publishing the tindak site to GitHub Pages
repeatable and safe. They encode the two lessons from manual publication
mistakes:

1. **Check the repository before pushing.** Publishing from a checkout
   whose `origin` is a local review clone instead of GitHub must fail
   before anything is committed.
2. **Pushed is not live.** A push only starts a Pages deployment; the old
   page is served until it finishes. Always confirm what the public URL
   actually serves.

History: the review-canvas staging and live-verify scripts (`stage_pages.sh`,
`verify_live.sh` and their offline tests in `test_release_scripts.sh`) were
removed together with the review canvas itself on 2026-11-29; tag
`archive/webxdc-web-final` is the last commit that has them.

Normally you do not run these by hand: `.github/workflows/review-pages.yml`
stages and publishes on every push to `main` that touches the browser task
app, the review prototype or the shared-list simulation. The workflow is
split in two for security: the `build` job (contents: read only) stages the
site, and the `deploy` job (pages: write + id-token: write) only deploys the
uploaded artifact. The scripts stay usable standalone for a manual publish.

## stage-demo-pages.sh SOURCE_DIR PAGES_CHECKOUT

Stages `demos-shared-list-simulation/` under `shared-list-simulation/` in a
gh-pages checkout, refusing an unexpected origin, a wrong branch, or any
change outside the approved additive paths.

## stage-task-pages.sh SOURCE_DIR PAGES_CHECKOUT

Stages only the browser task app's site assets (`index.html`, `style.css`,
`app.mjs`, `model.mjs`) under `tasks/`. Tests, screenshots and backups are
deliberately not copied.

## stage-homepage.sh SOURCE_DIR PAGES_CHECKOUT

Copies the review prototype (`review-prototype/`) under `review/` and makes
the browser task app the site homepage at the root `index.html`.

## verify_apk.py, test_verify_apk.py and fixtures/

Android release-candidate verification (package ID, version, label, icon),
run by `family-name-check.yml`.

None of these scripts use or store credentials, tokens or secrets.
Publishing uses the workflow's own `GITHUB_TOKEN`; a manual run uses the
operator's existing git login.
