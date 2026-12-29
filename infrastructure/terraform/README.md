# AWS Infrastructure as Code (Terraform)

> **Cost Warning:** Cloud resources cost real money if left running 24/7.
> Always configure `alert_email` + `monthly_budget_usd` (e.g. `$10` in `dev`), and run `terraform destroy` when you finish testing!

## Architecture Summary
- **Single HTTPS entry point (`modules/frontend`):** CloudFront serves the React SPA from a private S3 bucket (OAC) and proxies `/api/*` to the ALB—so `HttpOnly; SameSite=Strict` refresh cookies work natively on one domain with free HTTPS.
- **Origin locking (`modules/alb`):** ALB rejects direct requests missing the secret `X-Origin-Verify` header sent by CloudFront.
- **Network isolation (`modules/vpc` + `modules/security`):** `ALB SG -> Backend SG -> AI SG (:8000) / RDS SG (:5432) / Redis SG (:6379)`. FastAPI, PostgreSQL, and Redis are never publicly reachable.
- **Zero static secrets:** RDS uses `manage_master_user_password = true`; `JWT_SECRET`, `AI_SERVICE_TOKEN`, and Redis auth token are generated in AWS Secrets Manager; GitHub Actions deploys via **OIDC** (`modules/iam`), never long-lived access keys.
- **Production Spring Boot profile (`application-prod.yml`):** Never runs `db/dev-seed`, enables `server.forward-headers-strategy: native`, TLS Redis, graceful shutdown, disables Swagger UI, and emits structured ECS JSON logs for CloudWatch Logs Insights.

## Step-by-Step Usage (`dev` Low-Cost Portfolio Mode)

1. **Bootstrap remote Terraform state (one time per AWS account):**
   ```powershell
   cd infrastructure\terraform\bootstrap
   terraform init
   terraform apply -var="state_bucket_name=chainpulse-tfstate-YOUR_UNIQUE_SUFFIX"
   ```
2. **Create your local config files (gitignored if you copy without `.example`):**
   - Copy `envs/dev/backend.hcl.example` → `envs/dev/backend.hcl` (fill in your bucket name)
   - Copy `envs/dev/dev.tfvars.example` → `envs/dev/dev.tfvars` (fill in `alert_email`)
3. **Preview & apply `dev`:**
   ```powershell
   cd ..\envs\dev
   terraform init -backend-config=backend.hcl
   terraform plan -var-file=dev.tfvars
   terraform apply -var-file=dev.tfvars
   ```
   *(First deploy: push initial images to `ecr_backend_url` and `ecr_ai_url`, or trigger `.github/workflows/deploy.yml` after setting GitHub Environment variables & `AWS_DEPLOY_ROLE_ARN` secret.)*
4. **Bootstrap first admin user (since `prod` never runs `DevUserSeeder`):**
   Run a one-time ECS exec / bastion SQL insert into `users` and `user_roles` with a BCrypt-hashed password (never commit passwords to Git).
5. **Tear down when done testing to stop AWS charges:**
   ```powershell
   terraform destroy -var-file=dev.tfvars
   ```

## Estimated Monthly Cost (Running 24/7)
| Environment | Key Choices | Rough Cost |
| :--- | :--- | :--- |
| **`dev`** | No NAT Gateway, Single-AZ `db.t4g.micro`, optional Redis (`false` default), 1 small Fargate task each | ~$20–$45/mo (lower in Year 1 Free Tier; **$0 after `destroy`**) |
| **`prod`** | Dual-AZ NAT Gateways, Multi-AZ RDS + Redis, 2+ Fargate tasks with auto scaling, Container Insights | ~$150–$220+/mo |

## GitHub Environment Setup (for `.github/workflows/deploy.yml`)
Create GitHub Environments named `dev` (and optionally `prod`) with:
- **Secret:** `AWS_DEPLOY_ROLE_ARN`
- **Variables:** `AWS_REGION`, `ECR_BACKEND_URL`, `ECR_AI_URL`, `ECS_CLUSTER_NAME`, `ECS_BACKEND_SERVICE`, `ECS_AI_SERVICE`, `FRONTEND_BUCKET`, `CLOUDFRONT_DISTRIBUTION_ID`, `APP_URL`
