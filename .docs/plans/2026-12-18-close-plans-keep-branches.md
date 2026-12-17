# Plan: keep branches after a merge, and bring plan statuses up to date

**Status:** In progress (approved in chat on 2026-12-18)
**Date:** 2026-12-18
**Branch:** `docs/close-plans-keep-branches`

## Goal

Short plan, docs only.
1. **Keep branches.** The user keeps every branch after a merge ("why dlt branch never do it ok", 2026-12-18). `AGENTS.md` still tells agents to delete local branches after a merge, so it now conflicts with the user's wish.
2. **Plan statuses.** Bring the unslop and Lombok plans, and the planned-work table, in line with what actually happened.

## Changes

- **`AGENTS.md` section 7, "Destructive commands":** remove "deleting branches" from the ask-first list, and add: "Never delete branches, local or on GitHub, even after a merge."
- **`AGENTS.md` section 9:** replace "After a merge, delete local branches only after you confirm the PR is merged." with "After a merge, keep the branch, locally and on GitHub. Switch back to `main` and pull."
- **`.docs/plans/2026-12-18-unslop-ui-skill.md`:** status `Done`; commit, push and PR ticked (commit `323efca`, PR #12 merged as `9f9543f`).
- **`.docs/plans/2026-12-18-lombok-jdk27-editor-support.md`:**
  - Editor item ticked: on 2026-12-18 `getDiagnostics` showed no errors in `EmailService.java`.
  - Commits, push and PR ticked: PR #11 merged as `ed1382a`.
  - Status stays `In progress`, because the Render (JDK 21) build is still unconfirmed. GitHub shows only a Vercel status for `ed1382a`, and Render's result is not visible from here.
- **`AGENTS.md` section 11:** add the unslop plan and this plan to the planned-work table as `Done`; the Lombok row reads "In progress: Render JDK 21 build not yet confirmed".

## Verification

- `git diff` shows only the changes above.
- `grep -n -i "delet.*branch\|branch.*delet" AGENTS.md` shows only the new "never delete" wording.

## Git

- Branch `docs/close-plans-keep-branches` from an up-to-date `main`.
- One commit: `docs: keep branches after merge and update plan statuses`.
- Commit, push, PR and merge each follow the user's approval in chat. The branch is kept after the merge.

## Progress

- [x] Plan approved
- [x] Branch created
- [x] Edits made and verified
- [x] Commit (approval)
- [ ] Push, PR, merge (approval)
