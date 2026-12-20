# Technical decisions

Significant technical decisions for StandUpStrip, newest first. Each entry records the context, the options considered, the decision and its trade-offs.

## 2026-12-20: Demo buttons fill in the sign-in form instead of signing in

**Context.** The first demo version signed visitors in with one click through `POST /api/auth/demo`. The owner wants visitors to see the normal sign-in step: the buttons should fill in the details, and the visitor presses Sign In.

**Options.** Keep the passwordless endpoint and only animate the form; give the demo accounts one public password and have `GET /api/auth/demo` return the accounts; hard-code the details in the frontend.

**Decision.** All demo accounts share `DemoAccounts.PASSWORD`, set again on every reset. `GET /api/auth/demo` returns the owner and member accounts with that password while the demo is on, the login page fills the form with them, and the visitor signs in through the normal login. `POST /api/auth/demo` is removed, so there is one sign-in path. The details live only in the backend, so the frontend shows nothing when the demo is off.

**Trade-offs.** The password is public; that is acceptable because demo accounts cannot change their profile or password, reset it, send email or change teams, and the data resets on restart.

## 2026-12-20: A demo team that resets on startup, reached through a demo login endpoint

**Context.** The brief asks for an app hiring managers can demo. Registering and inviting teammates before seeing anything is too slow for that, and a public shared account must not send email or damage real data.

**Options.** A one-off SQL seed on Neon with a shared password on the login page; a seeded team reset on every startup with a passwordless demo endpoint; a separate demo deployment.

**Decision.** `users.demo` (V4) marks five demo accounts on the reserved `demo.example.com` domain with unusable random passwords. With `DEMO_ENABLED=true`, an `ApplicationRunner` resets only the demo team's blockers, theme report, summaries and standups on every startup and reseeds two weeks dated from today. `POST /api/auth/demo` signs in as the owner or a member. Services refuse email-sending and team-changing actions for demo users (`DemoGuard`), and `EmailService` never sends to reserved domains as a backstop.

**Trade-offs.** Visitors can post text other visitors see until the next restart; Render free restarts after idle, so it is short-lived. Demo visitors can spend the Groq quota; summaries then fall back to the template and regrouping has a per-team cooldown. A separate deployment would isolate data fully but doubles hosting on free tiers.

## 2026-12-20: One configured time zone for "today" and timestamps

**Context.** The backend took "today" from the JVM clock, which is UTC on Render, while the team works in Dhaka (UTC+6). A standup posted between midnight and 6 am was filed under the previous day and could not be edited, timestamps displayed 6 hours early, and blocker ages were off by a day. A fix on 2026-01-09 hard-coded `Asia/Dhaka` in three calls and set `hibernate.jdbc.time_zone`, which shifts stored `LocalDateTime` values when the JVM zone differs; it was reverted.

**Options.** Hard-code the zone per call; let the browser send its date or zone; a per-team time zone column; store `timestamptz`/`Instant` and send offsets; one app zone from configuration.

**Decision.** One app zone, `APP_TIME_ZONE` (default `Asia/Dhaka`). `StandupApplication.main` sets it as the JVM default, so every `now()` agrees, and the `Clock` bean uses it, so the services that decide "today" take an injected clock and tests can fix the instant. `hibernate.jdbc.time_zone` is not used.

**Trade-offs.** Users in another zone see "today" by their browser while the server files by the app zone; that fits a small team in one place, and per-team zones can come later. Rows written before the change keep their UTC wall-clock timestamps and display up to 6 hours early; they were not rewritten, because some were written from a Dhaka machine and a blanket shift would corrupt those.

## 2026-12-19: Blockers are tracked in their own table, and AI groups them with strict structured output

**Context.** Blockers were only free text in a standup, so nothing showed which ones were still open, and owners got an alert email on every edit of a standup with a blocker, with the text not HTML-escaped. The brief asks the AI for a "list of blockers grouped by theme".

**Options.** Parse `blockers_text` on every request; a JSON column on `standups`; a `blockers` table. For grouping: Markdown parsed with regex; `json_object` mode; `json_schema` with `strict: true`. For when to group: on every submit, nightly, or on demand.

