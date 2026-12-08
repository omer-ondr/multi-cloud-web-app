output "api_url" {
  value = google_cloud_run_v2_service.api.uri
}

output "api_service_name" {
  value = google_cloud_run_v2_service.api.name
}

output "artifact_repository" {
  description = "Docker repository path for the API image"
  value       = "${var.region}-docker.pkg.dev/${var.project_id}/${google_artifact_registry_repository.images.repository_id}"
}

output "hosting_site_id" {
  value = google_firebase_hosting_site.web.site_id
}

output "hosting_url" {
  value = "https://${google_firebase_hosting_site.web.site_id}.web.app"
}

output "hosting_origins" {
  value = local.hosting_origins
}

# Read by infra/aws through terraform_remote_state.
output "api_service_account_unique_id" {
  description = "Numeric id of the Cloud Run service account; AWS trusts Google tokens with this subject"
  value       = google_service_account.api.unique_id
}

output "callback_hmac_secret" {
  description = "Shared with the Lambda (copied into AWS Secrets Manager by infra/aws)"
  value       = random_password.callback_hmac.result
  sensitive   = true
}
