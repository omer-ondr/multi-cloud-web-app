# Front end: Firebase Hosting (static Angular build, served from Google's CDN).
# The files are uploaded by the deploy workflow with `firebase deploy`.
resource "google_firebase_project" "this" {
  provider   = google-beta
  project    = var.project_id
  depends_on = [google_project_service.apis]
}

resource "google_firebase_web_app" "web" {
  provider        = google-beta
  project         = var.project_id
  display_name    = "Cloud Gallery"
  deletion_policy = "DELETE"
  depends_on      = [google_firebase_project.this]
}

resource "google_firebase_hosting_site" "web" {
  provider   = google-beta
  project    = var.project_id
  site_id    = var.hosting_site_id
  app_id     = google_firebase_web_app.web.app_id
  depends_on = [google_firebase_project.this]
}
