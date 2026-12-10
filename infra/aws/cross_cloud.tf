# Google Cloud -> AWS without access keys.
# Cloud Run gets a Google-signed ID token for its service account and calls
# sts:AssumeRoleWithWebIdentity. AWS trusts accounts.google.com, but only for
# tokens whose subject is our Cloud Run service account.
data "aws_iam_policy_document" "cloudrun_trust" {
  statement {
    actions = ["sts:AssumeRoleWithWebIdentity"]
    principals {
      type        = "Federated"
      identifiers = ["accounts.google.com"]
    }
    condition {
      test     = "StringEquals"
      variable = "accounts.google.com:sub"
      values   = [local.gcp.api_service_account_unique_id]
    }
  }
}

resource "aws_iam_role" "cloudrun" {
  name                 = "${var.name_prefix}-cloudrun-s3" # same name as in infra/gcp locals
  assume_role_policy   = data.aws_iam_policy_document.cloudrun_trust.json
  max_session_duration = 3600
}

# Only what the API needs: presigned upload of originals, presigned reads, and deleting a photo
# (its original and its thumbnail) when the user removes it.
data "aws_iam_policy_document" "cloudrun" {
  statement {
    actions   = ["s3:PutObject"]
    resources = ["${aws_s3_bucket.uploads.arn}/uploads/*"]
  }
  statement {
    actions = ["s3:GetObject"]
    resources = [
      "${aws_s3_bucket.uploads.arn}/uploads/*",
      "${aws_s3_bucket.uploads.arn}/thumbnails/*",
    ]
  }
  statement {
    actions = ["s3:DeleteObject"]
    resources = [
      "${aws_s3_bucket.uploads.arn}/uploads/*",
      "${aws_s3_bucket.uploads.arn}/thumbnails/*",
    ]
  }
}

resource "aws_iam_role_policy" "cloudrun" {
  name   = "presign-uploads"
  role   = aws_iam_role.cloudrun.id
  policy = data.aws_iam_policy_document.cloudrun.json
}
