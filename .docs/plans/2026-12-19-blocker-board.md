# Plan: blocker board

**Status:** Done (commits, push, PR and merge on the user's "open pr and merge" in chat on 2026-12-20)
**Date:** 2026-12-19
**Branch:** `feat/blocker-board`

## 1. Goal

Blockers become something a team tracks until it's fixed, not a line that scrolls away in a standup:

- Every blocker a member reports in a standup appears on the team's **blocker board** as an open item: what it is, who reported it, and how many days it has been open.
- The reporter or the team owner marks a blocker **resolved**, with an optional note, and can reopen it.
- **Group by theme**: one AI call groups the open blockers into themes ("CI pipeline flaky: 3 blockers from 2 members"), so a repeated problem shows up as one theme.
- The team page shows an open-blocker count and the oldest blockers; the standup form shows the member's own open blockers with a one-click "Resolved".
- The blocker alert email to the owner is sent once per new blocker, with user text escaped (today it fires on every edit and isn't escaped).

**Brief check.** Idea 1 in `docs/proof_of_ideation/proof.pdf` asks the AI for a "list of blockers grouped by theme", and the brief favours "simple AI that adds real value (summarization, classification…)". `docs/bmad/project-brief.md` "Post-MVP Vision" lists "Blocker trend analysis (recurring blockers identified)". This feature matches both and stays inside the mandatory stack. It is step 4 of the CV roadmap agreed in chat on 2026-12-18 (CI → Flyway/Testcontainers → demo mode → **blocker board** → …); the user chose it ahead of demo mode on 2026-12-19.

## 2. Todo list

Backend
- [x] 1. `V3__blocker_board.sql`: `blockers` table, `blocker_theme_reports` table, indexes, backfill from existing standups
- [x] 2. Entities `Blocker`, `BlockerStatus`, `BlockerThemeReport`; repositories
- [x] 3. `BlockerText.isBlocker(text)`: decides whether blocker text is a real blocker ("None", "n/a", "-", … are not)
- [x] 4. `BlockerService`: open/update/remove a blocker from a standup's create/update/delete; list; resolve; reopen; permissions
- [x] 5. `StandupService`: call `BlockerService` from create/update/delete; send the alert only when a new blocker opens and the reporter isn't the owner
- [x] 6. `EmailService.sendBlockerAlert`: HTML-escape name, team and text; link to the board
- [x] 7. `ChatCompletionClient`: optional `response_format` (`json_schema`, `strict: true`)
- [x] 8. `AIService.groupBlockers`: model chain → validated themes, or `null` (no AI); `BlockerPrompts` (labels, caps, data rule)
- [x] 9. `BlockerThemeService`: cached report per team, regenerated only when the open set changed, at most once per 60 s per team
- [x] 10. `BlockerController` + DTOs + `EntityMapper` methods
- [x] 11. Tests (section 9)

Frontend
- [x] 12. `lib/types.ts`, `lib/endpoints.ts`
- [x] 13. Page `app/teams/[id]/blockers/page.tsx`: Open / Resolved, resolve dialog with note, reopen, Group by theme
- [x] 14. Team page card: open count, oldest 3, link to the board
- [x] 15. `CreateStandupModal`: "Your open blockers" with Resolved buttons
- [x] 16. Type check, lint, build; run locally and check every screen in the browser

Docs and wrap-up
- [x] 17. `docs/API_CONTRACT.md`, `docs/DECISIONS.md`, `backend/DATABASE_SCHEMA.md`, `README.md` feature list, `AGENTS.md` (section 1 AI row, 8 test count, 11 table)
- [x] 18. **Before merge (your approval for the run):** read-only count on Neon of the rows V3 will backfill
- [x] 19. Commits, push, PR (your approval for each)

## 3. Current state (read 2026-12-19)

- **Blockers are free text only:** `Standup.blockersText` (`entity/Standup.java:33-34`, `TEXT`, ≤ 1000 chars via `CreateStandupRequest.java:21`). Nothing tracks whether a blocker is still open.
- **Blocker alert:** `StandupService.createStandup` (`service/StandupService.java:57-70`) and `updateStandup` (`:96-109`) email the owner whenever `blockersText` is non-blank, so **every edit** of a standup with a blocker sends another alert, and the owner is alerted about their own blockers.
- **Alert email isn't escaped:** `EmailService.sendBlockerAlert` (`service/EmailService.java:267-291`) formats `userName`, `teamName` and `blockerText` into HTML as-is. A member can put HTML into the owner's inbox. The weekly email already escapes with `HtmlUtils.htmlEscape` (`WeeklySummaryService`).
- **Standup delete:** `StandupService.deleteStandup` (`:152-162`), own standups only. Update is allowed only for today's standup (`:85-88`).
- **AI:** `AIService.summarize` (`service/AIService.java:61-83`) tries `aiConfig.chatModels()` in order and falls back to a template; a 401/403 stops the chain. `ChatCompletionClient.complete(model, system, user)` (`service/ai/ChatCompletionClient.java:36-68`) sends `temperature`, `max_completion_tokens`, `reasoning_effort`, with no `response_format`. `SummaryPrompts` labels members "Member A…" and caps text to `AI_CHAT_MAX_INPUT_CHARS`.
- **JSON:** Jackson 3 (`tools.jackson.databind.json.JsonMapper` is already used in `src/main`).
- **Permissions pattern:** `TeamService.isTeamMember(userId, teamId)` (ACCEPTED only); owner = `team.getOwnerUserId()`.
- **Schema:** Flyway V1 (baseline), V2 (unique keys). No foreign keys anywhere yet.
- **Frontend:** the team page `app/teams/[id]/page.tsx` (594 lines) has stats cards, a members card and a daily-standups card in a 3-column grid; `isOwner` is computed at `:268`. `components/CreateStandupModal.tsx` has the blockers field (`:121`). UI kit: `components/ui` (Card, Button, badge, dialog, textarea, …), `lucide-react` icons, `sonner` toasts. Next.js 15.5.9, React 19.1.0.

## 4. Scenarios

**Member (ACCEPTED)**
- Posts a standup with a blocker → an OPEN blocker is created (reported on that date, by them); the owner gets one alert email.
- Posts with "None" / empty → no blocker.
- Edits today's standup: changes the blocker text → the open blocker's text is updated, **no new email**; clears it → the open blocker is removed; adds one where there was none → a new blocker + one email.
- Deletes today's standup → its open blocker is removed; a resolved one is kept, unlinked from the standup.
- Views the board (open and resolved), resolves or reopens **their own** blockers, runs Group by theme.
- Opens the standup form → sees their open blockers from earlier days and can resolve each in one click.

**Owner**
- Everything a member can do, and can resolve or reopen **any** blocker in the team.
- Doesn't receive an alert for their own blockers.

**Not allowed**
- PENDING / REJECTED / non-members: 403 on every blocker endpoint. Not logged in: 401.
- A member resolving someone else's blocker: 403. Resolving an already resolved blocker or reopening an open one: 400.
- Deleted team: 400 "Team has been deleted", like the other team endpoints. Unknown blocker or team: 404.

**Group by theme**
- AI configured and answers → themes saved and returned (`aiModel` = the model).
- AI unavailable, key rejected, timeout, or an answer that fails validation on both models → `themes: []`, `aiAvailable: false`; the UI shows the plain list with "Grouping is unavailable right now".
- No open blockers → no AI call, `themes: []`.
- Open set unchanged since the last report → the cached report is returned, no AI call.
- A refresh within 60 s of the last generation for that team → the cached report is returned with `nextRefreshAt`, no AI call.

**Failure paths**
- The alert email fails or Brevo isn't configured → logged; the standup and blocker are still saved.
- Two requests resolve the same blocker at once → the second gets 400 (status already RESOLVED), via an optimistic `@Version` check: a lost update becomes a 409 from the existing handler.

## 5. Edge cases

- **What counts as a blocker:** after trimming and lower-casing, text that is empty or only punctuation, or one of `none`, `no`, `nope`, `n/a`, `na`, `nil`, `nothing`, `no blockers`, `no blocker`, `none so far`, `not blocked`, is not a blocker. The standup text itself is never changed.
- **The same problem reported on several days** creates one blocker per standup. The board shows each with its age, and Group by theme puts them in one theme. Merging them automatically is out of scope (section 6).
- **Age** is `today − reportedOn` in days, using the server's date like the rest of the app (known issue "Server-time today").
- **Theme validation:** the AI only sees labels `B1…Bn`. The server maps them back to ids, drops unknown labels, keeps each blocker in at most one theme, and puts any blocker the AI left out into an "Other" theme. At most 8 themes, titles ≤ 80 chars, summaries ≤ 300 chars (truncated).
- **Large teams:** blocker texts are capped to `AI_CHAT_MAX_INPUT_CHARS` in total, shared fairly like `SummaryPrompts`; if more than 60 blockers are open, the 60 most recent are grouped and the response says how many were left out.
- **Prompt injection:** blocker text is data; the system prompt says so, and strict JSON output means the model can only return the schema.
- **Resolved list:** the last 30 days, newest first, at most 100.
- **A resolved blocker whose standup is edited:** editing the standup's blocker text does not reopen or change a resolved blocker; if the text is changed to a new blocker, a new one opens.

## 6. Risks

- **Security:** permissions are checked in `BlockerService` on every call, not in the UI. The alert email escaping closes an existing HTML injection. The resolution note is user text: length-limited (500), escaped by React when shown, and never sent to the AI.
- **Data:** V3 only creates tables and **inserts** backfill rows; it changes no existing row. Backfill: every standup whose blocker text counts as a blocker gets a blocker; those from the last 7 days are OPEN, older ones RESOLVED with the note "Closed automatically when the blocker board was introduced", so the board doesn't open with months-old items. The "counts as a blocker" rule is done in SQL in V3 with the same word list as `BlockerText`, and a test checks the two agree.
- **Production:** V3 runs on Neon at the first deploy. If it fails, the deploy doesn't start and Render keeps the old version. Before merging, a read-only count of the rows it will insert (your approval for that run).
- **Cost and quota:** Group by theme is the only new AI use: one call per change of the open set, at most one per minute per team, with output capped by `max_completion_tokens`. No AI call on standup submit. Email: fewer alerts than today (no repeats on edit, none to the owner about themselves).

## 7. Optimizations

- In scope: an index on `blockers (team_id, status)`; one `findAllById` for reporter and resolver names (no per-row lookups); the cached theme report with a fingerprint of the open set.
- Out of scope: automatic merging of repeated blockers (needs similarity matching; themes cover the need for now), blocker trends over time, Slack posting, a digest instead of per-blocker alerts.

## 8. Decisions

| Decision | Alternatives | Choice and why |
|---|---|---|
| Where blockers live | Keep parsing `blockersText` on every request; JSON column on `standups` | **A `blockers` table, one row per standup with a blocker** (`standup_id` unique). Status, resolver and note need their own columns; standups stay unchanged, and the daily/weekly summaries keep working from `blockersText`. |
| Link to the standup | No link; a cascade delete | **`standup_id` FK with `ON DELETE SET NULL`**: deleting a standup removes its *open* blocker in the service, while a resolved blocker keeps its history. This is the schema's first FK; the others stay out of scope. |
| Repeated blockers | Text-similarity merge; a "still blocked" toggle in the form | **One row per report + AI themes**: no fuzzy matching to get wrong; the form's "Your open blockers" lets members close old ones. |
| Who resolves | Owner only; anyone in the team | **Reporter or owner**: the reporter knows when it's fixed, the owner can tidy up; nobody can close a teammate's blocker unseen. |
| AI output format | Markdown parsed with regex; `json_object` mode | **`json_schema` with `strict: true`**: both configured models support strict mode on Groq (structured-outputs docs), which "never errors or produces invalid JSON", and the server still validates the content. |
| When grouping runs | On every standup submit; nightly | **On demand, cached by the open set, ≤ 1 per minute per team**: no quota use unless someone looks, and repeat views are free. Render free sleeps, so nightly jobs aren't reliable. |
| Without AI | A keyword-based template grouping | **No themes, plain list**: a weak grouping would mislead; the board is fully usable without AI. |
| Alert email | Daily digest | **Keep per-blocker alerts**, sent once per new blocker and escaped. A digest is a separate feature. |
| Theme cache | In memory | **Table `blocker_theme_reports`** (one row per team): survives Render restarts and cold starts. |

## 9. Official docs consulted (2026-12-19)

- Groq Structured Outputs, https://console.groq.com/docs/structured-outputs.md: `response_format: {type: "json_schema", json_schema: {name, strict, schema}}`; strict mode supported for `openai/gpt-oss-120b` and `openai/gpt-oss-20b`; strict requires every field `required` and `additionalProperties: false`; not supported with streaming or tool use. To save under `.docs/reference/groq-api-2026-12/structured-outputs.md` when work starts.
- Groq API reference (saved 2026-12-18, `.docs/reference/groq-api-2026-12/api-reference.md:82`): `response_format` options; `json_schema` preferred over `json_object` where supported.
- To check during implementation against the installed versions (Spring Boot 4.0.1, Hibernate 7.2.0, Spring Data JPA from the Boot BOM, Jackson 3, Next.js 15.5.9): `@Version` optimistic locking and `ObjectOptimisticLockingFailureException`; Jackson 3 `JsonMapper.readValue` into records; Flyway SQL migration with `INSERT … SELECT`; the Next.js App Router dynamic route `app/teams/[id]/blockers/page.tsx` with `useParams`.

## 10. Test strategy

Backend unit tests (no database):
- `BlockerTextTest`: "None", "n/a", "-", "  ", "No blockers." are not blockers; "Waiting on API keys" is.
- `BlockerServiceTest`: create/update/clear/delete lifecycle from standups; resolved blocker untouched by a standup edit; resolve and reopen rules (reporter, owner, other member 403, non-member 403, wrong state 400, deleted team 400).
- `StandupServiceTest` (new): alert sent once on a new blocker, not on edit, not to the owner about themselves; never for "None".
- `EmailServiceTest`: `sendBlockerAlert` escapes `<script>` in name, team and text.
- `ChatCompletionClientTest`: the request body carries `response_format` with the schema when given, and is unchanged otherwise (existing stub server).
- `BlockerPromptsTest`: labels, no names or emails, cap respected, data rule present.
- `AIServiceTest`: themes parsed; unknown labels dropped; duplicates removed; missing blockers go to "Other"; invalid JSON or schema mismatch → next model → `null`.
- `BlockerThemeServiceTest`: cache hit when the open set is unchanged; regenerate when it changed; cooldown returns the cache; no AI call with zero open blockers.

Database tests (Testcontainers):
- `DatabaseMigrationTest`: versions 1, 2, 3 applied; the V3 backfill on seeded standups: last 7 days → OPEN, older → RESOLVED, "None"-type text → no row; the SQL word list agrees with `BlockerText`.
- `BlockerRepositoryTest`: list by team and status; `ON DELETE SET NULL` when a standup is deleted.

Controller:
- `BlockerControllerTest`: 401 without a token; JSON shape of the list.

Frontend: no test runner exists (known gap). Verified by `npx tsc --noEmit`, `npm run lint`, `npm run build`, and by running both apps locally against a throwaway PostgreSQL and checking every scenario in section 4 in the browser: owner and member accounts, resolve, reopen, theme grouping with AI off (template message) and, with your approval, one real Groq call.

## 11. User-visible and API changes

New endpoints (all need a JWT; members of the team only):
- `GET /api/blockers/teams/{teamId}?status=OPEN|RESOLVED` (default OPEN)
- `POST /api/blockers/{blockerId}/resolve` body `{ "note": "optional, ≤ 500" }`
- `POST /api/blockers/{blockerId}/reopen`
- `GET /api/blockers/teams/{teamId}/themes`: the cached report (may be stale, flagged)
- `POST /api/blockers/teams/{teamId}/themes`: regenerate if the open set changed and the cooldown has passed

UI: the new Blockers page, a Blockers card on the team page, "Your open blockers" in the standup form. Owners get fewer, safer alert emails, linking to the board. Existing endpoints don't change.

## 12. Deploy and config

- No new env vars; uses the existing `AI_CHAT_*` settings.
- V3 runs on Neon at startup (create tables, backfill). Read-only pre-merge count (step 18).
- Vercel builds the frontend as usual.

## 13. Git

Branch `feat/blocker-board`, three commits, each building and passing its tests:
1. `feat(blockers): track standup blockers until they are resolved`: V3, entities, `BlockerText`, `BlockerService`, `StandupService` changes, escaped alert, controller (list/resolve/reopen), tests.
2. `feat(blockers): group open blockers by theme with ai`: `response_format` support, `BlockerPrompts`, `AIService.groupBlockers`, `BlockerThemeService`, theme endpoints, tests.
3. `feat(ui): add the blocker board, team page card and open blockers in the standup form`: frontend, plus docs (`API_CONTRACT`, `DECISIONS`, `DATABASE_SCHEMA`, `README`, `AGENTS.md`), and this plan.

## 14. AGENTS.md

- Section 1: the AI row mentions blocker theme grouping (`json_schema`, strict) next to summaries.
- Section 8: the backend test count after this work.
- Section 11: add this plan to the table.

## 15. Implementation

Following the user's workflow, Claude writes exact task specs and OpenCode with DeepSeek writes the code; Claude reviews every diff and reruns all verification itself.

## 16. Verification results (2026-12-19)

- Backend: `./mvnw -q test` → 152 tests, 0 failures, 0 errors, 0 skipped (Testcontainers `postgres:17`).
- Frontend: `npx tsc --noEmit` exit 0; `npm run lint` 0 errors, 33 warnings (the same warnings as on `main`); `npm run build` compiled.
- Local end-to-end run (jar on a throwaway `postgres:17` container, `next dev`, Brevo unset, real Groq key, test accounts on `example.test`):
  - API: blocker opened from a standup, "None." ignored, edit updates text without a duplicate, outsider 403, no token 401, bad status 400, member cannot resolve the owner's blocker 403, note over 500 chars 400, reporter resolve trims the note, resolve twice 400, owner reopen and resolve, resolved list, deleting a standup keeps its resolved blocker unlinked.
  - Themes: Regroup called `openai/gpt-oss-120b` once and returned two themes; a second refresh with the same open set reused the cached report (no AI call); after a resolve, GET marks the report stale and hides the resolved blocker; cooldown text shown. Two Groq calls in total.
  - Browser (headless Chrome): team page card, board Open/Resolved tabs, age badges, Resolve only on own blockers for a member and on all for the owner, resolve dialog with note and counter, list updates after resolve, standup form shows "Your open blockers". No console errors.
  - Found and fixed: `generatedAt` and `resolvedAt` are truncated to microseconds, so a response matches what PostgreSQL returns on a later read.
- Production (read-only transaction, nothing written): Flyway is at V2; V3 will add 10 blockers, all RESOLVED (10 of the 13 standups have real blocker text, and none of those is from the last 7 days), so no team sees an open blocker it did not expect.
