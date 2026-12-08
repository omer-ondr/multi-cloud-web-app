# Microsoft Entra ID setup (manual, one time)

Users sign in with Microsoft Entra ID. The app registration lives in an Entra
tenant, not in Google Cloud or AWS, so it is created by hand and listed in the
README under "Resources created by hand".

You need a tenant where you are allowed to create app registrations. A university
tenant usually does not allow this. Use the "Default Directory" that is created
for your own Microsoft account when you sign up for Azure (for example Azure for
Students). No Azure subscription resources are used; Entra ID Free is enough.

## Steps

1. Open <https://entra.microsoft.com> → **Identity → Applications → App registrations → New registration**.
   - Name: `Cloud Gallery`
   - Supported account types: **Accounts in this organizational directory only (single tenant)**
   - Redirect URI: platform **Single-page application (SPA)**, value `http://localhost:4200`
2. In the new registration → **Authentication** → under *Single-page application* add:
   - `https://<FIREBASE_SITE_ID>.web.app`
   - `https://<FIREBASE_SITE_ID>.firebaseapp.com`
3. **Expose an API**
   - Application ID URI: accept the default `api://<client-id>`
   - **Add a scope**: name `access_as_user`, who can consent: *Admins and users*, fill in the display texts.
4. **API permissions** → *Add a permission* → *My APIs* → `Cloud Gallery` → delegated `access_as_user` →
   **Grant admin consent**.
5. **Manifest**: set the access token version to 2 so the API receives v2.0 tokens
   (issuer `https://login.microsoftonline.com/<tenant-id>/v2.0`, audience = client id):
   - in the new manifest editor: `"api": { "requestedAccessTokenVersion": 2 }`
   - (older editor: `"accessTokenAcceptedVersion": 2`)
6. Copy **Directory (tenant) ID** and **Application (client) ID** to the GitHub repository variables
   `ENTRA_TENANT_ID` and `ENTRA_CLIENT_ID`.
7. Optional for the demo: **Users → New user** to create a test user in the tenant.

No client secret is created: the front end is a public SPA client using the
authorization code flow with PKCE, and the API only validates tokens
(signature from the tenant's JWKS, issuer, audience, expiry).
