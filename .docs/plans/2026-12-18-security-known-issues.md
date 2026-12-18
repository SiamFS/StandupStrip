# Plan: fix the security known issues

**Status:** In progress (approved in chat on 2026-12-18)
**Date:** 2026-12-18
**Branch:** `fix/security-known-issues`
**Implementer:** OpenCode with `opencode/deepseek-v4.1-flash-free`, following this plan exactly. Claude wrote the plan and checks the result.

## 1. Goal

Fix five known issues from `AGENTS.md` section 11, plus one related leak found while planning:
1. **Unrestricted team reads:** `GET /api/teams/{id}` and `GET /api/teams/{id}/members` are open to any logged-in user and return `inviteCode` and member emails.
2. **Unrestricted user rename:** `PUT /api/users/{id}` lets anyone rename anyone.
3. **User lookup (new):** `GET /api/users/{id}` returns any user's email to any logged-in user. The frontend never calls it.
4. **Account lookup leak:** `POST /api/auth/forgot-password` returns 404 for unknown emails.
5. **Reset password in the URL:** `POST /api/auth/reset-password?token=…&password=…` puts the new password in the query string, where proxies and server logs can record it.
6. **Expired token not cleared:** the frontend's 401 handler is empty, so a user with an expired token stays "logged in" while every call fails.

## 2. Current-state audit (2026-12-18, `main` at `1c08782`)

| Where | Now | Problem |
|---|---|---|
| `controller/TeamController.java:38-48` | `getTeamById(teamId)`, `getTeamMembers(teamId)`, with no current user | No membership check |
| `service/TeamService.java:74-83`, `:194` | Load the team or members with no permission check | Same |
| `service/TeamService.java:188-192` | `isTeamMember(userId, teamId)`: true only for an ACCEPTED row. The owner gets an ACCEPTED row on create (`:47-54`) | Reusable for the new checks |
| `controller/UserController.java:17-27` | GET and PUT `/{id}` take only the path id; PUT has no `@Valid` | No ownership check; blank names accepted |
| `service/UserService.java:47-54` | `updateUser(id, name)` | Same |
| `controller/AuthController.java:48-58` | `forgot-password` takes `@RequestParam email`; `reset-password` takes `@RequestParam token, password` | The email and the password travel in the URL |
| `service/AuthService.java:95-104` | `initiatePasswordReset` calls `userService.findByEmail`, which throws `ResourceNotFoundException` (404) | Reveals which emails have accounts |
| `exception/GlobalExceptionHandler.java:41-50` | `UnauthorizedException` → **401** | Used for both "bad credentials" and "not allowed" |
| `UnauthorizedException` throw sites | Auth failures: `AuthService.java:65, 70, 123, 131`. Permission failures: `ReminderService:53, 85`; `StandupService:37, 84, 121, 136, 158, 172`; `StandupSummaryService:48, 79, 92`; `TeamService:96, 112, 131, 177, 306`; `WeeklySummaryService:68, 127, 138` | Permission failures return 401, so the frontend cannot tell "logged out" from "not allowed" |
| `config/SecurityConfig.java:56-70` | No `exceptionHandling().authenticationEntryPoint(...)` | A missing or expired JWT gets Spring's default **403** with no body (confirmed: an unauthenticated `GET /api/teams` returned 403 on 2026-12-18) |
| `security/JwtAuthenticationFilter.java:30-48` | An invalid token leaves the request unauthenticated | Correct; the response code is decided by the entry point above |
| `frontend/lib/api.ts:44-48` | Empty `if (response.status === 401)` block | The token is never cleared |
| `frontend/context/AuthContext.tsx:38-39, 100-101` | The session is `localStorage` keys `token` and `user` | Keys to clear |
| `frontend/app/forgot-password/page.tsx:30` | `api.post('/api/auth/forgot-password?email=${values.email}', {})` | Email in the URL, not encoded |
| `frontend/app/reset-password/page.tsx:43` | `api.post('/api/auth/reset-password?token=${token}&password=${values.password}', {})` | Password in the URL |
| `frontend/app/profile/page.tsx:40` | `PUT /api/users/{own id}` with `{ name }` | Still works after the fix |

## 3. Decisions

