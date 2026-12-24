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
├── docs/
│   └── adr/                    # Architecture Decision Records (the "why" behind choices)
├── .github/workflows/          # CI/CD pipelines (Milestone 7)
├── docker-compose.yml          # Local PostgreSQL + Redis (Milestone 0)
├── .env.example                # Safe template for environment variables
└── README.md
```

## Quick Start (Milestone 0 — Local Data Layer)

1. Copy `.env.example` to `.env` (never commit `.env` to Git):
   ```powershell
   Copy-Item .env.example .env
   ```
2. Start PostgreSQL and Redis:
   ```powershell
   docker compose up -d db redis
   ```
3. Check health status:
   ```powershell
   docker compose ps
   ```
4. Stop containers (data is preserved in named Docker volumes):
   ```powershell
   docker compose down
   ```

## Learning Roadmap

| Milestone | Focus | Status |
| :-: | :--- | :--- |
| 0 | Foundations, Tooling & Local Docker Infrastructure | In Progress |
| 1 | Backend Core MVP (Spring Boot + PostgreSQL + Flyway) | Pending |
| 2 | Frontend Core MVP (React + TypeScript) | Pending |
| 3 | Auth, RBAC & Audit Logging | Pending |
| 4 | Inventory Ledger, Concurrency Safety & Purchase Orders | Pending |
| 5 | Dashboard, Analytics & Redis Caching | Pending |
| 6 | AI Forecasting & Anomaly Service (Python + FastAPI) | Pending |
| 7 | Dockerization, Automated Testing & GitHub Actions CI | Pending |
| 8 | Terraform, AWS Deployment & Observability | Pending |
