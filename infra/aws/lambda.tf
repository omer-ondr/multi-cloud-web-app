# Serverless function triggered by an S3 event (not by HTTP).
data "aws_iam_policy_document" "lambda_trust" {
  statement {
    actions = ["sts:AssumeRole"]
    principals {
      type        = "Service"
      identifiers = ["lambda.amazonaws.com"]
    }
  }
}

resource "aws_iam_role" "thumbnailer" {
  name               = "${var.name_prefix}-thumbnailer"
  assume_role_policy = data.aws_iam_policy_document.lambda_trust.json
}

resource "aws_iam_role_policy_attachment" "thumbnailer_logs" {
  role       = aws_iam_role.thumbnailer.name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AWSLambdaBasicExecutionRole"
}

data "aws_iam_policy_document" "thumbnailer" {
  statement {
    sid       = "ReadUploads"
    actions   = ["s3:GetObject"]
    resources = ["${aws_s3_bucket.uploads.arn}/uploads/*"]
  }
  statement {
    sid       = "WriteThumbnails"
    actions   = ["s3:PutObject"]
    resources = ["${aws_s3_bucket.uploads.arn}/thumbnails/*"]
  }
  statement {
    sid       = "ReadCallbackSecret"
    actions   = ["secretsmanager:GetSecretValue"]
    resources = [aws_secretsmanager_secret.callback_hmac.arn]
  }
}

resource "aws_iam_role_policy" "thumbnailer" {
  name   = "thumbnailer"
  role   = aws_iam_role.thumbnailer.id
  policy = data.aws_iam_policy_document.thumbnailer.json
}

resource "aws_cloudwatch_log_group" "thumbnailer" {
  name              = "/aws/lambda/${var.name_prefix}-thumbnailer"
  retention_in_days = 7
}

resource "aws_lambda_function" "thumbnailer" {
  function_name    = "${var.name_prefix}-thumbnailer"
  role             = aws_iam_role.thumbnailer.arn
  runtime          = "java21"
  handler          = "com.cloudgallery.thumbnailer.Handler::handleRequest"
  filename         = var.lambda_jar_path
  source_code_hash = filebase64sha256(var.lambda_jar_path)
  memory_size      = 1024
  timeout          = 60
  architectures    = ["x86_64"]

  environment {
    variables = {
      API_BASE_URL        = local.gcp.api_url
      CALLBACK_SECRET_ARN = aws_secretsmanager_secret.callback_hmac.arn
    }
  }

  depends_on = [
    aws_cloudwatch_log_group.thumbnailer,
    aws_iam_role_policy_attachment.thumbnailer_logs,
  ]
}

resource "aws_lambda_permission" "allow_s3" {
  statement_id   = "AllowS3Invoke"
  action         = "lambda:InvokeFunction"
  function_name  = aws_lambda_function.thumbnailer.function_name
  principal      = "s3.amazonaws.com"
  source_arn     = aws_s3_bucket.uploads.arn
  source_account = local.account_id
}

# Only the uploads/ prefix triggers the function; thumbnails/ does not, so no loop.
resource "aws_s3_bucket_notification" "uploads" {
  bucket = aws_s3_bucket.uploads.id

  lambda_function {
    lambda_function_arn = aws_lambda_function.thumbnailer.arn
    events              = ["s3:ObjectCreated:*"]
    filter_prefix       = "uploads/"
  }

  depends_on = [aws_lambda_permission.allow_s3]
}
