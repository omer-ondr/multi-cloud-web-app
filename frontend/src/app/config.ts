import { InjectionToken } from '@angular/core';

/**
 * Runtime configuration, loaded from /config.json before Angular starts.
 * The deploy workflow writes that file from Terraform outputs, so the same
 * build works in every environment. None of these values are secrets.
 */
export interface AppConfig {
  apiBaseUrl: string;
  entraTenantId: string;
  entraClientId: string;
  /** e.g. api://<client-id>/access_as_user */
  apiScope: string;
  /** GA4 measurement id, e.g. G-XXXXXXXXXX (empty disables analytics) */
  gaMeasurementId: string;
}

export const APP_CONFIG = new InjectionToken<AppConfig>('APP_CONFIG');

export async function loadConfig(): Promise<AppConfig> {
  const response = await fetch('/config.json', { cache: 'no-store' });
  if (!response.ok) {
    throw new Error('config.json not found. Copy public/config.example.json to public/config.json for local development.');
  }
  return (await response.json()) as AppConfig;
}
