data "aws_caller_identity" "current" {}

# Outputs of the Google Cloud stack (Cloud Run URL, service account id, HMAC secret).
# The defaults let `terraform plan` work before the GCP stack has been applied once.
data "terraform_remote_state" "gcp" {
  backend = "gcs"
  config = {
    bucket = var.gcp_state_bucket
    prefix = "gcp"
  }
  defaults = {
    api_url                       = "https://placeholder.invalid"
    api_service_account_unique_id = "000000000000000000000"
    callback_hmac_secret          = "placeholder"
    hosting_origins               = []
  }
}

locals {
  account_id  = data.aws_caller_identity.current.account_id
  gcp         = data.terraform_remote_state.gcp.outputs
  bucket_name = "${var.name_prefix}-uploads-${local.account_id}" # same formula as infra/gcp
}

# ---------------- Object storage: private S3 bucket ----------------
resource "aws_s3_bucket" "uploads" {
  bucket        = local.bucket_name
  force_destroy = true # lets `terraform destroy` remove it after the demo
}

resource "aws_s3_bucket_public_access_block" "uploads" {
  bucket                  = aws_s3_bucket.uploads.id
  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}

resource "aws_s3_bucket_ownership_controls" "uploads" {
  bucket = aws_s3_bucket.uploads.id
  rule {
    object_ownership = "BucketOwnerEnforced"
  }
}

resource "aws_s3_bucket_server_side_encryption_configuration" "uploads" {
  bucket = aws_s3_bucket.uploads.id
  rule {
    apply_server_side_encryption_by_default {
      sse_algorithm = "AES256"
    }
  }
}

# Browsers upload/download directly with presigned URLs, so the front-end origin needs CORS.
resource "aws_s3_bucket_cors_configuration" "uploads" {
  bucket = aws_s3_bucket.uploads.id
  cors_rule {
    allowed_methods = ["PUT", "GET"]
    allowed_origins = concat(local.gcp.hosting_origins, ["http://localhost:4200"])
    allowed_headers = ["*"]
    max_age_seconds = 3000
  }
}

resource "aws_s3_bucket_lifecycle_configuration" "uploads" {
  bucket = aws_s3_bucket.uploads.id
  rule {
    id     = "abort-incomplete-uploads"
    status = "Enabled"
    filter {}
    abort_incomplete_multipart_upload {
      days_after_initiation = 1
    }
  }
}

# ---------------- Secret: HMAC key for the callback to Cloud Run ----------------
resource "aws_secretsmanager_secret" "callback_hmac" {
  name                    = "${var.name_prefix}/callback-hmac"
  description             = "Signs Lambda -> Cloud Run callbacks (same value as in Google Secret Manager)"
  recovery_window_in_days = 0 # allow destroy/re-create during the course
}

resource "aws_secretsmanager_secret_version" "callback_hmac" {
  secret_id     = aws_secretsmanager_secret.callback_hmac.id
  secret_string = local.gcp.callback_hmac_secret
}
