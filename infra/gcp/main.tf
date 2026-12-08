locals {
  # Must match the names used in infra/aws (see locals there).
  upload_bucket_name    = "${var.name_prefix}-uploads-${var.aws_account_id}"
  aws_cloudrun_role_arn = "arn:aws:iam::${var.aws_account_id}:role/${var.name_prefix}-cloudrun-s3"
  web_identity_audience = "${var.name_prefix}-aws"

  hosting_origins = [
    "https://${var.hosting_site_id}.web.app",
    "https://${var.hosting_site_id}.firebaseapp.com",
  ]
}

resource "google_project_service" "apis" {
  for_each = toset([
    "run.googleapis.com",
    "artifactregistry.googleapis.com",
    "secretmanager.googleapis.com",
    "firestore.googleapis.com",
    "firebase.googleapis.com",
    "firebasehosting.googleapis.com",
    "iam.googleapis.com",
  ])
  service            = each.value
  disable_on_destroy = false
}

# ---------------- Container registry (images for Cloud Run) ----------------
resource "google_artifact_registry_repository" "images" {
  location      = var.region
  repository_id = var.name_prefix
  format        = "DOCKER"
  description   = "API images"

  # Stay inside the free storage allowance: keep only the latest images.
  cleanup_policy_dry_run = false
  cleanup_policies {
    id     = "keep-latest-3"
    action = "KEEP"
    most_recent_versions {
      keep_count = 3
    }
  }
  cleanup_policies {
    id     = "delete-older"
    action = "DELETE"
    condition {
      tag_state  = "ANY"
      older_than = "86400s"
    }
  }

  depends_on = [google_project_service.apis]
}

# ---------------- Database: Firestore (Native mode, free quota) ----------------
resource "google_firestore_database" "default" {
  name                    = "(default)"
  location_id             = var.region
  type                    = "FIRESTORE_NATIVE"
  deletion_policy         = "DELETE"
  delete_protection_state = "DELETE_PROTECTION_DISABLED"

  depends_on = [google_project_service.apis]
}

# ---------------- Secret: HMAC key shared with the AWS Lambda ----------------
resource "random_password" "callback_hmac" {
  length  = 48
  special = false
}

resource "google_secret_manager_secret" "callback_hmac" {
  secret_id = "${var.name_prefix}-callback-hmac"
  replication {
    auto {}
  }
  depends_on = [google_project_service.apis]
}

resource "google_secret_manager_secret_version" "callback_hmac" {
  secret      = google_secret_manager_secret.callback_hmac.id
  secret_data = random_password.callback_hmac.result
}

# ---------------- Runtime identity of the API ----------------
resource "google_service_account" "api" {
  account_id   = "${var.name_prefix}-api"
  display_name = "Cloud Gallery API (Cloud Run runtime)"
}

resource "google_project_iam_member" "api_firestore" {
  project = var.project_id
  role    = "roles/datastore.user"
  member  = "serviceAccount:${google_service_account.api.email}"
}

resource "google_secret_manager_secret_iam_member" "api_hmac" {
  secret_id = google_secret_manager_secret.callback_hmac.id
  role      = "roles/secretmanager.secretAccessor"
  member    = "serviceAccount:${google_service_account.api.email}"
}
