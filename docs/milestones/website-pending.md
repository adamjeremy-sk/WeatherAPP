# Website changes waiting for Adam
Adam decided on 2026-12-15 that the root `*.html` pages (the live website) are not changed while he is away. Each gate that would change what a page says adds its wording here. At the next release Adam approves or edits it; then the Orchestrator applies it to the pages, together with the changelog for the new version.

Format: gate, page, then the proposed text (or the change in one line).

## Pending
Nothing. All earlier items went live with 0.10.0 (2026-12-23).

- **Rule from now on (D9)**: when a root page changes, its page in `app/src/main/assets/pages/` changes in the same commit; `InfoPageSyncTest` checks headings and links only, not the body text.

## Done after 0.10.0 (2026-12-23)
The roadmap wording, the changelog intro and the 7 days in privacy policy 8.1: Adam left them to the Orchestrator (20:08); applied the same evening to the pages and to the bundled copies.
