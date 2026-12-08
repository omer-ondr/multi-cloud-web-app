terraform {
  required_version = ">= 1.10"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = ">= 5.80, < 7.0"
    }
  }

  # Remote state in the S3 bucket created by infra/bootstrap/aws.
  # bucket and region are passed at init time with -backend-config.
  backend "s3" {
    key          = "aws/terraform.tfstate"
    encrypt      = true
    use_lockfile = true # S3-native locking, no DynamoDB table needed
  }
}

provider "aws" {
  region = var.aws_region

  default_tags {
    tags = {
      project    = "cloud-gallery"
      managed_by = "terraform"
    }
  }
}
