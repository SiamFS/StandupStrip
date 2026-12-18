# Plan: continuous integration with GitHub Actions

**Status:** Done (approved in chat on 2026-12-18)
**Date:** 2026-12-18
**Branch:** `chore/github-actions-ci`

## 1. Goal

Every pull request and every push to `main` runs the backend build and full test suite, plus the frontend type check, lint and build, on GitHub Actions. The README shows the result as a status badge. This is step 1 of the CV roadmap agreed in chat on 2026-12-18 (CI → Flyway and Testcontainers → demo mode → blocker board → issue linking → chat agent). Every later step relies on it to prove the build still passes.

## 2. Current state (checked 2026-12-18)

- **No CI.** `.github/` does not exist.
- **The backend wrapper isn't executable in git.** `git ls-files -s backend/mvnw` shows mode `100644`, so `./mvnw` fails on a Linux runner with "permission denied". The Dockerfile works around this with `chmod +x mvnw` (`backend/Dockerfile:16`).
- **The backend targets Java 21** (`backend/pom.xml:30`), with Maven 3.9.12 through wrapper 3.3.4 (`backend/.mvn/wrapper/maven-wrapper.properties`).
- **The backend tests pass except one that needs a database.** `./mvnw -q test "-Dtest=!BackendApplicationTests"` exits 0 locally. `BackendApplicationTests.contextLoads` needs PostgreSQL at `DATABASE_URL`, which defaults to `jdbc:postgresql://localhost:5432/standupdb` with user `postgres` (`application.properties:8-11`). The AI tests use a local stub server (`support/StubHttpServer.java`), so tests need no secrets. `jwt.secret` has a default (`JwtUtil.java:16`).
- **Frontend:**
  - `npx tsc --noEmit` passes.
  - `npm run build` passes, and needs no env vars (`next.config.ts` falls back to `http://localhost:8080/api`).
  - `npm run lint` **fails with 2 errors**: `tailwind.config.ts:90` uses `require("tailwindcss-animate")` and `require("@tailwindcss/typography")` (rule `@typescript-eslint/no-require-imports`). There are also 33 warnings.
  - Both plugins ship type declarations (`tailwindcss-animate/index.d.ts`, `@tailwindcss/typography/src/index.d.ts`).
- **Node versions:** local Node is 24.21. Vercel offers 26.x (the default for new projects), 24.x and 22.x. The project's own Vercel Node setting can't be seen from here.
- **The repository is public** (`gh repo view`).

## 3. Scenarios

- **A PR is opened or updated:** both jobs run, and the PR shows two checks, "Backend" and "Frontend".
- **A push to `main`** (a merge): both jobs run, and the README badge reflects the result.
- **A new push to the same PR while a run is in progress:** the older run is cancelled (`concurrency` with `cancel-in-progress`).
- **Failure paths:**
  - A compile or test failure → the Backend check fails and the PR shows a red X.
  - A lint error, type error or build failure → the Frontend check fails.
  - PostgreSQL fails to start → its health check fails and so does the job, visibly in the log.
- **PRs from forks:** they get a read-only token and no secrets. The workflow uses no secrets, so they work the same way.

## 4. Edge cases

- **Lint warnings don't fail CI**, only errors do. Making warnings fail is a separate cleanup.
- **The `contextLoads` test with `ddl-auto=update`** creates tables in the throwaway service container; nothing persists.
- **The `.env` loader** (`spring-dotenv`) finds no `.env` in CI, so the defaults plus the workflow env vars are used.

## 5. Risks

- **Security:**
  - Least privilege: `permissions: contents: read`.
  - `actions/checkout` with `persist-credentials: false`, so no token stays in the workspace.
  - No secrets are used. Workflow triggers are `pull_request`, never `pull_request_target`.
- **Data:** CI never touches Neon. It uses its own throwaway PostgreSQL container, with a dummy password visible in the workflow file.
- **Cost:** GitHub Actions is free for public repositories on standard runners. Both jobs have `timeout-minutes: 15`.
- **Deploy:** merging deploys `main`. The only runtime change is the Tailwind config import style, which the frontend build verifies. The `mvnw` mode change doesn't affect Render, because the Dockerfile already runs `chmod`.