| Decision | Chosen | Alternatives | Why |
|---|---|---|---|
| 401 vs 403 | 401 = not authenticated (missing, invalid or expired token, bad credentials). 403 = authenticated but not allowed. New `ForbiddenException` → 403; every permission throw site above switches to it. `UnauthorizedException` stays for the four `AuthService` sites | Keep 401 for everything and let the frontend guess from the URL or message | The frontend can only clear a session safely when 401 means "your login is not valid". HTTP semantics agree. `docs/API_CONTRACT.md` already documents 403 for "not a member". |
| Missing or expired JWT | `exceptionHandling(e -> e.authenticationEntryPoint(...))` that writes 401 with the same JSON shape as `ErrorResponse` (`message`, `status`, `timestamp`, `path`), message "Authentication required" | Spring's default (403, empty body) | Gives the frontend a reliable signal, with the same error shape as every other error. |
| Expired token in the frontend | In `ApiClient.request`: on 401, **if the request sent a token and the endpoint does not start with `/api/auth/`**, remove `token` and `user` from `localStorage` and `window.location.assign('/login?expired=1')`. Then throw as today | Clear on every 401; a refresh-token flow | Login, verify-password and similar auth calls return 401 for a wrong password and must not log anyone out. Refresh tokens are out of scope. |
| Login page message | When `expired=1` is in the URL, show "Your session expired. Please log in again." above the form | No message | The user sees why they were sent to the login page. |
| Team reads | `getTeamById(teamId, currentUserId)` and `getTeamMembers(teamId, currentUserId)` throw `ForbiddenException("You are not a member of this team")` unless `isTeamMember` | Owner-only | Members use both endpoints on the team pages. Invited (PENDING) users see team names through `my-pending-invitations`, not these endpoints. |
| User endpoints | GET and PUT `/api/users/{id}` throw `ForbiddenException("You can only view your own profile")` / `("You can only update your own profile")` unless `id` is the current user. PUT gets `@Valid` and `UpdateUserRequest.name` gets `@NotBlank @Size(min = 2, max = 255)` (the same rules as `RegisterRequest`) | Teammates may view each other | The frontend only uses PUT on the user's own id and never uses GET. Team pages already get member data from `/members`. |
| Forgot password | JSON body `{"email": "…"}` (`ForgotPasswordRequest`, `@NotBlank @Email`). Unknown email: return 200, send nothing, log at INFO "Password reset requested for an unknown email" without the address | Keep the query parameter | Same 200 for every email, so the response reveals nothing. The body keeps the email out of URLs and logs. |
| Reset password | JSON body `{"token": "…", "password": "…"}` (`ResetPasswordRequest`, `token` `@NotBlank`, `password` `@NotBlank @Size(min = 8)` like registration) | Keep the query parameters | The password never appears in a URL. |
| Backwards compatibility | None: forgot/reset accept only the JSON body | Accept both for a while | The only client is our frontend, deployed by the same merge. During the minute between the Render and Vercel deploys, a reset can fail and the user retries. This is a breaking API change, so the commit uses `!`. |
| Controller tests | Standalone `MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new GlobalExceptionHandler())` with Mockito mocks | `@WebMvcTest`; full context | No database, no new dependency. Spring Boot 4 moved the slice annotations into separate modules, so standalone avoids adding one. |

## 4. Scenarios

1. A member opens their team page: 200, as today.
2. A logged-in non-member calls `GET /api/teams/5` or `/members`: 403 "You are not a member of this team".
3. A user renames themself on the profile page: 200. A blank or 1-character name: 400 with the validation message.
4. A user calls `PUT /api/users/{someone else}`: 403, nothing saved. `GET /api/users/{someone else}`: 403.
5. Forgot password, known email: 200, the token is saved and the email is sent. Unknown email: 200, nothing saved or sent. Invalid email format: 400.
6. Reset password with a valid token and an 8+ character password in the body: 200. Expired or unknown token: 400 as today. A short password: 400.
7. Expired JWT on any protected call: 401 JSON. The frontend clears the session and shows the login page with the expiry message.
8. Wrong password on the login page or the verify-password dialog: 401, the message is shown, and the user is **not** logged out or redirected.
9. A member is removed from a team while viewing it: the next call returns 403, the error shows, and the user stays logged in.
10. Every existing permission failure (for example a non-owner sending reminders) now returns 403 instead of 401, with the same message.

