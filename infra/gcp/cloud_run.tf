# Spring Boot API. Scales to zero; first request after idle has a cold start.
resource "google_cloud_run_v2_service" "api" {
  name                = "${var.name_prefix}-api"
  location            = var.region
  ingress             = "INGRESS_TRAFFIC_ALL"
  deletion_protection = false

  template {
    service_account = google_service_account.api.email

    scaling {
      min_instance_count = 0
      max_instance_count = 2
    }

    containers {
      image = var.api_image

      resources {
        limits = {
          cpu    = "1"
          memory = "1Gi"
        }
        cpu_idle          = true # only billed while handling requests
        startup_cpu_boost = true # faster Spring Boot cold start
      }

      env {
        name  = "GCP_PROJECT_ID"
        value = var.project_id
      }
      env {
        name  = "ENTRA_TENANT_ID"
        value = var.entra_tenant_id
      }
      env {
        name  = "ENTRA_CLIENT_ID"
        value = var.entra_client_id
      }
      env {
        name  = "AWS_REGION"
        value = var.aws_region
      }
      env {
        name  = "UPLOAD_BUCKET"
        value = local.upload_bucket_name
      }
      env {
        name  = "AWS_ROLE_ARN"
        value = local.aws_cloudrun_role_arn
      }
      env {
        name  = "AWS_WEB_IDENTITY_AUDIENCE"
        value = local.web_identity_audience
      }
      env {
        name  = "CORS_ALLOWED_ORIGINS"
        value = join(",", concat(local.hosting_origins, ["http://localhost:4200"]))
      }
      # Secret value is read from Secret Manager at instance start; it never appears in settings.
      env {
        name = "CALLBACK_HMAC_SECRET"
        value_source {
          secret_key_ref {
            secret  = google_secret_manager_secret.callback_hmac.secret_id
            version = "latest"
          }
        }
      }

      startup_probe {
        http_get {
          path = "/actuator/health"
        }
        initial_delay_seconds = 5
        period_seconds        = 5
        failure_threshold     = 24
        timeout_seconds       = 3
      }
    }
  }

  lifecycle {
    # The deploy workflow rolls out new images with `gcloud run deploy`.
    ignore_changes = [
      template[0].containers[0].image,
      client,
      client_version,
    ]
  }

  depends_on = [
    google_project_service.apis,
    google_secret_manager_secret_version.callback_hmac,
    google_secret_manager_secret_iam_member.api_hmac,
  ]
}

# The API is public at the network level; every /api call needs a valid Entra token,
# and /internal needs a valid HMAC signature.
resource "google_cloud_run_v2_service_iam_member" "public" {
  name     = google_cloud_run_v2_service.api.name
  location = google_cloud_run_v2_service.api.location
  role     = "roles/run.invoker"
  member   = "allUsers"
}