## 6. Optimizations

- **In scope:**
  - Maven dependency cache (`setup-java` `cache: maven`, keyed on `**/pom.xml`).
  - npm cache (`setup-node` `cache: npm`, `cache-dependency-path: frontend/package-lock.json`).
  - Cancelling superseded runs.
- **Out of scope:**
  - The Next.js `.next/cache` build cache (nextjs.org CI build caching guide). It saves little time for a project this size and can be added later.
  - Path filters, because they complicate making these checks required later.

## 7. Decisions

| Decision | Alternatives | Choice and why |
|---|---|---|
| Database for `contextLoads` | Skip the test in CI; H2; Testcontainers | **A PostgreSQL service container** (`postgres:17`). It runs the whole suite against the real database engine without changing test code. Testcontainers comes in roadmap step 2 and will replace this. H2 would hide PostgreSQL-specific behaviour. |
| Making `mvnw` executable | `sh mvnw` in the workflow; `chmod` in a step | **Set the executable bit in git** (`git update-index --chmod=+x`). It fixes the root cause for everyone on Linux and macOS, not just CI. |
| Backend command | `test`; `package -DskipTests` | **`./mvnw -B -ntp verify`**. It compiles, runs every test and packages the jar, as the Docker build does. |
| Java distribution | Zulu; Corretto | **Temurin 21**, matching the Dockerfile's `eclipse-temurin:21` images. It also gives CI evidence for the open item in the Lombok plan (the build compiles on JDK 21). |
| Node version | 26 (Vercel's default for new projects); 22 | **24**, matching local development; it's an LTS version Vercel supports. **Open question for the user:** the Vercel project's Node setting (Settings → Build and Deployment). CI should match it. |
| Lint fix | Disable the rule for that file; rename to `.cjs` | **ESM default imports** (`import animate from "tailwindcss-animate"`). Tailwind v3 documents TypeScript/ESM configs, both plugins ship types, and the code then follows the lint rule instead of switching it off. |
| Structure | One job; separate workflow files | **One `ci.yml` with two parallel jobs** ("Backend", "Frontend"). They're faster in parallel, report as two clear checks, and keep one badge. |
| Action versions | Pin to commit SHAs | **Major tags**: `checkout@v7`, `setup-java@v6`, `setup-node@v7`. All three are official GitHub actions, and SHA pinning adds upkeep with no update tooling (no Dependabot here). Noted as a later hardening option. |

## 8. Official docs consulted

Saved under `.docs/reference/github-actions-2026-12/` and `.docs/reference/tailwindcss-3.4/` (each has a `SOURCE.md`):
- actions/checkout v7.0.1, setup-java v6.3.0, setup-node v7.2.0 (READMEs and latest releases)
- GitHub docs: workflow syntax, PostgreSQL service containers, status badges
- Node.js release index (26.x and 24.x LTS); Vercel's supported Node versions
- Next.js 15 CI build caching guide
- Tailwind CSS v3 configuration ("Using ESM or TypeScript")

## 9. Test strategy

- **Locally, before pushing:** `npm run lint` shows 0 errors; `npx tsc --noEmit` and `npm run build` pass; `git ls-files -s backend/mvnw` shows `100755`.
- **The real proof:** the workflow run on the PR goes green on both jobs, and the Backend job log shows `BackendApplicationTests` ran against the service container.
- **Proof that failures are caught:** reading the logs shows each step's exit code gates the job. I won't push a deliberately broken commit, to keep the history clean.

## 10. User-visible and API changes

- PRs show "Backend" and "Frontend" checks.
- The README shows a CI badge.
- No app behaviour or API changes. The Tailwind config produces the same CSS; the build proves it compiles.

## 11. Deploy and config steps

None needed before merging: no secrets or env vars. Optional and the user's decision: after this merges, make the two checks required in branch protection (AGENTS.md section 11, "Branch protection").

## 12. Git plan

- Branch `chore/github-actions-ci` from an up-to-date `main`.
- One commit: `ci: add github actions workflow for backend and frontend`. Body: why the `mvnw` mode and Tailwind imports change.
- Files:
  - `.github/workflows/ci.yml` (new)
  - `backend/mvnw` (mode only)
  - `frontend/tailwind.config.ts`
  - `README.md`
  - `AGENTS.md`
  - `.docs/plans/2026-12-18-lombok-jdk27-editor-support.md` (only if CI on JDK 21 passes)
  - this plan
- The user approves the commit, push, PR and merge, each separately. The branch is kept after the merge.
- Implementation: OpenCode with DeepSeek writes the workflow, the Tailwind fix and the doc edits from this plan. Claude makes the `mvnw` mode change (a git index operation, which the OpenCode run isn't allowed to do) and checks the result.

## 13. Doc updates

- **`README.md`:** a CI badge under the title, linking to the workflow:
  `[![CI](https://github.com/SiamFS/StandupStrip/actions/workflows/ci.yml/badge.svg)](https://github.com/SiamFS/StandupStrip/actions/workflows/ci.yml)`
- **`AGENTS.md` section 8:** add a "CI" row: `.github/workflows/ci.yml` runs on PRs and pushes to `main`; Backend = `./mvnw -B -ntp verify` with a PostgreSQL 17 service container; Frontend = `npm ci`, type check, lint, build on Node 24. Update the "Backend tests (all)" note: CI runs `contextLoads` against the service container.
- **`AGENTS.md` section 11:** add this plan to the planned-work table.
- **The Lombok plan:** if the Backend job passes on Temurin 21, record it as evidence that the build compiles on JDK 21. Its status stays `In progress` unless the user confirms the Render build.

## Workflow file (exact content)

```yaml
name: CI

on:
  pull_request:
  push:
    branches: [main]

permissions:
  contents: read

concurrency:
  group: ${{ github.workflow }}-${{ github.ref }}
  cancel-in-progress: true

jobs:
  backend:
    name: Backend
    runs-on: ubuntu-latest
    timeout-minutes: 15
    defaults:
      run:
        working-directory: backend
    services:
      postgres:
        image: postgres:17
        env:
          POSTGRES_DB: standupdb
          POSTGRES_USER: postgres
          POSTGRES_PASSWORD: postgres
        ports:
          - 5432:5432
        options: >-
          --health-cmd pg_isready
          --health-interval 10s
          --health-timeout 5s
          --health-retries 5
    env:
      DATABASE_URL: jdbc:postgresql://localhost:5432/standupdb
      DATABASE_USERNAME: postgres
      DATABASE_PASSWORD: postgres
    steps:
      - uses: actions/checkout@v7
        with:
          persist-credentials: false
      - uses: actions/setup-java@v6
        with:
          distribution: temurin
          java-version: '21'
          cache: maven
      - name: Build and test
        run: ./mvnw -B -ntp verify

  frontend:
    name: Frontend
    runs-on: ubuntu-latest
    timeout-minutes: 15
    defaults:
      run:
        working-directory: frontend
    steps:
      - uses: actions/checkout@v7
        with:
          persist-credentials: false
      - uses: actions/setup-node@v7
        with:
          node-version: '24'
          cache: npm
          cache-dependency-path: frontend/package-lock.json
      - name: Install dependencies
        run: npm ci
      - name: Type check
        run: npx tsc --noEmit
      - name: Lint
        run: npm run lint
      - name: Build
        run: npm run build
```

## Tailwind change (exact)

`frontend/tailwind.config.ts`: add after line 1
```ts
import animate from "tailwindcss-animate";
import typography from "@tailwindcss/typography";
```
and change line 90 to `plugins: [animate, typography],`.

## Progress

- [x] Plan approved
- [x] Branch created from up-to-date `main`
- [x] `mvnw` executable bit set (Claude)
- [x] Workflow, Tailwind fix, README and AGENTS.md edits (OpenCode/DeepSeek)
- [x] Local checks: lint 0 errors, type check, build
- [x] Commit (approval)
- [x] Push and PR (approval): PR #17
- [x] CI green on the PR (Backend 1m3s, Frontend 55s, run https://github.com/SiamFS/StandupStrip/actions/runs/50274783310); mergeable. GitGuardian flagged the dummy `postgres` service-container password as a Generic Password (incident 17602479); the user chose to resolve it as a false positive.
- [x] Merge (approval: "merge it")
- [x] Status `Done`, `main` pulled, branch kept
