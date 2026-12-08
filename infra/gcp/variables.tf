variable "project_id" {
  type        = string
  description = "GCP project id"
}

variable "region" {
  type    = string
  default = "europe-west1"
}

variable "name_prefix" {
  type    = string
  default = "cloud-gallery"
}

variable "hosting_site_id" {
  type        = string
  description = "Firebase Hosting site id (globally unique, 6-30 chars, becomes <id>.web.app)"
}

variable "api_image" {
  type        = string
  description = "Initial container image. The deploy workflow replaces it with the real image; Terraform ignores later changes."
  default     = "us-docker.pkg.dev/cloudrun/container/hello"
}

# ----- Values that describe the AWS side (names are deterministic, so no cross-stack cycle) -----
variable "aws_account_id" {
  type = string
}

variable "aws_region" {
  type    = string
  default = "eu-central-1"
}

# ----- Microsoft Entra ID (not secrets) -----
variable "entra_tenant_id" {
  type = string
}

variable "entra_client_id" {
  type = string
}
