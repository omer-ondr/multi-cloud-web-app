terraform {
  required_version = ">= 1.10"

  required_providers {
    google = {
      source  = "hashicorp/google"
      version = ">= 6.0, < 8.0"
    }
    google-beta = {
      source  = "hashicorp/google-beta"
      version = ">= 6.0, < 8.0"
    }
    random = {
      source  = "hashicorp/random"
      version = ">= 3.6"
    }
  }

  # Remote state in the GCS bucket created by infra/bootstrap/gcp.
  # The bucket name is passed at init time: terraform init -backend-config="bucket=..."
  backend "gcs" {
    prefix = "gcp"
  }
}

provider "google" {
  project = var.project_id
  region  = var.region

  # Same labels as the AWS default_tags, so both bills can be filtered by project.
  default_labels = {
    project    = "cloud-gallery"
    managed_by = "terraform"
  }
}

provider "google-beta" {
  project = var.project_id
  region  = var.region

  # Same labels as the AWS default_tags, so both bills can be filtered by project.
  default_labels = {
    project    = "cloud-gallery"
    managed_by = "terraform"
  }
}