**Decision.** A `blockers` table, one row per standup with a real blocker (`standup_id` unique, `ON DELETE SET NULL`), OPEN until the reporter or the owner resolves it. A repeated problem stays separate rows; AI themes group them. Grouping runs on demand with Groq `json_schema` strict mode (supported by both configured models), the server validates the labels it gets back, and the result is cached per team in `blocker_theme_reports`, reused while the open set is unchanged, with at most one AI call per minute per team. V3 backfills blockers from existing standups: the last 7 days open, older ones resolved. The alert email is sent once per new blocker, escaped, and never to an owner about their own blocker.

**Trade-offs.** No fuzzy merging of repeated blockers, so the open list can hold near-duplicates until the member resolves them (the standup form lists them for one-click resolving). On-demand grouping uses no quota unless someone looks, and the cache survives Render restarts, at the cost of a small table. Nightly jobs were rejected because the Render free tier sleeps. Without AI the board stays a plain list rather than falling back to a keyword grouping that could mislead.

## 2026-12-18: Flyway owns the schema; database tests run on Testcontainers PostgreSQL

**Context.** Hibernate `ddl-auto=update` built the schema, so schema changes were unversioned and unreviewed, `update` never adds constraints to existing tables or fixes column types, and the missing unique keys let duplicate memberships, standups and summaries be stored. The only database test needed a hand-started PostgreSQL on `localhost:5432`, and CI supplied one as a service container.

**Options.** Keep `ddl-auto=update`; Liquibase; Flyway. For tests: H2; the CI service container plus a local install; Testcontainers.

**Decision.** Flyway with plain SQL migrations and `ddl-auto=validate`. `V1__baseline.sql` is the schema Hibernate generated from the entities, dumped from PostgreSQL 17, and `V2__unique_constraints.sql` adds the four unique keys. Production has no Flyway history, so `baseline-on-migrate` records it at version 1 and runs only V2. Database tests start `postgres:17` through Testcontainers with a `@ServiceConnection` bean, and a duplicate insert that loses a race returns 409.

**Trade-offs.** Flyway is the smallest tool that gives versioned, reviewable SQL, and Spring Boot manages it. `baseline-on-migrate` removes Flyway's guard against migrating the wrong database, which is acceptable with one database per environment set by env vars. If production already holds duplicates, V2 fails and the new deploy doesn't start, so production is checked read-only before the first deploy. Testcontainers needs Docker locally, but tests run against the same engine as Neon, which H2 would not.

## 2026-12-18: 401 means not authenticated, 403 means not allowed

**Context.** Every permission failure threw `UnauthorizedException`, which became a 401, and Spring's default response for a missing or expired JWT was an empty 403. `frontend/lib/api.ts` had an empty 401 handler, so an expired token was never cleared: the user looked logged in while every call failed. Without a reliable distinction, the frontend could not tell "your login is no longer valid" from "you are not allowed to do this".

**Options.** Keep 401 for everything and let the frontend guess from the URL or message; use 403 for permission failures and 401 for missing or invalid authentication; add a refresh-token flow.

**Decision.** 401 is "not authenticated": missing, invalid or expired JWT, and the existing bad-credentials failures in `AuthService`. 403 is "authenticated but not allowed": a new `ForbiddenException` handles every permission throw site. `SecurityConfig` sets an authentication entry point that returns 401 JSON with the standard `ErrorResponse` shape and "Authentication required". On a 401 to a request that sent a token outside `/api/auth/`, the frontend clears `token` and `user` and redirects to `/login?expired=1`.

**Trade-offs.** Permission errors change from 401 to 403, which is a breaking API change for any client relying on the old code, though the frontend shows the same message for both. Refresh tokens were left out as a separate feature. Auth endpoints returning 401 for a wrong password stay excluded from the logout rule so a failed login doesn't redirect in a loop.

## 2026-12-18: Groq for AI summaries, through the OpenAI-compatible API, with a model fallback chain

**Context.** Summaries called Gemini through a provider-specific request with the API key in the URL, threw a 500 whenever the call failed, and had no timeout. The free tiers we can use limit each model to about 10 requests per minute, 100 per day and 8K tokens per minute.

