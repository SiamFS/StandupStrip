# Plan: mark a weekly summary as emailed only after the email was accepted

**Status:** Done (the user said "ok fix it" in chat on 2026-12-18)
**Date:** 2026-12-18
**Branch:** `fix/weekly-email-sent-flag`

## 1. Goal

`sentToOwner` on a weekly summary is `true` only when Brevo has accepted the email to the team owner.

## 2. Todo list

- [x] `EmailService.sendHtmlEmailTracked`: returns `CompletableFuture<Boolean>`, true on a 2xx from Brevo, false when email is not configured or the send failed; never completes exceptionally. `sendHtmlEmail` (fire and forget) delegates to it, so other emails are unchanged
- [x] `WeeklySummaryRepository.markSentToOwner(id)`: `@Modifying` JPQL update in its own transaction
- [x] `WeeklySummaryService`: after the commit, send; on `true` call `markSentToOwner`; wait up to 3 s so the response is usually accurate; a later answer is still recorded
- [x] Tests: accepted → marked; rejected/not configured → not marked; send throws → not marked; slow answer → response `false`, flag set when the answer arrives; `EmailServiceTest` (not configured → false); `WeeklySummaryRepositoryTest` on Testcontainers (only the target row changes)
- [x] `docs/API_CONTRACT.md` weekly generate: `sentToOwner` meaning; `AGENTS.md`: remove the "Weekly email flag" known issue, add this plan
- [x] Verify: full `./mvnw -q test`. Result 2026-12-18: 76 tests, 0 failures, 0 errors

## 3. Current state

- `WeeklySummaryService.java:112-120` called `sendWeeklySummaryEmail` and then set `sentToOwner = true`. `EmailService.sendHtmlEmail` (`EmailService.java:69-82`) only queues the send on an executor and returns at once, and returns silently when Brevo isn't configured, so the flag was `true` even when no email went out or Brevo rejected it.
- `frontend/app/teams/[id]/settings/page.tsx:279` shows a "Sent" badge from `sentToOwner`.

## 4. Scenarios and edge cases

- Brevo accepts within 3 s → response `true`, row `true`.
- Brevo accepts after 3 s (Render cold network, Brevo slow) → response `false`; the row becomes `true` when the answer arrives; the settings page shows "Sent" on its next load.
- Brevo returns non-2xx, times out (30 s client timeout), or throws → `false`, logged.
- Email not configured (local dev) → `false` immediately, no wait.
- The app restarts before Brevo answers → the row stays `false` (the email may still have gone out). Acceptable: the flag never claims a send that wasn't confirmed.

## 5. Risks

- Request time: at most 3 s more, only when Brevo is slow. Worst case with the AI fallback chain (2 × 10 s) stays under the frontend's 30 s abort.
- Brevo quota: unchanged; one email per weekly summary, as before.
- Security/data: no data migration; the update touches one row by id.

## 6. Decisions

| Decision | Alternatives | Choice and why |
|---|---|---|
| Learning the send result | Send synchronously in the request; a retry queue/outbox table | **Async send returning a future**: keeps the email off the request thread as before, with no new table or scheduler for a small app. An outbox is the robust option if email ever needs retries. |
| Response accuracy | Always return `false` and let the flag update later | **Wait up to 3 s**: Brevo usually answers well under a second, so the owner normally sees "Sent" straight away. |
| Updating the flag | Load and `save` the entity on the email thread | **Single `UPDATE … WHERE id`** in its own transaction: no stale-entity overwrite, nothing else on the row is touched. |

## 7. Docs consulted

`CompletableFuture.supplyAsync`, `exceptionally`, `completeOnTimeout` (JDK 21 API) and Spring Data JPA `@Modifying` queries with `@Transactional` on the repository method: standard APIs; the repository update is covered by a Testcontainers test.

## 8. Behaviour changes

- `sentToOwner` now reflects a confirmed send. Locally without Brevo it is `false` (it used to be `true`).

## 9. Deploy

None.

## 10. Git

One commit: `fix(weekly): mark summary as emailed only after brevo accepts it`.
