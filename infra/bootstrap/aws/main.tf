# One-time bootstrap for AWS (run locally, local state).
# Creates the S3 bucket for remote state of infra/aws, the GitHub OIDC
# identity provider + deploy role (no access keys), and a USD 5 budget alert.

terraform {
  required_version = ">= 1.10"
  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = ">= 5.80, < 7.0"
    }
  }
}

provider "aws" {
  region = var.region
}

variable "region" {
  type    = string
  default = "eu-north-1"
}

variable "github_repo" {
  type    = string
  default = "omer-ondr/multi-cloud-web-app"
}

# GitHub issues OIDC tokens for this repository with the *immutable* subject format, which
# carries the owner and repository ids: repo:<owner>@<owner id>/<repo>@<repo id>:<context>.
# A repository deleted and re-created under the same name gets new ids, so it cannot assume the role.
# Look it up with: gh api repos/<owner>/<repo>/actions/oidc/customization/sub  (sub_claim_prefix)
variable "github_oidc_sub_prefix" {
  type        = string
  description = "sub_claim_prefix of the repository's GitHub OIDC tokens"
  default     = "repo:omer-ondr@131186909/multi-cloud-web-app@1488213702"
}

variable "state_bucket_name" {
  type        = string
  description = "Globally unique name for the Terraform state bucket"
}

variable "budget_email" {
  type        = string
  description = "E-mail address that receives budget alerts"
}

variable "budget_amount_usd" {
  type    = string
  default = "5"
}

data "aws_caller_identity" "current" {}

# ---------- Remote state bucket ----------
resource "aws_s3_bucket" "tf_state" {
  bucket = var.state_bucket_name
}

resource "aws_s3_bucket_versioning" "tf_state" {
  bucket = aws_s3_bucket.tf_state.id
  versioning_configuration {
    status = "Enabled"
  }
}

resource "aws_s3_bucket_server_side_encryption_configuration" "tf_state" {
  bucket = aws_s3_bucket.tf_state.id
  rule {
    apply_server_side_encryption_by_default {
      sse_algorithm = "AES256"
    }
  }
}

resource "aws_s3_bucket_public_access_block" "tf_state" {
  bucket                  = aws_s3_bucket.tf_state.id
  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}

# ---------- GitHub Actions -> AWS (OIDC) ----------
resource "aws_iam_openid_connect_provider" "github" {
  url             = "https://token.actions.githubusercontent.com"
  client_id_list  = ["sts.amazonaws.com"]
  thumbprint_list = ["6938fd4d98bab03faadb97b34396831e3780aea1"] # not checked by AWS for GitHub any more, kept for older providers
}

data "aws_iam_policy_document" "github_trust" {
  statement {
    actions = ["sts:AssumeRoleWithWebIdentity"]
    principals {
      type        = "Federated"
      identifiers = [aws_iam_openid_connect_provider.github.arn]
    }
    condition {
      test     = "StringEquals"
      variable = "token.actions.githubusercontent.com:aud"
      values   = ["sts.amazonaws.com"]
    }
    condition {
      test     = "StringLike"
      variable = "token.actions.githubusercontent.com:sub"
      values   = ["${var.github_oidc_sub_prefix}:*"]
    }
  }
}

resource "aws_iam_role" "github_deploy" {
  name               = "github-actions-deploy"
  assume_role_policy = data.aws_iam_policy_document.github_trust.json
}

# Broad managed policies for a course project; see README "What I would improve".
resource "aws_iam_role_policy_attachment" "github_deploy" {
  for_each = toset([
    "arn:aws:iam::aws:policy/AmazonS3FullAccess",
    "arn:aws:iam::aws:policy/AWSLambda_FullAccess",
    "arn:aws:iam::aws:policy/IAMFullAccess",
    "arn:aws:iam::aws:policy/SecretsManagerReadWrite",
    "arn:aws:iam::aws:policy/CloudWatchLogsFullAccess",
  ])
  role       = aws_iam_role.github_deploy.name
  policy_arn = each.value
}

# ---------- Budget alert ----------
resource "aws_budgets_budget" "monthly" {
  name         = "cloud-gallery-monthly"
  budget_type  = "COST"
  limit_amount = var.budget_amount_usd
  limit_unit   = "USD"
  time_unit    = "MONTHLY"

  notification {
    comparison_operator        = "GREATER_THAN"
    threshold                  = 50
    threshold_type             = "PERCENTAGE"
    notification_type          = "ACTUAL"
    subscriber_email_addresses = [var.budget_email]
  }

  notification {
    comparison_operator        = "GREATER_THAN"
    threshold                  = 100
    threshold_type             = "PERCENTAGE"
    notification_type          = "FORECASTED"
    subscriber_email_addresses = [var.budget_email]
  }
}

# ---------- Values to copy into GitHub repository variables ----------
output "AWS_ACCOUNT_ID" {
  value = data.aws_caller_identity.current.account_id
}

output "AWS_REGION" {
  value = var.region
}

output "AWS_DEPLOY_ROLE_ARN" {
  value = aws_iam_role.github_deploy.arn
}

output "AWS_STATE_BUCKET" {
  value = aws_s3_bucket.tf_state.bucket
}
