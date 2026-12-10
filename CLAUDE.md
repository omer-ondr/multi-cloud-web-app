# CLAUDE.md: Cloud Gallery (multi-cloud course project)

Solo course project for *Fundamentals of Cloud Computing*. Graded on cloud architecture,
Terraform, CI/CD and a ≤10 min demo video, not on app size. Keep features modest.

## Assignment requirements (all mandatory)
- Multi-cloud: Google Cloud + AWS, each hosts a real component, and they talk to each other.
- Web front end, backend API, database, object storage (private).
- Serverless function triggered by an event, not only HTTP → S3 ObjectCreated → Lambda.
- Secrets: none in code, repo, git history or plain app settings → Google Secret Manager / AWS Secrets Manager.
- Auth: users sign in with Microsoft Entra ID; backend validates the token.
- GA4 on the front end with at least one custom event (`upload_photo`, `create_album`, `login`).
- Terraform for all resources on both clouds, remote state. Anything manual is listed + justified in README.
- GitHub Actions: PR → checks + terraform plan; merge to main → deploy. Cloud access via OIDC only.
- Cost: free tiers / credits only, < USD 30 total; scale-to-zero services; budget alerts; destroy after recording.

## Architecture
- GCP: Firebase Hosting (Angular), Cloud Run (Spring Boot API), Firestore, Secret Manager, Artifact Registry.
- AWS: private S3 bucket, Lambda thumbnailer (Java 21), Secrets Manager, IAM role for Cloud Run.
- Cloud Run → AWS: Google ID token → `sts:AssumeRoleWithWebIdentity` (trust on `accounts.google.com:sub` = SA unique id).
- Lambda → Cloud Run: `POST /internal/thumbnail-ready`, HMAC-SHA256 over `"{timestamp}.{body}"`, headers `X-Timestamp`, `X-Signature`.
- Object keys: `uploads/{oid}/{photoId}.{ext}` (triggers Lambda), `thumbnails/{oid}/{photoId}.jpg`.
- Stack order: `infra/gcp` is applied first; `infra/aws` reads its outputs via `terraform_remote_state` (GCS).
  Names shared across stacks are deterministic (`<prefix>-uploads-<aws account>`, `<prefix>-cloudrun-s3`) — keep them in sync.

## Rules for working in this repo
- Never write secrets, keys, tokens or real tfvars into files or commits. `*.tfvars` is git-ignored.
- Never run `terraform apply` / `destroy` or `gcloud`/`aws` commands that change resources without asking me first.
  `plan`, `validate`, `fmt`, builds and tests are fine.
- Prefer free-tier, scale-to-zero services. Do not add Cloud SQL, NAT gateways, load balancers, VMs, ACR, etc.
- If something must be created by hand, add it to README "Resources created by hand".
- One change per branch + PR so the pipeline (plan on PR, deploy on merge) is visible for the demo.
- Keep README (architecture, cost, deploy steps) up to date with changes.

## Commands
```bash
mvn -f backend/pom.xml verify            # API tests
mvn -f lambda/pom.xml package            # Lambda jar → lambda/target/thumbnailer.jar
(cd frontend && npm ci && npx ng build)  # front end
terraform fmt -recursive infra
terraform -chdir=infra/gcp init -backend-config="bucket=$GCP_STATE_BUCKET" && terraform -chdir=infra/gcp plan
terraform -chdir=infra/aws init -backend-config="bucket=$AWS_STATE_BUCKET" -backend-config="region=$AWS_REGION" && terraform -chdir=infra/aws plan
gh run view --log-failed                 # debug a failed pipeline run
```

## Status of the scaffold
Verified 2026-12-08 (Maven 3.9.16, Temurin JDK 21.0.13, Terraform 1.17.3):
- `mvn clean verify` passes for backend/ (4 tests) and lambda/ (4 tests); dependency versions unchanged.
- All four stacks pass `fmt -check`, `init -backend=false`, `validate`.
  Locked providers: google/google-beta 7.46.2, aws 6.75.0, random 3.9.1 (`.terraform.lock.hcl`, to be committed).
- Angular `ng build` passes.

## Local toolchain (Windows)
- System default Java is 17 (other projects rely on it); do not change it. This project uses JDK 21 at
  `C:\Users\omero\.jdks\jdk-21.0.13.1+2`, set per project via `.vscode/settings.json` (terminals) and
  `.claude/settings.local.json` (`env.JAVA_HOME`). Maven builds with Java 17 fail: "release version 21 not supported".
- Maven and Terraform live in `C:\Users\omero\tools\` and are on the user PATH.
- `gcloud` and `aws` CLI v2 installed with winget. A Claude session started before that install does not have
  them on PATH: reload it from the Machine + User `Path` values first.

## Cloud accounts (identifiers, not secrets)
- GCP project `cloud-gallery-517120` (region europe-west1), billing currency TRY (budget 250 TRY).
- AWS uses the new *projects* model: project `cloud-gallery` = account `684050227291`, Region locked to
  `eu-north-1`. Log in with `aws login --region eu-north-1` (other Regions are refused). 302517304526 is the
  management account: deploy nothing there.

## Remaining TODO
- [x] Verify builds/validate (above) and fix
- [x] Bootstrap both clouds (2026-12-10; local state in `infra/bootstrap/*/terraform.tfstate`, keep it)
- [x] GitHub variables for both clouds + `FIREBASE_SITE_ID=omer-cloud-gallery`
- [x] Entra registration (docs/entra-setup.md) → `ENTRA_TENANT_ID`, `ENTRA_CLIENT_ID` (2026-12-10).
      Tenant issuer verified; the manifest's `requestedAccessTokenVersion: 2` is not verified yet
      (a 401 from the API on first sign-in points there). Demo user lives in the tenant (`demo@…onmicrosoft.com`).
- [x] GA4 property → `GA_MEASUREMENT_ID` (all 13 repository variables are set)
- A merge to main now runs the full deploy.
- [ ] First deploy via PR → merge; check Cloud Run → AWS federation and Lambda callback end to end
- [ ] README: demo video link, cost screenshots
- [ ] Record demo, then run the Destroy workflow
