# Lendivo

A multi-vendor rental, resale and relocation marketplace with an integrated shop management platform.

## Technology stack
- Frontend: React + TypeScript + Vite
- Backend: Java 21 + Spring Boot + Maven
- Database: PostgreSQL
- Authentication: Spring Security + JWT (HS256)
- File storage (planned): MinIO
- Payment testing (planned): PayHere Sandbox
- Local infrastructure: Docker Compose

## Repository structure
```text
lendivo/
├── frontend/       React + TypeScript application
├── backend/        Spring Boot REST API
├── infrastructure/ Docker Compose and database setup
├── docs/           Architecture, API and development notes
└── .github/        Issue and pull request templates
```

## Prerequisites
- Node.js 22 LTS (or a compatible Node 22 release)
- npm
- Java 21
- Docker Desktop with Docker Compose
- Maven is not required: the Maven Wrapper (`backend/mvnw`, `backend/mvnw.cmd`, Maven 3.9.11) downloads it on first use.

## Run locally

### 0. Configure environment
Copy `.env.example` to `.env` in the repository root and fill in the required secret values:
`POSTGRES_PASSWORD`, `DB_PASSWORD` (must equal `POSTGRES_PASSWORD`), `MINIO_ROOT_PASSWORD`, and
`JWT_SECRET` (at least 32 UTF-8 bytes / 256 bits for HS256 signing).
`.env` is gitignored; never commit it.
```powershell
Copy-Item .env.example .env
```

### 1. Start infrastructure
Run from the repository root. `--env-file .env` is required because Compose otherwise looks for `.env`
next to the compose file (in `infrastructure/`). PostgreSQL and MinIO are published on `127.0.0.1` only.
```bash
docker compose --env-file .env -f infrastructure/docker-compose.yml up -d
```

### 2. Start backend
The backend reads `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, and `JWT_SECRET` (plus optional `JWT_ISSUER`,
`JWT_AUDIENCE`, `JWT_EXPIRATION_SECONDS`) from real environment variables or, when started
from `backend/`, from the root `.env` file. `DB_PASSWORD` and `JWT_SECRET` have no defaults; startup
fails fast if `JWT_SECRET` is missing or shorter than 32 bytes.

> If another PostgreSQL is already listening on port 5432 on your machine, set `POSTGRES_PORT=5433` and
> `DB_URL=jdbc:postgresql://localhost:5433/lendivo` in `.env` so the Docker container does not clash with it.

macOS / Linux:
```bash
cd backend
./mvnw spring-boot:run
```
Windows PowerShell:
```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

Tests (`contextLoads` requires the PostgreSQL container to be running):
```powershell
.\mvnw.cmd test
```

### 3. Start frontend
Copy `frontend/.env.example` to `frontend/.env` only if you need to override the default backend URL (`VITE_API_BASE_URL=http://localhost:8080`). Never place secrets in `VITE_*` variables.
The backend allows CORS requests from `CORS_ALLOWED_ORIGINS` (default `http://localhost:5173`).
```bash
cd frontend
npm ci
npm run dev
```
Other scripts: `npm run lint`, `npm test`, `npm run build`.

> **Frontend session note:** Access tokens are stored strictly in memory (never in `localStorage` or `sessionStorage`). Refreshing the browser clears the in-memory session and requires signing in again.

Frontend: http://localhost:5173  
Backend health endpoint: http://localhost:8080/api/health  
PostgreSQL: 127.0.0.1:5432  
MinIO API: 127.0.0.1:9000, console: http://127.0.0.1:9001

## Important
This is an initial project scaffold, not the completed Lendivo application. Authentication, business features, payment processing, role permissions and production security must be implemented and tested incrementally. Never commit real credentials or `.env` files.
