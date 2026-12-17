# Plan: use the unslop skill for UI polish work

**Status:** Done (approved in chat on 2026-12-18; PR #12 merged)
**Date:** 2026-12-18
**Branch:** `docs/unslop-ui-skill`

## Goal

Tell agents in `AGENTS.md` to use the `unslop` skill when a task polishes, cleans up or redesigns a frontend screen, and set the project rules it must follow. This is a short plan: the change is docs only (`AGENTS.md`, `.gitignore`).

## Context

- `unslop` (https://github.com/heydamir/unslop, CC BY 4.0) is a skill that audits AI-looking UI, proposes a design direction, then fixes spacing, color, icons, copy, type, layout, details, visuals and motion in passes.
- The user installed it on 2026-12-18 as a Claude Code plugin at **user scope** (`unslop@heydamir`). It is not part of this repository, so other agents and machines may not have it.
- The plugin contains only a skill: no hooks, no MCP server. Optional scripts take live-site snapshots and render story videos; they need Playwright and ffmpeg.
- The brief asks for an app that hiring managers can demo, so UI quality is in scope for the product.
- Things in the skill that clash with this repository's rules, and how the new text handles them:
  - Its README installs Playwright with `npm install -D playwright` in the project folder. In `frontend/` that would change `package.json` without a plan (section 6, Dependencies).
  - Story mode writes an `unslop-story/` folder into the project.
  - It can generate images through paid services. It asks first, which matches section 7.
  - It may swap the font. The frontend loads Geist through `next/font/google` (`frontend/app/layout.tsx:2`), so a swap needs no new dependency, but it is a visible design change and belongs in the plan.
  - Its "stop after the direction and wait for the user" step fits section 4: the audit and direction become part of the plan.

## Change

1. **`AGENTS.md` section 6:** add this bullet after "Consistency":

   > - **UI polish: use the `unslop` skill.** When a task polishes, cleans up or redesigns a frontend screen, or the screen shows AI-looking UI (purple gradients, glows, gradient text, emoji labels, uppercase tracked labels, uneven spacing), use the `unslop` skill if your agent has it: `/unslop` in Claude Code, `$unslop` in Codex. It is installed per user, not by this repository. If it is missing, say so in chat; the user installs it with `claude plugin marketplace add heydamir/unslop` and then `claude plugin install unslop@heydamir`.
   >   - Its audit and proposed direction go into the plan (section 4). Approval of the plan is the go-ahead it asks for; it never replaces the plan.
   >   - Stay in the stack: Tailwind CSS 3, the components in `frontend/components/ui`, fonts through `next/font`. A new npm package follows the Dependencies rule above.
   >   - Keep what the product is: features, data, permissions and section order stay unless the plan says otherwise.
   >   - Never run its `npm install -D playwright` in `frontend/`. Live-site snapshots and story videos need the user's approval for that run, and their output (`unslop-story/`, screenshots, videos) is never committed.
   >   - Generating an image through a paid service needs approval for each image (section 7).
   >   - Verify with the frontend type check, lint and build (section 8), and look at the changed screen in the running app before calling it done.

2. **`.gitignore`:** add `unslop-story/` under a short comment, so story output cannot be committed by accident.

## Not changed

- The planned-work table in section 11 lists feature plans; this docs-only plan is not added to it.
- No skill files are copied into the repository, and `.claude/settings.json` is not created. A project-scope install would push the plugin onto every contributor; that is the user's decision.

## Risks

- **Third-party instructions:** the skill text is from an outside author. The new bullet makes `AGENTS.md` and the plan the authority over it.
- **Version drift:** the plugin can auto-update. The rules above are about this repository's limits, not the skill's internals, so they stay valid if it changes.

## Verification

- `git diff` shows only the two changes above.
- `git check-ignore -v unslop-story/x` prints the new `.gitignore` rule.
- No code changes, so no build or test runs are needed.

## Git

- Branch `docs/unslop-ui-skill` from an up-to-date `main`.
- One commit, after approval: `docs: use the unslop skill for ui polish work`, with this plan, `AGENTS.md` and `.gitignore`. The untracked Groq plan is not staged.
- Push and PR only after a separate approval.

## Progress

- [x] Plan approved
- [x] Branch created, `AGENTS.md` and `.gitignore` edited
- [x] Verification run: `git diff` shows only the two changes; `git check-ignore -v unslop-story/x` prints `.gitignore:5:unslop-story/`
- [x] Commit (approval): `323efca`
- [x] Push and PR (approval): PR #12, merged as `9f9543f` at the user's request
