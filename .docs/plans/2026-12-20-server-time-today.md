# Server-time "today": one app time zone

**Status:** In progress (items 1–6 done: 162 tests, 0 failures; frontend type check, lint 0 errors, build pass; item 7 waits for the user)

## 1. Goal

"Today" and every stored timestamp follow one configured time zone (`APP_TIME_ZONE`, default `Asia/Dhaka`) instead of the server clock, which is UTC on Render. That closes the known issue in `AGENTS.md` section 11.

## 2. Current state (read 2026-12-20)

- `StandupService.java:44` `LocalDate.now()` decides the standup date; `:80` only allows editing when the date equals `LocalDate.now()`; `:172` heatmap window.
- `ReminderService.java:62,92`, `WeeklySummaryService.java:78`, `BlockerService.java:111,127,196` also use the JVM default zone.
- `BlockerThemeService` already uses an injected `Clock` (`config/ClockConfig.java`, `Clock.systemDefaultZone()`).
- Entities set `createdAt`/`updatedAt` with `LocalDateTime.now()` (`Standup.java:46,51` and others). The columns are `timestamp(6) without time zone` (`V1__baseline.sql`), and the DTOs serialise them without an offset.
- The frontend picks "today" with the browser's local date (`lib/date.ts` `getLocalDateFormat`) and shows timestamps with `new Date(value)`, which reads an offset-less string as browser local time. `StatsCards.tsx:33` uses `toISOString()`, which is the UTC date.
- Result on Render (UTC) for a Dhaka user (UTC+6):
  - a standup posted between 00:00 and 06:00 is filed under the previous day, and the team page (browser date) doesn't show it as today's;
  - editing such a standup fails with "Can only update today's standup";
  - standup and summary times display 6 hours early;
  - blocker ages ("Today", "2 days") are off by one day in that window.
- There are no `@Scheduled` jobs, so nothing runs on a timer in the JVM zone.
- **Why the 2026-01-09 fix was reverted** (`821fc03`, reverted by `3b60ff8` whose message is about password reset): it hard-coded `ZoneId.of("Asia/Dhaka")` in three `StandupService` calls only, and added `spring.jpa.properties.hibernate.jdbc.time_zone=Asia/Dhaka`. That Hibernate setting converts `LocalDateTime` values between the JVM zone and Dhaka when binding them, so with a UTC JVM every stored `created_at` shifted by 6 hours while "today" elsewhere still used UTC. The commit history doesn't record the reason, but this is the behaviour of that setting. This plan does not use it.

## 3. Scenarios

- Dhaka user posts at 00:30 Dhaka (18:30 UTC the day before): filed under the Dhaka date; editable until 23:59 Dhaka.
- Owner sends reminders at 00:30 Dhaka: "already submitted today" uses the Dhaka date.
- Weekly summary at 00:30 Dhaka: the week is the 7 Dhaka days ending today.
- Blocker age and the 30-day resolved list use the Dhaka date and time.
- Timestamps written after the deploy are Dhaka wall time, which `new Date(value)` in a Dhaka browser shows correctly.
- `APP_TIME_ZONE` unset: `Asia/Dhaka`. Invalid (e.g. `Mars/Base`): the app fails to start with a clear message naming the variable.
- Local run: `.env` can set `APP_TIME_ZONE`; otherwise the default.

## 4. Edge cases

- A user whose browser is in another time zone still sees "today" by their own clock, while the server files by the app zone. That is accepted for this app (one team in one zone) and noted in the README and `DECISIONS.md`. Per-team time zones would be a later feature.
- Rows written before the deploy keep their UTC wall-clock timestamps and display up to 6 hours early. They are not rewritten: some rows were written from a Dhaka machine with `DB_STATUS=cloud`, so a blanket +6 h shift would corrupt those. Production holds 13 standups.
- Daylight saving: `Asia/Dhaka` has none; for zones that do, `LocalDateTime` wall time is what the users see, which is the intent.

## 5. Risks

- Security: none. Data: no migration, no rewrite. Cost: none.
- SQL `CURRENT_DATE`: no runtime query uses it. Only V3 does, and it has already run on every database.

## 6. Optimizations

None in scope.

## 7. Decisions

- **One app zone, set as the JVM default and as the `Clock` zone** (chosen). Every `now()` agrees, including entity callbacks and exception timestamps. Services that decide "today" use the injected `Clock`, so tests can fix the instant.
  - Alternative: hard-code `Asia/Dhaka` per call (the reverted fix). Misses call sites, can't be configured or tested.
  - Alternative: send the browser's date or zone with each request. The server would trust the client for the date, and teams would get mixed dates.
  - Alternative: per-team zone column. Right for a multi-region product, but more than this small team app needs now.
  - Alternative: store `timestamptz` / `Instant` and send offsets. The cleanest long-term model, but it changes every DTO and the frontend at once; out of scope.
- **Default `Asia/Dhaka`**: the team and the demo are in Dhaka; Render's UTC default is the bug.
- **No `hibernate.jdbc.time_zone`**: it is what broke the earlier fix (section 2).

## 8. Official docs consulted

- JDK 21 API docs: `java.time.Clock` (`system`, `fixed`), `ZoneId.of` (throws `DateTimeException` for a malformed id and its subclass `ZoneRulesException` for an unknown one), `java.util.TimeZone.setDefault`.

## 9. Tests

- `AppTimeZoneTest`: blank → `Asia/Dhaka`; `UTC` and `Asia/Dhaka` accepted; invalid → `IllegalStateException` naming `APP_TIME_ZONE`.
- `StandupServiceTest`: with a clock fixed at 2026-12-19T18:30Z and zone `Asia/Dhaka`, a new standup gets date 2026-12-20; updating a standup dated 2026-12-20 at that instant is allowed; one dated 2026-12-19 is refused.
- `BlockerServiceTest`: age uses the clock's date.
- `ReminderService`/`WeeklySummaryService`: existing tests pass with the clock injected; the weekly test asserts the week range from the fixed clock.
- Frontend: type check, lint, build.

## 10. User-visible and API changes

- Standups posted between midnight and 6 am Dhaka time land on the right day and can be edited that day.
- Times on new standups, summaries and blockers show the right hour.
- No API shape changes.

## 11. Deploy and config

- New optional env var `APP_TIME_ZONE` (default `Asia/Dhaka`): `backend/.env.example`, `render.yaml` (as `Asia/Dhaka`), README. Nothing to set on Render for the default.

## 12. Git

Branch `fix/server-time-today`, one commit: `fix(time): use one configured time zone for today and timestamps`.

## 13. AGENTS.md

Remove the "Server-time today" known issue; add `APP_TIME_ZONE` to the configuration notes; add this plan to section 11; update the test count.

## Checklist

- [x] 1. `AppTimeZone`, `ClockConfig`, `StandupApplication.main` sets the JVM default
- [x] 2. `StandupService`, `ReminderService`, `WeeklySummaryService`, `BlockerService` use the `Clock`
- [x] 3. `StatsCards` uses the local date
- [x] 4. Tests (section 9)
- [x] 5. Docs: `.env.example`, `render.yaml`, README, `DECISIONS.md`, `AGENTS.md`
- [x] 6. Full backend suite, frontend checks
- [ ] 7. Commit, push, PR, merge (on the user's say)