**Options.** Stay on Gemini's own API; Groq's own SDK; Spring AI; the OpenAI-compatible chat completions API that Groq, Gemini and most providers offer.

**Decision.** Call `POST /chat/completions` (OpenAI-compatible) on Groq. Try `openai/gpt-oss-120b`, then `openai/gpt-oss-20b`, then the built-in template, and record which one wrote each summary. A rate limit, timeout, server error or empty answer moves to the next model at once; a rejected key (401/403) goes straight to the template. Standup text sent to the model is capped (`AI_CHAT_MAX_INPUT_CHARS`, default 16000) and members are labelled "Member A", "Member B", so no names or emails leave the server.

**Trade-offs.** Each model has its own quota, so the fallback doubles daily capacity, and the template means users never see an error; the cost is that a template summary is less useful, which the UI labels. The OpenAI-compatible API keeps switching providers to a matter of env vars; Spring AI was rejected as a large dependency for one endpoint, and can be reconsidered for a future RAG feature. Retry-after waits were rejected because the frontend aborts requests after 30 s.

## 2026-12-18: RestClient with JDK HttpClient for outbound HTTP, and AI calls outside DB transactions

**Context.** `RestTemplate` is deprecated in Spring Framework 7.0 (the project uses 7.0.2), and the old client had no timeouts. The summary services held a database transaction open for the whole AI call, which can take seconds, while Neon's free tier has few connections.

**Options.** `RestTemplate`; `WebClient` (needs WebFlux); Apache HttpClient (new dependency); `RestClient` with `JdkClientHttpRequestFactory`.

**Decision.** `RestClient` over the JDK `HttpClient`: 3 s connect timeout and a 10 s read timeout per model attempt, so the worst case of two attempts (26 s) stays under the frontend's 30 s abort. The AI call now runs before any transaction; only the delete-and-insert (daily) or check-and-insert (weekly) runs in a short `TransactionTemplate`, and the weekly email is sent only after that commits. Tests use a real local HTTP server on the JDK's `com.sun.net.httpserver`, as Spring recommends over `MockRestServiceServer`, with no new dependency.

**Trade-offs.** No new dependency and real timeouts. Because the AI call is outside the transaction, two concurrent requests can both call the model; for weekly summaries the second is rejected by the re-check inside the transaction, and for daily summaries the last one wins until a unique constraint on (`team_id`, `date`) arrives with Flyway.

## 2026-12-18: Upgrade Lombok to 1.18.48 and declare it as an annotation processor

**Context.** VS Code showed false "cannot find symbol: log" errors wherever Lombok's `@Slf4j` is used. The Oracle Java extension (27.0.1) compiles with a bundled JDK 27 javac, and Lombok 1.18.42, the version Spring Boot 4.0.1 manages, cannot initialise inside it. Separately, `./mvnw compile` failed on JDK 23 and newer unless run with `-Dmaven.compiler.proc=full`, because javac no longer runs annotation processors that are not declared.

**Options.**

| Option | Outcome |
|---|---|
| Override `lombok.version` to 1.18.48 and list Lombok in `annotationProcessorPaths` | Chosen |
| Upgrade Spring Boot to get a newer managed Lombok | Rejected for now: moves every managed dependency, and no 4.0.x release is known to manage 1.18.48 |
| Switch or downgrade the VS Code Java extension | Rejected: fixes one editor on one machine and leaves the Maven problem |
| Keep passing `-Dmaven.compiler.proc=full` | Rejected: a hidden flag every developer must remember; Lombok's Maven guide calls the processor declaration mandatory from JDK 23 |

**Decision.** `backend/pom.xml` sets `lombok.version` to 1.18.48 (JDK 27 support was added in that release) and declares Lombok in the `maven-compiler-plugin` `annotationProcessorPaths`.

**Trade-offs.**
- The project now runs a newer Lombok than Spring Boot 4.0.1 was tested with. The risk is low: Lombok is compile-time only and is not packaged in the runtime jar.
- Once `annotationProcessorPaths` is set, only the processors listed there run. Any new processor must be added to that list.
- The override should be removed once Spring Boot manages Lombok 1.18.48 or newer, otherwise a later Spring Boot upgrade could be held back to an older Lombok.
