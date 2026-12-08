import { Injectable, inject, signal } from '@angular/core';
import {
  AccountInfo,
  InteractionRequiredAuthError,
  PublicClientApplication,
} from '@azure/msal-browser';
import { APP_CONFIG } from './config';

/** Microsoft Entra ID sign-in (authorization code flow with PKCE, via MSAL). */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly config = inject(APP_CONFIG);
  private readonly msal = new PublicClientApplication({
    auth: {
      clientId: this.config.entraClientId,
      authority: `https://login.microsoftonline.com/${this.config.entraTenantId}`,
      redirectUri: window.location.origin,
      postLogoutRedirectUri: window.location.origin,
    },
    cache: { cacheLocation: 'sessionStorage' },
  });

  readonly account = signal<AccountInfo | null>(null);

  /** Must run once at startup; returns true when the user just came back from the login page. */
  async init(): Promise<boolean> {
    await this.msal.initialize();
    const result = await this.msal.handleRedirectPromise();
    if (result?.account) {
      this.msal.setActiveAccount(result.account);
    }
    const account = this.msal.getActiveAccount() ?? this.msal.getAllAccounts()[0] ?? null;
    if (account) {
      this.msal.setActiveAccount(account);
    }
    this.account.set(account);
    return !!result;
  }

  login(): Promise<void> {
    return this.msal.loginRedirect({ scopes: [this.config.apiScope] });
  }

  logout(): Promise<void> {
    return this.msal.logoutRedirect();
  }

  /** Access token for our API (audience = our app registration). */
  async getAccessToken(): Promise<string> {
    const account = this.account();
    if (!account) {
      throw new Error('Not signed in');
    }
    try {
      const result = await this.msal.acquireTokenSilent({ scopes: [this.config.apiScope], account });
      return result.accessToken;
    } catch (e) {
      if (e instanceof InteractionRequiredAuthError) {
        await this.msal.acquireTokenRedirect({ scopes: [this.config.apiScope] });
      }
      throw e;
    }
  }
}
