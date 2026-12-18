# Plan: Flyway migrations and Testcontainers tests

**Status:** Done (the user said "make a todo list then implement it" in chat on 2026-12-18; merged in PR #18)
**Date:** 2026-12-18
**Branch:** `feat/flyway-testcontainers`

## 1. Goal

Roadmap step 2 (CI → **Flyway and Testcontainers** → demo mode → …):

- The database schema is owned by versioned Flyway migrations instead of Hibernate `ddl-auto=update`, and Hibernate only validates it.
- The missing unique constraints exist, so duplicate memberships, standups and summaries can no longer be stored.
- Joining by invite code after rejecting an invitation reuses the existing row instead of adding a second one.
- Backend tests that need a database start their own PostgreSQL through Testcontainers, so `./mvnw test` works locally with Docker and no hand-started database, and CI no longer needs a service container.

## 2. Todo list

- [x] Branch `feat/flyway-testcontainers` from up-to-date `main`
- [x] Generate the current Hibernate schema on a throwaway `postgres:17` container and dump it
- [x] 1. `pom.xml`: add `spring-boot-starter-flyway`, `flyway-database-postgresql`; test deps `spring-boot-testcontainers`, `testcontainers-junit-jupiter`, `testcontainers-postgresql`; remove the unused `h2` dependency
- [x] 2. `V1__baseline.sql`: the current schema exactly as Hibernate creates it today
- [x] 3. `V2__unique_constraints.sql`: unique (`team_id`,`user_id`) on `team_members`, (`team_id`,`user_id`,`date`) on `standups`, (`team_id`,`date`) on `standup_summaries`, (`team_id`,`week_start_date`) on `weekly_summaries`
- [x] 4. `application.properties`: `ddl-auto=validate`, `spring.flyway.baseline-on-migrate=true`, `spring.flyway.baseline-version=1`
- [x] 5. Delete the never-run `schema.sql` and `db/migration/V3__add_invitation_status.sql` (V3 would otherwise now run)
- [x] 6. Entities: declare the same unique constraints with `@Table(uniqueConstraints = …)` so the model documents them
- [x] 7. `TeamService.joinTeamByCode`: reuse a REJECTED row (set ACCEPTED, update timestamps) instead of inserting
- [x] 8. `GlobalExceptionHandler`: map `DataIntegrityViolationException` to 409 Conflict with a generic message (a lost race now hits a constraint instead of creating a duplicate)
- [x] 9. Test support: `TestcontainersConfiguration` (`@TestConfiguration`, `@Bean @ServiceConnection PostgreSQLContainer("postgres:17")`); `BackendApplicationTests` imports it
- [x] 10. New tests: `MigrationsIT`-style `@SpringBootTest` proving Flyway ran V1+V2, Hibernate validation passes, and each unique constraint rejects a duplicate; `TeamServiceTest` unit tests for the rejected-then-join path
- [x] 11. CI: drop the PostgreSQL service container and DB env vars (Docker is on `ubuntu-latest`)
- [x] 12. Docs: `AGENTS.md` (sections 1, 8, 11), `README.md` / `backend/README.md` DB notes, `docs/DECISIONS.md` (create, first entry), `backend/DATABASE_SCHEMA.md` if it describes schema creation
- [x] 13. Verify: compile, full `./mvnw test` with Docker, `contextLoads`, migrations test. Result 2026-12-18: 66 tests, 0 failures, 0 errors. Also simulated production: the jar started against a throwaway PostgreSQL holding the V1 schema and no Flyway history; Flyway baselined at 1, applied V2, Hibernate validated, app started.
- [x] Also removed the leftover `spring.h2.console.*` properties (H2 is gone)
- [x] 14. **Before merge (needs your approval for each run):** read-only checks on Neon for duplicate rows and the schema shape (section 5)
- [x] 15. Commit (your approval), push and PR (your approval). Merged as PR #18 at the user's request; after the Render deploy Neon shows baseline 1 and V2 applied, and all four constraints exist.
- Result of step 14 (read-only, 2026-12-18): no duplicate groups for any key, no Flyway history, all 47 columns matched V1.

## 3. Current state (read 2026-12-18)

- `application.properties:17` sets `ddl-auto=update`; there is no Flyway dependency (`pom.xml`).
- `src/main/resources/schema.sql` and `db/migration/V3__add_invitation_status.sql` are never run. With Flyway on the classpath, V3 **would** run, so it must go.
- `pom.xml` has an `h2` runtime dependency that nothing uses (`spring.h2.console.enabled=false`, PostgreSQL driver configured).
- Entities: `entity/*.java`. Only `users.email` and `teams.invite_code` are unique.
- `TeamService.java:254-275` `joinTeamByCode` blocks ACCEPTED and PENDING rows but inserts a new row when a REJECTED one exists. `findByTeamIdAndUserId` (`TeamMemberRepository.java:15`) returns `Optional`, so the second row makes later lookups throw `IncorrectResultSizeDataAccessException` (500).
- `StandupService.java:43` and `StandupSummaryService.java:60-71`, `WeeklySummaryService.java:77,99` check-then-insert, so concurrent requests can still write duplicates.
- `BackendApplicationTests` (`@SpringBootTest`) needs PostgreSQL on `localhost:5432`; CI supplies it via a service container (`.github/workflows/ci.yml`).
- Hibernate's generated schema (dumped from `postgres:17` with the current entities) is the V1 content: six tables, identity ids, `timestamp(6)`, the `team_members_status_check` constraint, unique `users.email` and `teams.invite_code`.

## 4. Scenarios

- **Fresh database** (local, CI, Testcontainers): Flyway runs V1 then V2; Hibernate validates; app starts.
- **Production Neon** (non-empty, no `flyway_schema_history`): `baseline-on-migrate` records version 1 without running V1, then runs V2. Hibernate validates.
- **V2 fails on prod** because duplicates exist: Flyway fails, the app does not start, Render keeps the previous deploy live (the new instance never passes its health check). Prevented by the pre-merge duplicate check (step 14).
- **Join by code:** no row → insert ACCEPTED; ACCEPTED → 400; PENDING → 400; REJECTED → existing row becomes ACCEPTED with new `invitedAt`/`respondedAt`.
- **Owner re-invites a REJECTED user** (`addMember`) already updates the existing row; unchanged.
- **Two requests race** (double-click standup submit, two people generating the same summary): one wins, the other gets 409 instead of a duplicate row.
- **Developer without Docker:** DB tests fail to start the container with a clear Testcontainers error; the unit tests (no Spring context) still run with `-Dtest=…`.

## 5. Risks

- **Production schema (high):** the first deploy runs V2 on Neon. If duplicates already exist, the `ALTER TABLE … ADD CONSTRAINT` fails. **Mitigation:** before merging, run read-only `GROUP BY … HAVING count(*) > 1` queries for the four key sets on Neon (each run approved by you). If any exist, cleaning them is a separate decision for you; no data is deleted by this plan.
- **Schema drift (medium):** prod was built by years of `ddl-auto=update`, so a column type could differ from a fresh build (update never alters types). `validate` would then stop the app. **Mitigation:** read-only `information_schema.columns` comparison on Neon before merging (same approval).
- **`baseline-on-migrate` safety net:** Flyway warns it removes the protection against migrating the wrong database. Acceptable: one database per environment, and the URL comes from the environment. Can be turned off after the first production deploy.
- **Data:** no data is deleted or rewritten; V2 only adds constraints.
- **Cost:** none; Testcontainers pulls `postgres:17` once per machine/runner.

## 6. Optimizations

- In scope: one Testcontainers PostgreSQL container shared by all Spring tests through the cached context (`@Bean` container, as the Spring Boot docs recommend over `@Container` fields).
- Out of scope: Testcontainers reuse mode, `@DataJpaTest` slices, a frontend test runner (separate plan).

## 7. Decisions

| Decision | Alternatives | Choice and why |
|---|---|---|
| Migration tool | Liquibase; keep `ddl-auto=update` | **Flyway**: plain SQL, managed by Spring Boot 4 (`spring-boot-starter-flyway`, Flyway 11.14.1), the smallest thing that gives versioned, reviewable schema changes. |
| Existing prod schema | Baseline manually with the Flyway CLI; `baseline-on-migrate` | **`baseline-on-migrate=true`, baseline version 1**: no manual prod step; fresh databases run V1, prod skips it. |
| V1 content | Hand-written DDL; Hibernate `schema-generation` script | **Dump of what Hibernate creates today**, rewritten as readable DDL with Hibernate's constraint names, so fresh and prod schemas match. |
| Hibernate mode | `none` | **`validate`**: catches entity/schema mismatches at startup. |
| Test database | H2; CI service container | **Testcontainers `postgres:17`** (Testcontainers 2.0.3 managed by Boot): same engine as Neon and CI, runs the real migrations. H2 would not run PostgreSQL-specific DDL faithfully. |
| Container wiring | `@Testcontainers` + static `@Container` | **`@TestConfiguration` with `@Bean @ServiceConnection`**: lifecycle tied to the Spring context, so a cached context never outlives its container (Spring Boot docs). |
| Duplicate on race | Catch per service and re-read | **Global 409 for `DataIntegrityViolationException`**: small, covers every constraint; the user can retry. |
| `h2` dependency | Keep | **Remove**: unused, and it would make Spring Boot treat it as an embedded-database candidate. |

## 8. Official docs consulted (fetched 2026-12-18)

- Spring Boot 4.0 how-to "Database initialization" (Flyway section): https://docs.spring.io/spring-boot/4.0/how-to/data-initialization.html
- Spring Boot 4.0 "Testcontainers": https://docs.spring.io/spring-boot/4.0/reference/testing/testcontainers.html
- Spring Boot 4.0 application properties (`spring.flyway.*`): https://docs.spring.io/spring-boot/4.0/appendix/application-properties/index.html
- Testcontainers PostgreSQL module: https://java.testcontainers.org/modules/databases/postgres/
- Flyway `baselineOnMigrate`, `baselineVersion`, baseline: documentation.red-gate.com (`flyway-baseline-on-migrate-setting-277578974`, `flyway-baseline-version-setting`, `baseline-277578867`)
- Installed versions: Spring Boot 4.0.1, Flyway 11.14.1, Testcontainers 2.0.3, Hibernate 7.2.0.Final, PostgreSQL driver 42.7.8. The docs pages describe Boot 4.0.10 and Testcontainers 2.0.5; the APIs used are the same.

## 9. Test strategy

- `DatabaseMigrationTest` (`@SpringBootTest` + Testcontainers): `flyway_schema_history` has versions 1 and 2 succeeded; inserting a duplicate for each of the four unique keys throws `DataIntegrityViolationException`.
- `BackendApplicationTests.contextLoads` with Testcontainers: proves `ddl-auto=validate` accepts the migrated schema.
- `TeamServiceTest`: rejected row + join by code → same row saved as ACCEPTED, no new row; ACCEPTED/PENDING still rejected.
- `GlobalExceptionHandlerTest`: `DataIntegrityViolationException` → 409 with a generic message (no SQL detail leaked).
- Full suite: `./mvnw -q test` and CI `./mvnw -B -ntp verify`.

## 10. Behaviour changes

- API: a request that would create a duplicate membership/standup/summary returns **409** instead of creating a row (or a later 500).
- Joining by code after rejecting an invite now works and doesn't corrupt membership.
- Developers need Docker running to run the database tests.

## 11. Deploy and config

- No new env vars. Render redeploys on merge and runs V2 on Neon at startup.
- **Before merging:** the read-only Neon checks in section 5 (step 14).

## 12. Git

- Branch `feat/flyway-testcontainers`.
- Commits (each asked for first):
  1. `test: run database tests on testcontainers postgresql` (deps, test config, CI change)
  2. `feat(db): manage schema with flyway migrations and unique constraints` (Flyway deps, V1, V2, properties, deleted files, entities, handler, join fix, tests, docs, this plan)

## 13. AGENTS.md

Update section 1 (database row: Flyway), section 8 (tests need Docker; CI has no service container), section 11 (remove the duplicate-membership, unused-schema-files and duplicate-summaries known issues; remove the test-infrastructure and migrations gaps except the frontend test runner; add this plan to the table).
