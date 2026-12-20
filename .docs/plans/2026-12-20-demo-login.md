# Demo login with seeded data

**Status:** Done (PR and merge on the user's "open pr and merge it" in chat on 2026-12-20)

## 1. Goal

A hiring manager opens the site and clicks "Try as team owner" or "Try as team member" on the login page. They land in a demo team with two weeks of realistic standups, open and resolved blockers and a pending member, without registering. The brief asks for "an app that hiring managers can demo".

## 2. Current state (read 2026-12-20)

- Login is email and password only (`AuthController.java:31`, `AuthService.login`); no demo path.
- `users` has no way to mark a demo account (`V1__baseline.sql`, `entity/User.java`).
- Actions that send email: registration and verification, password reset (`AuthService`), invites (`TeamService.addMember:178`), reminders (`ReminderService`), weekly summary (`WeeklySummaryService` → `EmailService.sendHtmlEmailTracked`), blocker alerts (`StandupService`). All go through `EmailService.sendHtmlEmail` or `sendHtmlEmailTracked`.
- `GlobalExceptionHandler` maps `ForbiddenException` to 403.
- There is no rate limiting. Daily summaries call Groq on each click and fall back to a template when the quota is spent.

## 3. Design

- **Demo accounts.** Five users with `users.demo = true` (V4), emails on `demo.example.com` (reserved by RFC 2606, cannot receive mail) and random unusable passwords. The only way in is `POST /api/auth/demo`.
  - Maya Chen (owner), Arif Rahman, Priya Nair, Daniel Okafor, Sofia Alvarez.
  - Team "Northwind Platform", owned by Maya.
- **Seed and reset.** With `DEMO_ENABLED=true`, an `ApplicationRunner` resets the demo team on every startup. Render free restarts after idle, so the demo stays fresh and dated relative to "today".
  - It deletes only that team's blockers, theme report, summaries and standups, then recreates them.
  - Users and the team keep their ids, so open browser sessions keep working.
  - If a demo email already belongs to a non-demo user, it logs an error and seeds nothing.
- **Seed content.**
  - 14 days of standups per member, with a few days skipped for realism.
  - Today: Maya, Arif and Priya have posted; Daniel and Sofia are pending.
  - Blockers created through `BlockerService.syncFromStandup` (no email):
    - open: CI timeouts (Arif, twice), invoice settings designs (Priya), staging DB credentials (Daniel), CI disk space (Sofia);
    - older ones resolved by Maya with a note.
- **Login.** `GET /api/auth/demo` → `{ "enabled": true|false }`. `POST /api/auth/demo` with `{ "role": "OWNER" | "MEMBER" }` → the usual `AuthResponse` for Maya or Arif. It returns 404 when the demo is off and 400 for another role.
- **Guards** (server-side, 403 "This isn't available in the demo"):
  - Demo users cannot: update their profile; create, rename or delete teams; add or remove members; join a team by code; accept or decline invitations; send reminders.
  - Nobody can join the demo team by code.
  - Password reset and resend-verification do nothing for a demo user, with the same response as for an unknown email.
- **Allowed in the demo:** post, edit and delete standups; resolve and reopen blockers; daily and weekly summaries; group by theme.
- **Email safety net.** `EmailService` never sends to reserved domains (`example.com`, `example.net`, `example.org` and their subdomains; the `.test`, `.example`, `.invalid` and `.localhost` TLDs).
  - It logs the skip, and the tracked send returns `false`, so the weekly summary is not marked emailed.
  - This also protects any other test address.
- **Frontend.**
  - The login page shows an "Explore the demo" section only when `GET /api/auth/demo` says it's enabled.
  - Signed-in demo users see a thin banner: "You're using the demo team. Changes reset when the server restarts, and no emails are sent."
  - `UserResponse` gains `demo`.

## 4. Scenarios

- Visitor tries the demo as owner: sees the team page with 3 of 5 posted, the open-blockers card and the board, and can generate summaries and regroup themes.
- As member (Arif): sees "Your open blockers" in the standup form, can resolve his own blockers but not others'.
- Demo user tries to invite, remind, rename the team or edit the profile: 403 with a clear message, shown as a toast.
- A real user gets the demo team's invite code and tries to join: 403.
- Demo off (`DEMO_ENABLED` unset): no section on the login page; `POST /api/auth/demo` 404; nothing is seeded.
- Restart: the demo team is reset; visitors' changes disappear; real teams are untouched.
- Two instances start at once: not possible on Render free (one instance); the reset runs in one transaction.

## 5. Edge cases

- Today's standup by a demo visitor collides with a seeded one: the visitor edits it instead (the existing "one per day" rule).
- A JWT for a demo user stays valid across resets, because user ids are stable.
- Groq quota: demo visitors can spend it, and summaries then fall back to the template; regrouping has its per-team cooldown.

## 6. Risks

- **Production writes:** the startup reset deletes and re-inserts rows on Neon, but only rows whose `team_id` is the demo team, found by its demo owner. Real data is never touched, and tests prove it.
- **Abuse:** a public account can post text that other visitors see until the next restart. Accepted for a demo; the data is short-lived.
- **Email:** blocked by the guards and the reserved-domain net.
- **AI quota:** see edge cases.

## 7. Decisions

- **Startup reset vs a one-off SQL seed.** A one-off seed goes stale, because dates are relative to the seed day, and visitors' edits accumulate. A startup reset keeps it current at no cost on Render free.
- **`users.demo` column vs a list of emails in config.** The column is explicit, queryable and testable.
- **Endpoint vs a shared demo password on the login page.** The endpoint publishes no password and can be switched off.
- **Reserved-domain net in `EmailService`.** A guard per action is easy to miss in future code; the net is the backstop.

## 8. Official docs consulted

- RFC 2606 (Reserved Top Level DNS Names): `example.com/.net/.org` and the `.test`, `.example`, `.invalid` and `.localhost` TLDs.
- Spring Boot 4 `ApplicationRunner`.

## 9. Tests

- `DemoDataServiceTest` (Testcontainers):
  - reset creates 5 demo users, 1 team and 5 accepted members, with today's standups for 3 of them and the expected open blockers;
  - a second reset gives the same counts;
  - a real team's standups are untouched;
  - a non-demo user holding a demo email stops the seed.
- `AuthServiceTest`: demo login for OWNER and MEMBER; 404 when disabled; 400 for a bad role; password reset for a demo user sends nothing.
- `TeamServiceTest`: demo user can't create a team or add a member; a real user can't join the demo team by code.
- `ReminderService`: demo user gets 403.
- `UserServiceTest`: a demo user's profile update gets 403.
- `EmailServiceTest`: reserved domains are skipped (no HTTP call), and the tracked send returns false.
- Frontend: type check, lint, build; a local click-through of both demo roles.

## 10. API and user-visible changes

- New `GET` and `POST /api/auth/demo`. `UserResponse.demo`.
- Demo users get 403 on the guarded actions.
- Login page section and demo banner.

## 11. Deploy and config

- New env var `DEMO_ENABLED` (default `false`): add it to `backend/.env.example`, the README and `render.yaml` (`true`).
- On Render it must be set to `true` by the user (Render settings are the user's to change), unless the Blueprint sync applies `render.yaml`.
- After deploy, the first startup seeds the demo rows on Neon. Then check: `POST /api/auth/demo` works, and a read-only count shows only the demo team's rows were added.

## 12. Git

Branch `feat/demo-login`, two commits:
1. `feat(demo): seed a demo team and let visitors sign in to it`: backend, V4, tests.
2. `feat(ui): add demo sign-in buttons and a demo banner`: frontend and docs.

## 13. AGENTS.md

Add `DEMO_ENABLED` to configuration, a note that demo users exist and guards live in services, this plan in section 11, and the test count.

## Checklist

- [x] 1. V4, `User.demo`, `UserResponse.demo`
- [x] 2. `DemoDataService` + startup runner
- [x] 3. `/api/auth/demo` GET/POST
- [x] 4. Guards and the email safety net
- [x] 5. Backend tests
- [x] 6. Frontend: login section, auth context, banner
- [x] 7. Docs
- [x] 8. Full verification and local click-through
- [x] 9. Commit, push, PR, merge (2026-12-20); the production seed runs once `DEMO_ENABLED=true` is set on Render

## 14. Verification results (2026-12-20)

- Backend `./mvnw -q test`: 183 tests, 0 failures (on top of `main` with the timezone fix).
- Frontend: `npx tsc --noEmit` clean; `npm run lint` 0 errors, 32 warnings; `npm run build` passes.
- Local run (jar, throwaway `postgres:17`, `DEMO_ENABLED=true`, no Brevo, no AI key):
  - startup log: "Demo team Northwind Platform reset: 66 standups, 5 open blockers";
  - `GET /api/auth/demo` `{"enabled":true}`; `POST` with OWNER returns Maya with `demo: true`; role ADMIN 400;
  - as the demo owner, invite, create team and remind-all each return 403 "This isn't available in the demo";
  - a registered real user joining the demo team by its invite code gets 403;
  - headless Chrome: the login page shows "Explore the demo"; "Try as team owner" opens the app with the demo banner; the team page shows 5 members, 3 posted, 2 pending, 5 open blockers and the heatmap; "Try as team member" opens Arif's view without member-management controls. No console errors.
