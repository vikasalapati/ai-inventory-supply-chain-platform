# Local Development Accounts & Role Permissions

> **Security Note (Read First!)**
> Never commit real passwords, API keys, or production credentials into `README.md` or any file tracked by Git.
> For local development (`SPRING_PROFILES_ACTIVE=dev`), all seeded accounts share the password stored in your **gitignored** `.env` file under `DEV_SEED_PASSWORD`.
> Any extra users you create in the **Users & Roles** page are stored strictly as **one-way BCrypt hashes** in PostgreSQL — their plaintext passwords cannot be recovered.

## Seeded Dev Accounts (`dev` profile only)

| Role | Email | Password Location | Access Level |
| :--- | :--- | :--- | :--- |
| **`ADMIN`** | `admin@chainpulse.local` | `DEV_SEED_PASSWORD` in `.env` | Full access: Catalog, Warehouses, Suppliers, Ledger, POs, Sales, Alerts, **Users & Roles**, **Audit Logs** |
| **`PROCUREMENT`** | `procurement@chainpulse.local` | `DEV_SEED_PASSWORD` in `.env` | Create/edit Products & Suppliers, create/submit/cancel Purchase Orders, import historical CSV sales, manage alerts |
| **`WAREHOUSE_MANAGER`** | `warehouse@chainpulse.local` | `DEV_SEED_PASSWORD` in `.env` | Adjust & transfer stock, receive Purchase Orders, record live Sales Orders, manage alerts |
| **`ANALYST`** | `analyst@chainpulse.local` | `DEV_SEED_PASSWORD` in `.env` | Read-only access across dashboards, catalog, stock balances, ledger, POs, sales, and alerts |

## Quick Check: View Your Local Password

Run this inside the project root in PowerShell (reads from your local `.env`, which Git ignores):

```powershell
Select-String -Path .env -Pattern "^DEV_SEED_PASSWORD="
```

## Production Rule

`DevUserSeeder` is annotated with `@Profile("dev")`, so **none** of these accounts are ever created in production (`SPRING_PROFILES_ACTIVE=prod`).
