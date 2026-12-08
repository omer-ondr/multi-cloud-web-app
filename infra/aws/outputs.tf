output "upload_bucket" {
  value = aws_s3_bucket.uploads.bucket
}

output "lambda_function" {
  value = aws_lambda_function.thumbnailer.function_name
}

output "cloudrun_role_arn" {
  value = aws_iam_role.cloudrun.arn
}

output "callback_secret_arn" {
  value = aws_secretsmanager_secret.callback_hmac.arn
}
