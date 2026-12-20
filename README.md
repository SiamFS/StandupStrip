# StandUpStrip

[![CI](https://github.com/SiamFS/StandupStrip/actions/workflows/ci.yml/badge.svg)](https://github.com/SiamFS/StandupStrip/actions/workflows/ci.yml)

> *"Daily standups without the daily meeting."*

**StandUpStrip** is a lightweight async standup tool that lets remote teams submit daily updates and get AI-powered summaries—replacing fragmented Slack threads and eliminating daily standup meetings.

[![Built with BMad](https://img.shields.io/badge/Agentic_Coding-BMad_Method-blueviolet?style=for-the-badge)](docs/bmad/README.md)

> This project was architected and built using the **BMad Method**, a structured agentic coding framework. The complete documentation lifecycle—from brainstorming to QA verification—is available in the **[Project Documentation Suite](docs/bmad/README.md)**.

## ✨ Features

- **User Authentication** — Email/password with JWT, email verification, and password reset
- **Team Management** — Create teams, invite members via code, manage settings
- **Daily Standups** — Submit Yesterday/Today/Blockers updates
- **AI Summaries** — One-click daily & weekly AI-generated summaries (Groq: gpt-oss-120b, with gpt-oss-20b and a template as fallbacks)
- **Demo login** — "Fill in team owner" / "Fill in team member" on the login page fills in a sample account (password `demo1234`) for a team with two weeks of standups; it resets on every server start and sends no email (`DEMO_ENABLED=true`)
- **Blocker Board** — Blockers from standups stay open until resolved, with their age; AI groups the open ones by theme (Groq structured output)
- **Participation Heatmap** — GitHub-style activity visualization
- **Secure Team Deletion** — Password verification for destructive actions

## � Screenshots

### Dashboard & Activity
![Team Dashboard](docs/assets/Dashboard_Team.png)
![Participation Heatmap](docs/assets/participation_heatmap.png)

### Standups & AI Reports
![Submit Standup](docs/assets/submit_standup.png)
![AI Summaries](docs/assets/ai_summeries.png)

### Management & Notifications
![Team Settings](docs/assets/team_settings.png)
![Email Reminder](docs/assets/email_reminder_standup.png)

### Authentication
<p float="left">
  <img src="docs/assets/login.png" width="30%" />
  <img src="docs/assets/register.png" width="30%" /> 
  <img src="docs/assets/forget_password.png" width="30%" />
</p>


## �🛠️ Tech Stack

| Layer | Technology |
|-------|------------|
| Frontend | Next.js 15, React 19, Tailwind CSS, shadcn/ui |
| Backend | Spring Boot 4, Java 21 |
| Database | PostgreSQL |
| AI | Groq API (OpenAI-compatible chat completions) |
| Auth | JWT |

---
 
 ## 📊 Database Schema
 
 ![StandUpStrip ER Diagram](docs/er_diagram.png)
 
 ---

## 🚀 Setup Instructions

### Prerequisites

- **Node.js** 20+ and npm (CI uses Node 24)
- **Java** 21 (JDK)
- **PostgreSQL** 17 (other recent versions should work; the tests use 17)
- **Docker**, only to run the backend tests (Testcontainers starts PostgreSQL)
- **Groq API Key** (from the [Groq console](https://console.groq.com/keys)); optional, without it summaries use a template

---

### 1. Clone the Repository

```bash
git clone https://github.com/SiamFS/StandupStrip.git
cd StandupStrip
```

---

### 2. Database Setup

Create a PostgreSQL database:

```sql
CREATE DATABASE standupdb;
```

You don't create any tables yourself: Flyway applies the migrations in `backend/src/main/resources/db/migration` when the backend starts.

---

### 3. Backend Setup (Spring Boot)

```bash
cd backend
```

#### Configure Environment Variables

Copy `backend/.env.example` to `backend/.env` and fill it in. `.env` is gitignored, and the backend loads it on startup when you run it from `backend/`. The main settings:

```bash
# Database: "local" uses the LOCAL_DATABASE_* values.
# "cloud" uses CLOUD_DATABASE_* (the production Neon database), so keep "local" for development.
DB_STATUS=local
LOCAL_DATABASE_URL=jdbc:postgresql://localhost:5432/standupdb
LOCAL_DATABASE_USERNAME=your_postgres_username
LOCAL_DATABASE_PASSWORD=your_postgres_password

# JWT
JWT_SECRET=your_secure_jwt_secret_key_at_least_256_bits
JWT_EXPIRATION=86400000

# AI summaries (Groq). Optional: without a key, summaries use a template.
# See backend/.env.example for the optional AI_CHAT_* settings.
AI_CHAT_KEY=your_groq_api_key

# Email (Brevo transactional email HTTP API). Leave BREVO_API_KEY empty to disable email;
# new accounts are then verified automatically.
BREVO_API_KEY=your_brevo_api_key
BREVO_FROM_EMAIL=sender_verified_in_brevo@example.com
BREVO_FROM_NAME=StandUpStrip

# Frontend URL
FRONTEND_URL=http://localhost:3000

# Time zone for "today" and timestamps (default Asia/Dhaka)
APP_TIME_ZONE=Asia/Dhaka

# Demo team and the demo account buttons on the login page (default false)
DEMO_ENABLED=false
```

> **AI limits.** On Groq's free tier, each model allows about 10 requests per minute and 100 per day (check your own limits at https://console.groq.com/settings/limits). StandUpStrip tries `openai/gpt-oss-120b`, then `openai/gpt-oss-20b`, then a built-in template, so generating a summary never fails because of the AI provider. Each summary shows which model wrote it.

#### Run the Backend

```bash
./mvnw spring-boot:run        # Windows: .\mvnw spring-boot:run
```

The backend will start at **http://localhost:8080**

---

### 4. Frontend Setup (Next.js)

```bash
cd frontend
```

#### Install Dependencies

```bash
npm install
```

#### Configure Environment (optional)

By default the browser calls `/api/*` on the Next.js app, which forwards to `BACKEND_API_URL` (default `http://localhost:8080/api`, see `frontend/next.config.ts`). To point at another backend, create `.env.local`:

```bash
BACKEND_API_URL=http://localhost:8080/api
```

Setting `NEXT_PUBLIC_API_URL` instead makes the browser call the backend directly; the backend's `ALLOWED_ORIGINS` must then include the frontend origin.

#### Run the Frontend

```bash
npm run dev
```

The frontend will start at **http://localhost:3000**

---

## 📁 Project Structure

```
StandupStrip/
├── backend/                 # Spring Boot API
│   ├── src/main/java/      # Java source code
│   │   └── com/siamcode/backend/
│   │       ├── controller/ # REST controllers
│   │       ├── service/    # Business logic
│   │       ├── entity/     # JPA entities
│   │       ├── repository/ # Data access
│   │       └── security/   # JWT authentication
│   └── src/main/resources/ # Configuration files
├── frontend/               # Next.js application
│   ├── app/               # App Router pages
│   ├── components/        # React components
│   ├── contexts/          # React contexts
│   └── lib/               # Utilities
└── docs/                  # Documentation
    ├── bmad/             # BMad Project Artifacts (PRD, Architecture, UX Specs)
    ├── stories/          # Implemented User Stories
    └── er_diagram.puml   # Database ER diagram
```

---

### 🎬 Complete Workflow Demo

[![Watch the Demo](https://img.shields.io/badge/▶️_Watch_Demo-Complete_Workflow-red?style=for-the-badge&logo=googledrive)](https://drive.google.com/drive/folders/1BUalizSjrSjn9EvcnxDgb7CS1eRXb3sD?usp=sharing)

> **📺 [Click here to watch the complete workflow video](https://drive.google.com/drive/folders/1BUalizSjrSjn9EvcnxDgb7CS1eRXb3sD?usp=sharing)**

## 🤖 AI Log


For a comprehensive, step-by-step log of how AI was used to build this application, please refer to the **[AI Log](docs/AI_LOG.md)**.

### 🧠 Proof of Ideation

*   **[Finding 5 Ideas (PDF)](docs/proof_of_ideation/proof.pdf)** — Initial brainstorming and concept selection.
*   **Master Prompt** — The core prompt used to drive the AI development:
    ![Master Prompt](docs/proof_of_ideation/master_prompt.jpg)
