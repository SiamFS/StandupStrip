# Remove the public /test-email endpoint

**Status:** In progress (found while planning the demo login on 2026-12-20; the user has asked for work to go ahead without approval questions)

## 1. Goal

Close an open email relay: `GET /test-email?to=<address>` sends an email through the project's Brevo account to any address, with no login.

## 2. Current state (read 2026-12-20)

- `BackendController.java:62-94`: `testEmail(@RequestParam String to)` calls `emailService.sendHtmlEmail(to, ...)` and returns the exception message on failure.
- `SecurityConfig.java:80`: `/test-email` is in the `permitAll()` list.
- Production: the route exists (`GET /test-email` without `to` returns 500). No test email was sent while checking.
- Nothing else uses it: no frontend call, no docs, no tests.

## 3. Scenarios and risks

- Anyone could send mail as StandUpStrip to any address: spam, spent Brevo quota, a damaged sender reputation and blocked sending for real invites and reminders. It also leaked exception class names.
- After the fix, the route no longer exists and is not public, so an anonymous call gets 401 from the security chain, like any other unknown route.

## 4. Decision

Delete the endpoint instead of protecting it. Email setup is visible in the startup log (`EmailService` prints whether Brevo is configured), and real sends (invites, reminders) prove delivery. An admin-only test route would need roles, which this app does not have.

## 5. Tests

`PublicEndpointSecurityTest` (full context, real security filter chain): `/health` is public; `/test-email?to=...` without a token is 401. On the old code the second test fails with 200.

## 6. Git

Branch `fix/remove-test-email-endpoint`, one commit: `fix(security): remove the public test email endpoint`.

## 7. AGENTS.md

Add this plan to section 11 and update the test count.

## Checklist

- [x] 1. Remove the endpoint and its `permitAll` entry
- [x] 2. Add `PublicEndpointSecurityTest` and see it fail on the old code
- [x] 3. Full backend suite: 154 tests, 0 failures (2026-12-20)
- [ ] 4. Commit, push, PR, merge (on the user's say)
