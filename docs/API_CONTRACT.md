# StandUpStrip — API Contract Documentation

**Version:** 1.0  
**Base URL:** `http://localhost:8080`  
**Authentication:** Bearer Token (JWT)

---

## Table of Contents

1. [Authentication](#1-authentication)
2. [Users](#2-users)
3. [Teams](#3-teams)
4. [Standups](#4-standups)
5. [Summaries](#5-summaries)
6. [Blockers](#6-blockers)
7. [Statistics](#7-statistics)
8. [Error Responses](#8-error-responses)

---

## 1. Authentication

### POST /api/auth/register

Register a new user account.

**Request Body:**
```json
{
  "name": "John Doe",
  "email": "john@example.com",
  "password": "securePassword123"
}
```

**Field Validation:**
| Field | Type | Required | Constraints |
|-------|------|----------|-------------|
| name | string | Yes | 1-255 characters |
| email | string | Yes | Valid email format, unique |
| password | string | Yes | Minimum 8 characters |

**Success Response (201 Created):**
```json
{
  "token": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...",
  "user": {
    "id": 1,
    "name": "John Doe",
    "email": "john@example.com"
  }
}
```

**Error Responses:**
| Status | Condition |
|--------|-----------|
| 400 | Validation error (invalid email, short password) |
| 409 | Email already registered |

---

### POST /api/auth/login

Authenticate an existing user.

**Request Body:**
```json
{
  "email": "john@example.com",
  "password": "securePassword123"
}
```

**Success Response (200 OK):**
```json
{
  "token": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...",
  "user": {
    "id": 1,
    "name": "John Doe",
    "email": "john@example.com",
    "verified": true,
    "createdAt": "2026-01-02T10:00:00",
    "demo": false
  }
}
```

`user.demo` is `true` only for the demo accounts (see `GET /api/auth/demo`).

**Error Responses:**
| Status | Condition |
|--------|-----------|
| 401 | Invalid email or password (also for an email with no account, so login doesn't reveal which emails are registered) |
| 401 | Email not verified (returned only when the password is correct) |

---

### GET /api/auth/demo

Whether the demo is switched on (`DEMO_ENABLED`), and the demo accounts' sign-in details. Public. The login page uses them to fill in the form; the visitor then signs in with `POST /api/auth/login`. The demo team ("Northwind Platform") is reset on every server start.

**Success Response (200 OK):**
```json
{
  "enabled": true,
  "accounts": [
    { "role": "OWNER", "name": "Maya Chen", "email": "maya.chen@demo.example.com", "password": "demo1234" },
    { "role": "MEMBER", "name": "Arif Rahman", "email": "arif.rahman@demo.example.com", "password": "demo1234" }
  ]
}
```
When the demo is off: `{ "enabled": false, "accounts": [] }`.

The demo password is public on purpose. Demo accounts cannot change it or use it for anything that sends email.

**Demo restrictions.** Demo users get `403 This isn't available in the demo` when they update their profile, create, rename or delete a team, add or remove members, join a team by code, accept or decline invitations, or send reminders. Nobody can join the demo team by code. Password reset and resend-verification do nothing for demo accounts. The backend never sends email to reserved domains (`example.com/.net/.org`, `.test`, `.example`, `.invalid`, `.localhost`).

---

### GET /api/auth/verify

Verify user email address using token from email link.

**Query Parameters:**
| Parameter | Type | Required |
|-----------|------|----------|
| token | string | Yes |

**Success Response (200 OK):**
```
Email verified successfully. You can now login.
```

**Error Responses:**
| Status | Condition |
|--------|-----------|
| 400 | Invalid or expired token |

---

### POST /api/auth/forgot-password

Initiate password reset. Sends reset email if user exists.

**Request Body:**
```json
{
  "email": "john@example.com"
}
```

**Field Validation:**
| Field | Type | Required | Constraints |
|-------|------|----------|-------------|
| email | string | Yes | Valid email format |

**Success Response (200 OK):** Empty body (always returns 200 for security, even for an unknown email)

**Error Responses:**
| Status | Condition |
|--------|-----------|
| 400 | Missing or invalid email format |

---

### POST /api/auth/reset-password

Reset password using token from email link.

**Request Body:**
```json
{
  "token": "reset-token-from-email",
  "password": "newPassword123"
}
```

**Field Validation:**
| Field | Type | Required | Constraints |
|-------|------|----------|-------------|
| token | string | Yes | Non-blank |
| password | string | Yes | Minimum 8 characters |

**Success Response (200 OK):** Empty body

**Error Responses:**
| Status | Condition |
|--------|-----------|
| 400 | Invalid or expired token, or validation error |

---

### POST /api/auth/resend-verification

Resend verification email to current authenticated user.

**Headers:**
```
Authorization: Bearer <token>
```

**Success Response (200 OK):**
```
Verification email sent successfully.
```

**Error Responses:**
| Status | Condition |
|--------|-----------|
| 401 | Not authenticated |
| 400 | Email already verified |

---

### POST /api/auth/verify-password

Verify current user's password (used for sensitive operations like team deletion).

**Headers:**
```
Authorization: Bearer <token>
```

**Request Body:**
```json
{
  "password": "currentPassword123"
}
```

**Success Response (200 OK):** Empty body

**Error Responses:**
| Status | Condition |
|--------|-----------|
| 401 | Invalid password |

---

## 2. Users

### GET /api/users/{id}

Get user profile by ID.

**Headers:**
```
Authorization: Bearer <token>
```

**Success Response (200 OK):**
```json
{
  "id": 1,
  "name": "John Doe",
  "email": "john@example.com"
}
```

**Error Responses:**
| Status | Condition |
|--------|-----------|
| 401 | Missing or invalid token |
| 403 | Cannot view another user's profile |
| 404 | User not found |

---

### PUT /api/users/{id}

Update user profile.

**Headers:**
```
Authorization: Bearer <token>
```

**Request Body:**
```json
{
  "name": "John Updated"
}
```

**Field Validation:**
| Field | Type | Required | Constraints |
|-------|------|----------|-------------|
| name | string | Yes | 2-255 characters |

**Success Response (200 OK):**
```json
{
  "id": 1,
  "name": "John Updated",
  "email": "john@example.com"
}
```

**Error Responses:**
| Status | Condition |
|--------|-----------|
| 400 | Missing or invalid name |
| 401 | Missing or invalid token |
| 403 | Cannot update other user's profile |
| 404 | User not found |

---

## 3. Teams

### POST /api/teams

Create a new team. Authenticated user becomes owner.

**Headers:**
```
Authorization: Bearer <token>
```

**Request Body:**
```json
{
  "name": "Engineering Team"
}
```

**Success Response (201 Created):**
```json
{
  "id": 1,
  "name": "Engineering Team",
  "ownerUserId": 1,
  "inviteCode": "AB12CD34",
  "createdAt": "2026-01-02T10:00:00Z"
}
```

---

### GET /api/teams

Get all teams the authenticated user is a member of.

**Headers:**
```
Authorization: Bearer <token>
```

**Success Response (200 OK):**
```json
[
  {
    "id": 1,
    "name": "Engineering Team",
    "ownerUserId": 1,
    "inviteCode": "AB12CD34",
    "createdAt": "2026-01-02T10:00:00Z"
  },
  {
    "id": 2,
    "name": "Design Team",
    "ownerUserId": 5,
    "inviteCode": "XY99ZZ11",
    "createdAt": "2026-01-01T08:00:00Z"
  }
]
```

---

### GET /api/teams/{id}

Get team details by ID.

**Headers:**
```
Authorization: Bearer <token>
```

**Success Response (200 OK):**
```json
{
  "id": 1,
  "name": "Engineering Team",
  "ownerUserId": 1,
  "inviteCode": "AB12CD34",
  "createdAt": "2026-01-02T10:00:00Z"
}
```

**Error Responses:**
| Status | Condition |
|--------|-----------|
| 401 | Missing or invalid token |
| 403 | Not a team member |
| 404 | Team not found or deleted |

---

### PUT /api/teams/{id}

Update team details. Only owner can update. Both fields are optional: a field left out (or `null`) keeps its current value, so sending only `name` doesn't change the description. An empty `description` clears it. Values are trimmed.

**Headers:**
```
Authorization: Bearer <token>
```

**Request Body:**
```json
{
  "name": "Updated Team Name",
  "description": "Optional, up to 1000 characters"
}
```

**Success Response (200 OK):**
```json
{
  "id": 1,
  "name": "Updated Team Name",
  "ownerUserId": 1,
  "inviteCode": "AB12CD34",
  "createdAt": "2026-01-02T10:00:00Z"
}
```

**Error Responses:**
| Status | Condition |
|--------|-----------|
| 400 | Name is blank or not 2–255 characters, or description is over 1000 characters |
| 403 | Not team owner |
| 404 | Team not found |

---

### DELETE /api/teams/{id}

Soft delete a team. Only owner can delete.

**Headers:**
```
Authorization: Bearer <token>
```

**Success Response (204 No Content)**

**Error Responses:**
| Status | Condition |
|--------|-----------|
| 403 | Not team owner |
| 404 | Team not found |

---

### GET /api/teams/{id}/members

Get all members of a team.

**Headers:**
```
Authorization: Bearer <token>
```

**Success Response (200 OK):**
```json
[
  {
    "id": 1,
    "name": "John Doe",
    "email": "john@example.com"
  },
  {
    "id": 5,
    "name": "Jane Smith",
    "email": "jane@example.com"
  }
]
```

**Error Responses:**
| Status | Condition |
|--------|-----------|
| 401 | Missing or invalid token |
| 403 | Not a team member |

---

### POST /api/teams/{id}/members

Add a member to team by email. Only owner can add.

**Headers:**
```
Authorization: Bearer <token>
```

**Request Body:**
```json
{
  "email": "newmember@example.com",
  "role": "MEMBER"
}
```

**Success Response (201 Created):** Empty body

**Error Responses:**
| Status | Condition |
|--------|-----------|
| 400 | User already a member |
| 403 | Not team owner |
| 404 | User not found with email |

---

### DELETE /api/teams/{id}/members/{userId}

Remove a member from team. Only owner can remove.

**Headers:**
```
Authorization: Bearer <token>
```

**Success Response (204 No Content)**

**Error Responses:**
| Status | Condition |
|--------|-----------|
| 400 | Cannot remove owner |
| 403 | Not team owner |
| 404 | Member not found |

---

### GET /api/teams/join/{code}

Preview team before joining.

**Headers:**
```
Authorization: Bearer <token>
```

**Success Response (200 OK):**
```json
{
  "id": 1,
  "name": "Engineering Team",
  "ownerUserId": 1,
  "inviteCode": "AB12CD34",
  "createdAt": "2026-01-02T10:00:00Z"
}
```

**Error Responses:**
| Status | Condition |
|--------|-----------|
| 404 | Invalid invite code |

---

### POST /api/teams/join/{code}

Join a team using invite code.

**Headers:**
```
Authorization: Bearer <token>
```

**Success Response (201 Created):** Empty body

**Error Responses:**
| Status | Condition |
|--------|-----------|
| 400 | Already a member |
| 404 | Invalid invite code |

---

## 4. Standups

### POST /api/standups/teams/{teamId}

Submit a daily standup. One per user per team per day.

**Headers:**
```
Authorization: Bearer <token>
```

**Request Body:**
```json
{
  "yesterdayText": "Completed API integration and wrote tests",
  "todayText": "Working on dashboard UI components",
  "blockersText": "Waiting for design review"
}
```

**Field Validation:**
| Field | Type | Required | Max Length |
|-------|------|----------|------------|
| yesterdayText | string | Yes | 2000 chars |
| todayText | string | Yes | 2000 chars |
| blockersText | string | No | 1000 chars |

**Success Response (201 Created):**
```json
{
  "id": 1,
  "teamId": 1,
  "userId": 1,
  "userName": "John Doe",
  "date": "2026-01-02",
  "yesterdayText": "Completed API integration and wrote tests",
  "todayText": "Working on dashboard UI components",
  "blockersText": "Waiting for design review",
  "createdAt": "2026-01-02T10:30:00Z"
}
```

**Error Responses:**
| Status | Condition |
|--------|-----------|
| 400 | Already submitted today |
| 403 | Not a team member |

---

### GET /api/standups/teams/{teamId}?date=YYYY-MM-DD

Get all standups for a team on a specific date.

**Headers:**
```
Authorization: Bearer <token>
```

**Query Parameters:**
| Parameter | Type | Required | Default |
|-----------|------|----------|---------|
| date | string (YYYY-MM-DD) | No | Today |

**Success Response (200 OK):**
```json
[
  {
    "id": 1,
    "teamId": 1,
    "userId": 1,
    "userName": "John Doe",
    "date": "2026-01-02",
    "yesterdayText": "Completed API integration",
    "todayText": "Working on dashboard",
    "blockersText": "Need design review",
    "createdAt": "2026-01-02T10:30:00Z"
  },
  {
    "id": 2,
    "teamId": 1,
    "userId": 5,
    "userName": "Jane Smith",
    "date": "2026-01-02",
    "yesterdayText": "Finished mockups",
    "todayText": "Starting frontend implementation",
    "blockersText": null,
    "createdAt": "2026-01-02T09:15:00Z"
  }
]
```

---

### GET /api/standups/teams/{teamId}/range

Get standups within a date range.

**Headers:**
```
Authorization: Bearer <token>
```

**Query Parameters:**
| Parameter | Type | Required |
|-----------|------|----------|
| startDate | string (YYYY-MM-DD) | Yes |
| endDate | string (YYYY-MM-DD) | Yes |

**Success Response (200 OK):** Array of standup objects

---

### PUT /api/standups/{id}

Update an existing standup. Only same-day edits allowed.

**Headers:**
```
Authorization: Bearer <token>
```

**Request Body:**
```json
{
  "yesterdayText": "Updated yesterday text",
  "todayText": "Updated today text",
  "blockersText": "Updated blockers"
}
```

**Success Response (200 OK):** Updated standup object

**Error Responses:**
| Status | Condition |
|--------|-----------|
| 400 | Cannot edit past standups |
| 403 | Not your standup |
| 404 | Standup not found |

---

### DELETE /api/standups/{id}

Delete a standup.

**Headers:**
```
Authorization: Bearer <token>
```

**Success Response (204 No Content)**

**Error Responses:**
| Status | Condition |
|--------|-----------|
| 403 | Not your standup |
| 404 | Standup not found |

---

## 5. Summaries

### POST /api/summaries/teams/{teamId}/generate?date=YYYY-MM-DD

Generate an AI summary for a specific date.

**Headers:**
```
Authorization: Bearer <token>
```

**Query Parameters:**
| Parameter | Type | Required | Default |
|-----------|------|----------|---------|
| date | string (YYYY-MM-DD) | No | Today |

**Success Response (201 Created):**
```json
{
  "id": 1,
  "teamId": 1,
  "date": "2026-01-02",
  "summaryText": "## Team Summary — January 2, 2026\n\n### Overview\nThe team made significant progress on both backend and frontend development. 2 of 3 team members submitted standups.\n\n### Key Themes\n- **API Development:** Completed integration work (John)\n- **Frontend:** Dashboard UI components in progress (John)\n- **Design:** Mockups completed, moving to implementation (Jane)\n\n### Blockers\n1. **Design Review Needed** — John is waiting for design feedback",
  "generatedByAi": true,
  "createdAt": "2026-01-02T11:00:00Z",
  "aiModel": "openai/gpt-oss-120b"
}
```

`aiModel` names the model that wrote the summary. It is `"template"` (with `generatedByAi: false`) when no AI model was available and the built-in template was used, and `null` for summaries created before this field existed. AI provider failures never cause an error response: the template is returned instead.

**Error Responses:**
| Status | Condition |
|--------|-----------|
| 400 | No standups to summarize |
| 403 | Not a team member |

---

### GET /api/summaries/teams/{teamId}?date=YYYY-MM-DD

Get summary for a specific date.

**Headers:**
```
Authorization: Bearer <token>
```

**Query Parameters:**
| Parameter | Type | Required | Default |
|-----------|------|----------|---------|
| date | string (YYYY-MM-DD) | No | Today |

**Success Response (200 OK):** Summary object or empty

---

### GET /api/summaries/teams/{teamId}/range

Get summaries within a date range.

**Headers:**
```
Authorization: Bearer <token>
```

**Query Parameters:**
| Parameter | Type | Required |
|-----------|------|----------|
| startDate | string (YYYY-MM-DD) | Yes |
| endDate | string (YYYY-MM-DD) | Yes |

**Success Response (200 OK):** Array of summary objects

---

### POST /api/weekly-summaries/teams/{teamId}/generate

Generate an AI-powered summary of the last 7 days (including today) and email it to the team owner. The email is sent only after the summary is saved.

**Headers:**
```
Authorization: Bearer <token>
```

**Success Response (200 OK):**
```json
{
  "id": 1,
  "teamId": 1,
  "weekStartDate": "2026-12-12",
  "weekEndDate": "2026-12-18",
  "summaryText": "## 📅 Weekly Summary: 2026-12-12 to 2026-12-18\n\n**Total Standups:** 9\n\n---\n\n...",
  "sentToOwner": true,
  "createdAt": "2026-12-18T11:00:00",
  "aiModel": "openai/gpt-oss-120b"
}
```

`aiModel` follows the same rules as for daily summaries.

`sentToOwner` is `true` only once Brevo has accepted the email. The request waits up to 3 seconds for that answer; if it comes later, the stored summary is updated then, so a later `GET` shows `true`. It stays `false` when email is not configured or the send failed.

**Error Responses:**
| Status | Condition |
|--------|-----------|
| 400 | No standups in the last 7 days, or a summary already exists for this week |
| 403 | Not team owner |

---

## 6. Blockers

Every standup whose blocker text reports a real blocker creates a blocker (text such as "None", "n/a" or "-" does not). It stays OPEN until the reporter or the team owner resolves it. Editing today's standup updates its open blocker; clearing the text removes it; deleting the standup removes an open blocker and keeps a resolved one (with `standupId` null). The owner gets one alert email per new blocker, never for their own.

All endpoints need `Authorization: Bearer <token>` and are limited to ACCEPTED members of the team. A deleted team returns 404 "Team has been deleted".

### GET /api/blockers/teams/{teamId}?status=OPEN|RESOLVED

`status` defaults to `OPEN` (oldest first). `RESOLVED` returns blockers resolved in the last 30 days, newest first, at most 100.

**Success Response (200 OK):**
```json
[
  {
    "id": 12,
    "teamId": 1,
    "standupId": 40,
    "reportedByUserId": 3,
    "reportedByName": "Sam",
    "text": "Waiting on staging DB credentials",
    "reportedOn": "2026-12-17",
    "ageDays": 2,
    "status": "OPEN",
    "resolvedAt": null,
    "resolvedByUserId": null,
    "resolvedByName": null,
    "resolutionNote": null
  }
]
```

**Error Responses:**
| Status | Condition |
|--------|-----------|
| 400 | `status` is not OPEN or RESOLVED |
| 403 | Not a member of the team |
| 404 | Team not found or deleted |

### POST /api/blockers/{blockerId}/resolve

Body optional: `{ "note": "Ops shared the credentials" }` (at most 500 characters; trimmed, empty becomes null). Returns the updated blocker.

| Status | Condition |
|--------|-----------|
| 400 | Already resolved, or note over 500 characters |
| 403 | Not the reporter or the team owner, or not a member |
| 404 | Blocker or team not found |

### POST /api/blockers/{blockerId}/reopen

No body. Clears the resolver, time and note. Returns the updated blocker. Errors as for resolve (400 when it is already open).

### GET /api/blockers/teams/{teamId}/themes

Returns the last AI grouping of the team's open blockers, without calling the AI. Blockers resolved since then are left out of the themes.

**Success Response (200 OK):**
```json
{
  "themes": [
    { "title": "CI pipeline timeouts", "summary": "Integration tests exceed the CI time limit; split or speed up the slow suites.", "blockerIds": [14, 17] }
  ],
  "openCount": 3,
  "groupedCount": 2,
  "omittedCount": 0,
  "stale": true,
  "aiAvailable": true,
  "aiModel": "openai/gpt-oss-120b",
  "generatedAt": "2026-12-19T09:12:03.120453",
  "nextRefreshAt": null
}
```

- `stale`: the open blockers changed since this grouping.
- `aiAvailable`: false when the last attempt got no AI answer (or AI isn't configured and there is no grouping yet).
- `omittedCount`: open blockers left out because more than 60 were open (the 60 most recent are grouped).
- `nextRefreshAt`: set while the one-minute cooldown after the last grouping is running.

### POST /api/blockers/teams/{teamId}/themes

Regroups the open blockers with one AI call (Groq structured output, `json_schema` in strict mode) and returns the same shape as the GET. No AI call is made when there are no open blockers, when the open blockers are unchanged since the last successful grouping, or within one minute of the last attempt for the team; the cached report is returned instead. The AI sees blocker labels (`B1`, `B2`, …) and member labels only, never names or emails.

---

## 7. Statistics

### GET /api/stats/teams/{teamId}/heatmap

Get participation heatmap data (GitHub-style contribution graph).

**Headers:**
```
Authorization: Bearer <token>
```

**Query Parameters:**
| Parameter | Type | Required | Default |
|-----------|------|----------|---------|
| months | integer | No | 6 |

**Success Response (200 OK):**
```json
[
  {
    "date": "2026-01-02",
    "count": 5,
    "level": 2
  },
  {
    "date": "2026-01-01", 
    "count": 3,
    "level": 1
  }
]
```

**Level Scale:**
| Level | Count Range |
|-------|-------------|
| 0 | No standups |
| 1 | 1-2 standups |
| 2 | 3-4 standups |
| 3 | 5-6 standups |
| 4 | 7+ standups |

---

## 8. Error Responses

### Standard Error Format

All error responses follow this structure:

```json
{
  "status": 400,
  "error": "Bad Request",
  "message": "Descriptive error message here",
  "timestamp": "2026-01-02T10:00:00Z",
  "path": "/api/standups/teams/1"
}
```

### HTTP Status Codes

| Code | Name | Description |
|------|------|-------------|
| 200 | OK | Successful GET, PUT |
| 201 | Created | Successful POST |
| 204 | No Content | Successful DELETE |
| 400 | Bad Request | Validation error, business rule violation |
| 401 | Unauthorized | Not authenticated: missing, invalid or expired JWT token, or bad credentials |
| 403 | Forbidden | Authenticated but not allowed to do this |
| 404 | Not Found | Resource does not exist |
| 409 | Conflict | Duplicate resource (e.g., email) |
| 500 | Internal Server Error | Unexpected server error |

**401 vs 403:** a 401 means the request has no valid login (the frontend clears the session and sends the user to the login page). A 403 means the user is logged in but the action is not allowed for them; the session stays.

---

## 9. Common Headers

### Request Headers

```
Content-Type: application/json
Authorization: Bearer <jwt-token>
```

### Response Headers

```
Content-Type: application/json
Access-Control-Allow-Origin: http://localhost:3000
```

---

## 10. Rate Limiting (Future)

| Endpoint Pattern | Limit |
|------------------|-------|
| /api/auth/* | 10 requests/minute |
| /api/summaries/*/generate | 5 requests/minute |
| All other endpoints | 60 requests/minute |

---

**Document Status:** Implementation Ready