## 5. Edge cases

- **Email casing:** `findByEmailIgnoreCase` stays; `Alex@Demo.local` finds `alex@demo.local`.
- **Blank token header:** an `Authorization: Bearer ` with an empty token stays unauthenticated → 401 on protected routes.
- **Public routes:** `/api/auth/**` and the health routes stay `permitAll`; a request without a token to them never hits the entry point.
- **Several failing calls at once:** pages fire several requests in parallel; each can hit the 401 branch. Removing keys twice and assigning the same URL twice is harmless.
- **Already on the login page:** a 401 there comes from `/api/auth/login`, which is excluded, so there is no redirect loop.

## 6. Risks

- **Behaviour change:** permission errors change from 401 to 403. The frontend shows `message` for both, so nothing visible changes except that users are no longer wrongly treated as logged out.
- **Breaking API:** forgot/reset change from query parameters to a JSON body (section 3).
- **No new dependencies.** No quota use: no email or AI calls are needed to test this.

## 7. Implementation steps (for the implementer, in this order)

Backend package root: `backend/src/main/java/com/siamcode/backend/`. Tests mirror it under `backend/src/test/java/com/siamcode/backend/`.

1. **`exception/ForbiddenException.java`** (new): `public class ForbiddenException extends RuntimeException` with a `(String message)` constructor, written like `UnauthorizedException`.
2. **`exception/GlobalExceptionHandler.java`:** add a `@ExceptionHandler(ForbiddenException.class)` method that returns 403 with an `ErrorResponse`, copying the `UnauthorizedException` handler's style.
3. **Switch the permission throw sites** listed in section 2 (`ReminderService`, `StandupService`, `StandupSummaryService`, `TeamService`, `WeeklySummaryService`) from `UnauthorizedException` to `ForbiddenException`, keeping each message unchanged. **Do not change** the four `AuthService` sites. Remove imports that become unused.
4. **`config/SecurityConfig.java`:** add `.exceptionHandling(e -> e.authenticationEntryPoint(...))` that sets status 401, content type `application/json`, and writes `{"message":"Authentication required","status":401,"timestamp":"<ISO local date-time>","path":"<request URI>"}`. Use Jackson 3 `tools.jackson.databind.json.JsonMapper` (or the injected `JsonMapper` bean) to serialize an `ErrorResponse`, not string concatenation.
5. **`service/TeamService.java`:** change `getTeamById(Long teamId)` to `getTeamById(Long teamId, Long currentUserId)` and `getTeamMembers(Long teamId)` to `getTeamMembers(Long teamId, Long currentUserId)`. After the existing not-found and deleted checks in `getTeamById`, and at the start of `getTeamMembers`, throw `new ForbiddenException("You are not a member of this team")` when `!isTeamMember(currentUserId, teamId)`.
6. **`controller/TeamController.java:38-48`:** get `securityHelper.getCurrentUserId()` and pass it to both methods.
7. **`dto/request/UpdateUserRequest.java`:** add `@NotBlank(message = "Name is required")` and `@Size(min = 2, max = 255, message = "Name must be between 2 and 255 characters")` on `name`.
8. **`controller/UserController.java`:** inject `SecurityHelper`. GET `/{id}` passes `currentUserId`; PUT `/{id}` takes `@Valid @RequestBody UpdateUserRequest` and passes `currentUserId`.
9. **`service/UserService.java`:** `getUserById(Long id, Long currentUserId)` (or the existing GET method's name) and `updateUser(Long id, String name, Long currentUserId)`. Each throws `ForbiddenException` with the messages from section 3 when `!id.equals(currentUserId)`, **before** loading or saving anything. `updateUser` saves `name.trim()`. Keep any other callers of the old signatures compiling (search with grep; update them).
10. **`dto/request/ForgotPasswordRequest.java`** (new): `email` with `@NotBlank(message = "Email is required") @Email(message = "Invalid email format")`. **`dto/request/ResetPasswordRequest.java`** (new): `token` with `@NotBlank`, `password` with `@NotBlank` and `@Size(min = 8, message = "Password must be at least 8 characters")`. Lombok `@Data @NoArgsConstructor @AllArgsConstructor`, like `RegisterRequest`.
11. **`controller/AuthController.java:48-58`:** `forgotPassword(@Valid @RequestBody ForgotPasswordRequest request)` calls `authService.initiatePasswordReset(request.getEmail())` and returns 200. `resetPassword(@Valid @RequestBody ResetPasswordRequest request)` calls `authService.resetPassword(request.getToken(), request.getPassword())`.
12. **`service/AuthService.java:95-104`:** look the user up with `userRepository.findByEmailIgnoreCase(email)` (an `Optional`). If empty, `log.info("Password reset requested for an unknown email")` (never log the address) and return. Otherwise keep the current token, expiry, save and email logic. Add `@Slf4j` if the class has no logger.
13. **Frontend `lib/api.ts:44-48`:** replace the empty block with: if `token` was sent and `!endpoint.startsWith("/api/auth/")` and `typeof window !== "undefined"`, then `localStorage.removeItem("token")`, `localStorage.removeItem("user")`, `window.location.assign("/login?expired=1")`. Keep the existing error throwing after it.
14. **Frontend `app/login/page.tsx`:** read `expired` with `useSearchParams` from `next/navigation`. If it is `"1"`, show "Your session expired. Please log in again." above the form, styled like the page's existing messages. If `useSearchParams` requires it for the build, wrap the component that uses it in `<Suspense>` as Next.js 15 asks.
15. **Frontend `app/forgot-password/page.tsx:30`:** `await api.post("/api/auth/forgot-password", { email: values.email })`.
16. **Frontend `app/reset-password/page.tsx:43`:** `await api.post("/api/auth/reset-password", { token, password: values.password })`.
17. **Tests** (section 8), then the docs (section 10).
18. **Added after the first check (2026-12-18):** a request with a missing or unreadable JSON body (for example the old `reset-password?token=…&password=…` form) returned 500 from the catch-all handler. In `GlobalExceptionHandler`, handle `org.springframework.http.converter.HttpMessageNotReadableException` with 400 and the message "Request body is missing or invalid", in the same style as the other handlers, and add `GlobalExceptionHandlerTest.unreadableBodyIs400` plus `AuthControllerTest.resetPasswordWithoutBodyIs400`.

Rules for the implementer: follow `AGENTS.md`. Do **not** commit, push, change git config, touch `backend/.env` or `frontend/.env*`, start the app against `.env`, call any external API, add dependencies, or add `TODO`/`FIXME` comments. Change only what this plan lists.

## 8. Test strategy

All tests run without a database: Mockito, plus standalone MockMvc for controllers.

| Test class (new) | Test | Proves |
|---|---|---|
| `service/TeamServiceTest` | `getTeamByIdRejectsNonMember`, `getTeamByIdReturnsTeamForMember`, `getTeamMembersRejectsNonMember`, `getTeamByIdStillReportsDeletedTeam` | Issue 1 |
| `service/UserServiceTest` | `updateUserRejectsOtherUser` (verify no `save`), `updateUserTrimsAndSavesOwnName`, `getUserRejectsOtherUser` | Issues 2, 3 |
| `service/AuthServiceTest` | `forgotPasswordUnknownEmailSendsNothing` (no save, no email), `forgotPasswordKnownEmailSavesTokenAndSendsEmail`, `resetPasswordWithValidTokenUpdatesHash` | Issues 4, 5 |
| `controller/AuthControllerTest` | `resetPasswordReadsJsonBody`, `resetPasswordRejectsShortPassword` (400), `forgotPasswordReadsJsonBody`, `forgotPasswordRejectsInvalidEmail` (400) | Issue 5, validation |
| `controller/UserControllerTest` | `updateRejectsBlankName` (400) | Validation |
| `controller/TeamControllerTest` | `nonMemberGets403` (service throws `ForbiddenException` → 403 JSON with message) | 403 mapping |
| `exception/GlobalExceptionHandlerTest` *(or inside the controller tests)* | `unauthorizedIs401`, `forbiddenIs403` | Mapping |
| Existing `StandupSummaryServiceTest.nonMemberIsRejectedBeforeAnyAiCall`, `WeeklySummaryServiceTest.nonOwnerIsRejectedBeforeAnyAiCall` | Expect `ForbiddenException` instead of `UnauthorizedException` | Step 3 |

- **Backend command** (from `backend/`): `./mvnw -q test -Dsurefire.failIfNoSpecifiedTests=false -Dtest='TeamServiceTest,UserServiceTest,AuthServiceTest,AuthControllerTest,UserControllerTest,TeamControllerTest,GlobalExceptionHandlerTest,StandupSummaryServiceTest,WeeklySummaryServiceTest,AIServiceTest,ChatCompletionClientTest,SummaryPromptsTest,AIConfigTest'`. Every listed test must pass.
- **Frontend** (from `frontend/`): `npx tsc --noEmit` and `npm run build` pass; `npm run lint` shows no new problems in the changed files (the 2 `tailwind.config.ts` errors already exist on `main`).
- **Entry point (Claude checks):** start the packaged jar on in-memory H2 from a folder without `.env` and check that `GET /api/teams` without a token returns 401 JSON, and that a non-member gets 403.

## 9. Behaviour and API changes

- Permission failures: 401 → **403**, same messages.
- Missing, invalid or expired token on a protected route: Spring's empty 403 → **401** JSON "Authentication required".
- `GET /api/teams/{id}`, `GET /api/teams/{id}/members`: members only (403 otherwise).
- `GET /api/users/{id}`, `PUT /api/users/{id}`: own account only (403 otherwise); PUT validates `name`.
- `POST /api/auth/forgot-password`: JSON body `{ "email" }`; always 200 for a valid email format. **Breaking.**
- `POST /api/auth/reset-password`: JSON body `{ "token", "password" }`. **Breaking.**
- Frontend: an expired session redirects to `/login?expired=1` with a message.

## 10. Docs and AGENTS.md

- `docs/API_CONTRACT.md`: the forgot/reset request bodies; the 401 vs 403 rule in its errors section; the new 403 rows for team reads and the user endpoints.
- `AGENTS.md` section 11: remove "Unrestricted team reads", "Unrestricted user rename", "Reset password in the URL", "Account lookup leak" and "Expired token not cleared"; add this plan to the planned-work table.
- `docs/DECISIONS.md`: a new entry at the top for "401 means not authenticated, 403 means not allowed" (context, options, decision, trade-offs).

## 11. Deploy and config

No env var changes. Backend and frontend must both deploy from the same merge (they do: Render and Vercel both deploy `main`).

## 12. Git

- Branch `fix/security-known-issues` from an up-to-date `main`.
- Commits (each after approval):
  1. `fix(security)!: enforce access checks and move password reset out of the url`. Backend, tests, docs and this plan. Footer: `BREAKING CHANGE: forgot-password and reset-password take a JSON body; permission errors return 403 instead of 401.`
  2. `fix(ui): clear expired sessions and send password reset in the body`. The frontend files.
- Push and PR only after approval; the user merges.

## 13. Progress

- [x] Plan approved
- [x] Branch created
- [x] Implementation by OpenCode (steps 1-18)
- [x] Claude check: tests, frontend build, H2 entry-point check, diff review
- [ ] Commits (approval)
- [ ] Push and PR (approval)

## Verification results (2026-12-18)

- **Implementation:** OpenCode with `opencode/deepseek-v4.1-flash-free`, run with `--auto` and a run-only permission config that denied git state changes and web fetches. It did not commit, push or touch `.env`.
- **First check:** 16 of 17 live checks passed. A request without a JSON body returned 500, so step 18 was added and sent back to the same OpenCode session.
- **Backend tests (section 8 command):** 56 of 56 pass.
- **Live checks** on the packaged jar with in-memory H2, started from a folder without `.env`: 17 of 17 pass.
  - No token or an invalid token → 401 "Authentication required".
  - Non-member team read and members read → 403; a non-owner team update → 403 (was 401).
  - Reading or renaming another user → 403; a blank name → 400; renaming yourself → 200 with the name trimmed.
  - A wrong login password stays 401.
  - Forgot password → 200 for unknown and known emails, 400 for a bad format.
  - Reset password: the old query form → 400, an unknown token → 400, a short password → 400.
- **Frontend:** `npx tsc --noEmit` and `npm run build` pass. The four changed files have the same lint warning counts as on `main` (0, 1, 1, 3).
- **Not verified:** the expired-session redirect and login message in a browser, and the Render (JDK 21) build.

