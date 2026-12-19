# Repo cleanup: committed logs and stale README

**Status:** In progress (items 1–3 done; item 4 waits for the user)

## 1. Goal

Close two known issues from `AGENTS.md` section 11: log files committed by mistake, and a README whose setup steps no longer match the project.

## 2. Current state (read 2026-12-20)

- `backend/build.log` (64 lines) and `backend/start_log.txt` (160 lines) are tracked. They are Maven and Spring Boot console output from an old local run. `backend/.gitignore` already ignores `*.log` and `build.log`, but not `start_log.txt`.
- `README.md`:
  - line 78 `cd Trainee_Siam` and line 172 `Trainee_Siam/`: the repository is `SiamFS/StandupStrip`;
  - line 119 sender example `your_verified_sender@gmail.com` reads as if Gmail is the mail service; email goes through the Brevo HTTP API (`EmailService`);
  - lines 100–124 list `DATABASE_URL`/`DATABASE_USERNAME`/`DATABASE_PASSWORD`. These still work (`StandupApplication` falls back to them when `DB_STATUS` is unset), but `backend/.env.example` uses `DB_STATUS=local` with `LOCAL_DATABASE_*`, and `DB_STATUS=cloud` points at production;
  - line 128 "Run with PowerShell script (loads .env automatically)": there is no script; `StandupApplication.main` loads `backend/.env`;
  - "Database Setup" does not say that Flyway creates the tables on startup;
  - prerequisites say Node.js 18+ and PostgreSQL 14+; CI uses Node 24 and the tests use PostgreSQL 17;
  - frontend env: only `NEXT_PUBLIC_API_URL` is mentioned; `BACKEND_API_URL` (the `/api` rewrite in `frontend/next.config.ts`) is the default route;
  - project structure lists `docs/PRD.md`, which does not exist.

## 3. Changes

1. `git rm` both log files; add `start_log.txt` to `backend/.gitignore` next to `build.log`.
2. README: fix the folder name, the clone URL, the env block (point to `.env.example`, `DB_STATUS=local`, warn that `cloud` is production), the run step, the Flyway note, the prerequisites, the frontend env, and the structure list.
3. `AGENTS.md`: remove the two known issues; add this plan to section 11.

## 4. Risks

None for runtime: no code or config the app reads changes. Deleting the logs loses nothing; they are old local console output.

## 5. Verification

- `git ls-files backend/*.log backend/start_log.txt` is empty after the change.
- Every command and env var name in the README is checked against `backend/.env.example`, `StandupApplication`, `frontend/next.config.ts` and `.github/workflows/ci.yml`.
- CI on the PR.

## 6. Git

Branch `chore/repo-cleanup`, one commit: `chore: remove committed log files and update the readme setup`.

## 7. AGENTS.md

Section 11: remove "Committed log files" and "Stale README"; add this plan.

## Checklist

- [x] 1. Remove the log files and ignore `start_log.txt`
- [x] 2. Update the README
- [x] 3. Update `AGENTS.md`
- [ ] 4. Commit, push, PR, merge (on the user's say)
