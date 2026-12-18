# Plan: login must not reveal which emails have accounts

**Status:** Done (the user said "ok fix it" in chat on 2026-12-18)
**Date:** 2026-12-18
**Branch:** `fix/login-account-enumeration`

## 1. Goal

`POST /api/auth/login` gives the same answer for an unknown email and a wrong password, so nobody can use it to check which emails are registered.

## 2. Todo list

- [x] Reproduce on production: an unknown email returned `404 "User not found with email: nobody@example.invalid"` (2026-12-18, after the PR #18 deploy)
- [x] `AuthService.login`: look the user up with `userRepository.findByEmailIgnoreCase`; unknown email and wrong password both throw `UnauthorizedException("Invalid email or password")` (401)
- [x] Check the password **before** the verified flag, so "Email not verified" is shown only to someone who knows the password
- [x] Unknown email still runs one BCrypt comparison against a dummy hash, so response time doesn't reveal the answer either
- [x] `AuthServiceTest`: unknown email; wrong password; unverified with wrong password; unverified with right password; success
- [x] `docs/API_CONTRACT.md` login errors: add 401 "Email not verified" (only after a correct password)
- [x] Bookkeeping from PR #18: mark `2026-12-18-flyway-testcontainers.md` Done and tick items 14–15; AGENTS.md planned-work rows
- [x] Verify: targeted tests, full `./mvnw -q test`. Result 2026-12-18: AuthServiceTest 8/8, full suite 71 tests, 0 failures, 0 errors

## 3. Current state

- `AuthService.java:61-79`: `userService.findByEmail` throws `ResourceNotFoundException("User not found with email: …")` → 404 (`UserService.java:63-66`). The verified check (`:66`) runs before the password check (`:71`), so an unverified account is revealed without a password.
- `frontend/app/login/page.tsx:61-64` shows the backend message as-is and styles messages containing "verify"; no frontend change is needed.
- `frontend/lib/api.ts` skips the session-expired redirect for `/api/auth/` 401s, so a failed login stays on the page.
- Password reset already answers the same way for unknown emails (`AuthService.initiatePasswordReset`).

## 4. Scenarios and edge cases

- Unknown email → 401 "Invalid email or password" (was 404 with the email echoed).
- Known email, wrong password → 401, same message (unchanged).
- Unverified, wrong password → 401 "Invalid email or password" (was "Email not verified").
- Unverified, right password → 401 "Email not verified. Please check your inbox." (unchanged).
- Correct login → token (unchanged). Email lookup stays case-insensitive.

## 5. Risks

- Security: closes the enumeration through login. **Out of scope, noted for later:** registration still answers "Email already registered" (fixing it needs an email-first sign-up flow), and the owner-only "add member by email" returns "User not found with email" to authenticated team owners.
- Cost: one extra BCrypt hash, computed once, for the dummy comparison. No data or config changes.

## 6. Decisions

| Decision | Alternatives | Choice and why |
|---|---|---|
| Timing | Ignore timing | **Dummy BCrypt comparison** for unknown emails: one line, and without it the fast 401 for unknown emails still reveals the answer. |
| Dummy hash | Hard-coded BCrypt string | **Encode a random value once with the app's own `PasswordEncoder`**, so it always matches the configured algorithm and cost. |
| Lookup | Keep `userService.findByEmail` and catch the 404 | **`userRepository.findByEmailIgnoreCase`** (already injected): no exception used for control flow. |

## 7. Docs consulted

Spring Security `PasswordEncoder.matches`/`encode` and `BCryptPasswordEncoder` default strength 10: the APIs are unchanged and already used in this class (`resetPassword`, `verifyPassword`); no new framework feature.

## 8. Behaviour changes

- API: unknown email on login is now **401 "Invalid email or password"** instead of 404. Unverified accounts see "Email not verified" only after entering the right password.

## 9. Deploy

None; no config change.

## 10. Git

One commit: `fix(auth): stop login revealing which emails are registered`, including this plan and the PR #18 bookkeeping.

## 11. AGENTS.md

Add this plan to section 11 and mark the Flyway plan Done. No new commands or conventions.
