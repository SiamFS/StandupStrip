# Plan: renaming a team keeps its description

**Status:** Done (the user said "ok fix it" in chat on 2026-12-18)
**Date:** 2026-12-18
**Branch:** `fix/team-rename-keeps-description`

## 1. Goal

Renaming a team in its settings no longer erases the team's description.

## 2. Todo list

- [x] `TeamService.updateTeam`: a field that is `null` in the request keeps its value; `name` is trimmed and a blank name is a 400 "Team name is required"; `description` is trimmed and an empty one clears it
- [x] `TeamController.updateTeam`: add `@Valid`, so the existing `@Size` limits on `UpdateTeamRequest` are enforced (they never ran)
- [x] `TeamServiceTest`: rename keeps description; description-only update keeps name; empty description clears; blank name rejected; non-owner rejected
- [x] `docs/API_CONTRACT.md` `PUT /api/teams/{id}`: optional fields, `description`, 400 errors
- [x] `AGENTS.md`: remove the "Rename erases description" known issue; add this plan
- [x] Verify: team tests, full `./mvnw -q test`. Result 2026-12-18: TeamServiceTest 12/12; full suite 76 tests, 0 failures, 0 errors

## 3. Current state

- `TeamService.java:103-104` set both `name` and `description` from the request. `frontend/app/teams/[id]/settings/page.tsx:83` sends only `{ name }`, so the description became `null`.
- `TeamController.java:52-55` had no `@Valid`, so `UpdateTeamRequest`'s `@Size` constraints were never checked, and a `null` name reached a `NOT NULL` column.

## 4. Scenarios and edge cases

- Owner renames (the settings page) → name changes, description kept.
- Owner sends only `description` → name kept. Sends `""` or whitespace → description cleared.
- Name `"   "` → 400 "Team name is required". Name of 1 character or over 255, or description over 1000 → 400 from validation.
- Non-owner → 403; deleted team → 400; unknown team → 404 (unchanged).

## 5. Risks

None beyond the endpoint itself: no data migration, no config. Server-side authorization unchanged.

## 6. Decisions

| Decision | Alternatives | Choice and why |
|---|---|---|
| Partial update | Frontend always sends both fields; a separate `PATCH` endpoint | **`null` means "keep" on the existing `PUT`**: fixes every client, not just the settings page, with no API addition. The settings page has no description field to send. |
| Clearing the description | A separate flag | **Empty string clears it**, stored as `null` like a team created without one. |

## 7. Docs consulted

Jakarta Bean Validation `@Valid` / `@Size` with Spring MVC `@RequestBody`: the same pattern is already used in `AuthController`, `StandupController` and `UserController`; no new framework feature.

## 8. Behaviour changes

- `PUT /api/teams/{id}`: omitted fields are kept; validation errors now return 400 instead of saving (or a 409/500 for a null name).

## 9. Deploy

None.

## 10. Git

One commit: `fix(teams): keep the description when a team is renamed`.

## 11. Out of scope

- `POST /api/teams` (create) also lacks `@Valid`; fixing it belongs with a review of `CreateTeamRequest`.
- The settings page has no way to edit the description; adding one is a UI feature.
