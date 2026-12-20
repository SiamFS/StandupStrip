# Demo buttons fill in the sign-in form, and a note while the server wakes up

**Status:** Done (the user asked in chat on 2026-12-20: "should fill up info, not auto login", and earlier "ok do it" for the waking note)

## 1. Goal

- The demo buttons on the login page fill in the email and password of a demo account; the visitor presses Sign In. No automatic sign-in.
- While the backend wakes up (Render free tier, up to a minute), the login page shows a short note instead of a blank space where the demo section will appear.

## 2. Current state (read 2026-12-20)

- `POST /api/auth/demo` (`AuthController`, `AuthService.demoLogin`) returns a token for the owner or member without a password; `DemoLogin.tsx` calls it through `AuthContext.loginAsDemo`.
- Demo users get a random unusable password (`DemoDataService.ensureDemoUser`).
- `DemoLogin.tsx` renders nothing until `GET /api/auth/demo` answers `{ enabled }`.
- Guards: demo users can't update their profile (which is where the password changes), password reset does nothing for them (`AuthService`, `DemoGuard`).

## 3. Design

- `DemoAccounts.PASSWORD` (`demo1234`): public by design.
- `DemoDataService` sets it on new demo users and re-sets it on existing ones whose hash doesn't match, so production accounts created with random passwords switch over on the next reset.
- `GET /api/auth/demo` → `{ enabled, accounts: [{ role, name, email, password }] }`: owner and member while on; `{ enabled: false, accounts: [] }` when off.
- `POST /api/auth/demo`, `DemoLoginRequest`, `AuthService.demoLogin` and `isDemoEnabled` are removed; the frontend's `loginAsDemo` too.
- `DemoLogin` takes `onFill(email, password)`; the login page passes `formik.setValues`.
  - Buttons: "Fill in team owner", "Fill in team member".
  - After a click: "Filled in Maya Chen (team owner). Press Sign In."
- Waking note: after 1.5 s without an answer, a muted spinner line says "Waking up the demo server. This can take up to a minute."

## 4. Scenarios and edge cases

- Demo on: fill → Sign In → the normal login → the app with the demo banner.
- Demo off or the request fails: nothing shows; no note after the answer.
- A visitor edits the filled password: normal login error.
- The production accounts created by #26 had random passwords: the next reset sets the shared one. The reset runs on startup, and this deploy restarts the service.

## 5. Risks

- The password is public, but demo users cannot change their profile or password, reset it, send email or change teams, and their data resets on restart.
- Removing `POST /api/auth/demo` is an API change, but nothing else uses it; it shipped the same day.

## 6. Decisions

See `docs/DECISIONS.md` (2026-12-20, "Demo buttons fill in the sign-in form"). The waking note is delayed by 1.5 s, so fast answers don't flash.

## 7. Tests

- `AuthServiceTest`: demo info lists owner and member with the shared password when on; empty when off.
- `AuthControllerTest`: `GET /api/auth/demo` returns the accounts; `POST /api/auth/demo` is 405.
- `DemoDataServiceTest`: after a reset every demo user signs in with the shared password, including one that had another password before.
- Frontend: type check, lint, build. In the browser: the waking note with a slow backend, and filling and signing in as owner and member.

## 8. Docs

`docs/API_CONTRACT.md`, `docs/DECISIONS.md`, `README.md`, `AGENTS.md`.

## 9. Git

Branch `feat/demo-fill-credentials`, one commit: `feat(demo): fill in demo account details instead of signing in automatically`.

## Checklist

- [x] 1. Backend: shared password, `GET /api/auth/demo` accounts, remove `POST`
- [x] 2. Frontend: fill the form, waking note, remove `loginAsDemo`
- [x] 3. Docs
- [x] 4. Verify: backend 181 tests, 0 failures; frontend type check, lint (0 errors) and build pass
- [x] 5. Commit, push, PR, merge (on the user's say)
