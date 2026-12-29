# AI-Powered Cloud Inventory & Supply Chain Management Platform

A production-oriented, learning-focused full-stack platform for **multi-warehouse retail / e-commerce** inventory tracking, supplier procurement, immutable stock movement auditing, and AI-powered demand forecasting.

## Architecture Overview

- **Core Backend (`backend/`)**: Java 21 + Spring Boot (Maven) — **Modular Monolith** (single source of truth, RBAC, transactions, ledger)
- **AI Service (`ai-service/`)**: Python 3.12 + FastAPI — dedicated **stateless** demand forecasting & anomaly detection service
- **Frontend (`frontend/`)**: React + TypeScript + Vite (Tailwind CSS + shadcn/ui)
- **Database**: PostgreSQL 16 (source of truth, managed via Flyway migrations)
- **Cache**: Redis 7 (cache-aside read acceleration & rate limiting)
- **Infrastructure (`infrastructure/`)**: Docker, GitHub Actions, Terraform, AWS

## Repository Structure

```text
.
├── frontend/                   # React + TypeScript SPA (Milestone 2)
├── backend/                    # Java 21 + Spring Boot Modular Monolith (Milestone 1)
├── ai-service/                 # Python 3.12 + FastAPI AI Service (Milestone 6)
├── infrastructure/
│   ├── docker/                 # Shared Docker helper configs
│   └── terraform/              # AWS Infrastructure as Code (Milestone 8)
├── tests/
│   └── load/                   # k6 smoke & latency test (Milestone 8)
├── docs/
│   └── adr/                    # Architecture Decision Records (the "why" behind choices)
├── .github/workflows/          # CI/CD pipelines (Milestone 7)
├── docker-compose.yml          # Local PostgreSQL + Redis (Milestone 0)
├── .env.example                # Safe template for environment variables
└── README.md
```

## Quick Start

### Option A — Full-Stack Docker (All 5 Containers, One Command!)
```powershell
Copy-Item .env.example .env   # Fill in local passwords/secrets once (never commit .env!)
docker compose --profile full up -d --build
```
- **App (Nginx + React SPA + `/api` proxy):** `http://localhost:3000`
- **Swagger UI:** `http://localhost:8080/swagger-ui.html`
- **AI Service Health:** `http://localhost:8000/internal/v1/health`

### Option B — Hybrid Local Dev (Fast Hot Reload)
```powershell
docker compose up -d          # Starts db, redis, ai-service
# Terminal 1: cd backend && .\mvnw.cmd spring-boot:run
# Terminal 2: cd frontend && npm run dev   (http://localhost:5173)
```

Stop containers (data stays safe in named volumes):
```powershell
docker compose --profile full down
```

## Automated Tests

- **Backend (unit + Testcontainers Postgres concurrency):** `cd backend && .\mvnw.cmd test`
- **Frontend (Typecheck + Vitest + Build):** `cd frontend && npm run typecheck && npm test && npm run build`
- **AI Service (pytest):** `docker exec inv-ai-service pytest -v`

## Learning Roadmap

| Milestone | Focus | Status |
| :-: | :--- | :--- |
| 0 | Foundations, Tooling & Local Docker Infrastructure | Done |
| 1 | Backend Core MVP (Spring Boot + PostgreSQL + Flyway) | Done |
| 2 | Frontend Core MVP (React + TypeScript) | Done |
| 3 | Auth, RBAC & Audit Logging | Done |
| 4 | Inventory Ledger, Concurrency Safety & Purchase Orders | Done |
| 5 | Dashboard, Analytics & Redis Caching | Done |
| 6 | AI Forecasting & Anomaly Service (Python + FastAPI) | Done |
| 7 | Dockerization, Automated Testing & GitHub Actions CI | Done |
| 8 | Terraform, AWS Deployment & Observability | Done (ready for AWS apply) |
