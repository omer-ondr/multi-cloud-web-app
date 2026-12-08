variable "aws_region" {
  type    = string
  default = "eu-central-1"
}

variable "name_prefix" {
  type    = string
  default = "cloud-gallery"
}

variable "gcp_state_bucket" {
  type        = string
  description = "GCS bucket holding the infra/gcp state (read with terraform_remote_state)"
}

variable "lambda_jar_path" {
  type        = string
  description = "Built Lambda package (mvn -f lambda/pom.xml package)"
  default     = "../../lambda/target/thumbnailer.jar"
}
