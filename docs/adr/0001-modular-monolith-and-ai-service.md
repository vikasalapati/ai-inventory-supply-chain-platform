# ADR 0001: Modular Monolith Core + Dedicated AI Service

- **Status:** Accepted
- **Date:** 2026-12-24

## Context

We are building a production-oriented **AI-Powered Cloud Inventory & Supply Chain Management Platform** while learning full-stack, cloud, and DevOps engineering from first principles.

A common industry trap is starting with 8–10 microservices on day one (`auth-service`, `product-service`, `order-service`, `warehouse-service`, etc.). For a beginner or small team, premature microservices introduce distributed transactions, network failure modes, complex local setups, duplicated boilerplate, and slow debugging — without solving any real scaling problem yet.

At the same time, our core business logic belongs in **Java Spring Boot**, while our forecasting/ML stack (`pandas`, `scikit-learn`, `statsmodels`) belongs in **Python + FastAPI**.

## Decision

1. **Spring Boot Modular Monolith:** Keep all transactional business domains (`auth`, `catalog`, `warehouse`, `inventory`, `procurement`, `sales`, `forecasting`, `reporting`) inside one Spring Boot application organized into strict package boundaries.
2. **One Dedicated Python FastAPI AI Service:** Isolate time-series forecasting and anomaly detection in a separate stateless FastAPI service called internally by Spring Boot over HTTP (with strict timeouts and graceful fallback).
3. **Single Source of Truth:** PostgreSQL owns all persistent business data; Redis is strictly a disposable cache and rate-limit layer.
4. **Domain Defaults:** Model a **single-organization, multi-warehouse retail / e-commerce** business first; use **Maven** for Java builds and **Tailwind CSS + shadcn/ui** for the frontend.

## Consequences

**Positive:**
- Atomic ACID transactions across stock movements, balances, purchase orders, and audit logs (no distributed sagas needed!).
- Fast local debugging and simple CI/CD while still teaching real polyglot service-to-service communication.
- Clean module boundaries mean any module can be extracted into a microservice later if real traffic ever demands it.

**Trade-offs:**
- Requires discipline not to let Spring Boot modules reach blindly into each other's repositories (prefer calling another module's `Service` interface).
- Spring Boot deployments redeploy all business modules together — totally acceptable at our scale.
