import { Injectable, inject } from '@angular/core';
import { APP_CONFIG } from './config';

declare global {
  interface Window {
    dataLayer: unknown[];
    gtag?: (...args: unknown[]) => void;
  }
}

/**
 * Google Analytics 4. The gtag.js snippet is injected at runtime so the
 * measurement id can come from config.json instead of being hard-coded.
 */
@Injectable({ providedIn: 'root' })
export class AnalyticsService {
  private readonly measurementId = inject(APP_CONFIG).gaMeasurementId;

  init(): void {
    if (!this.measurementId || window.gtag) {
      return;
    }
    const script = document.createElement('script');
    script.async = true;
    script.src = `https://www.googletagmanager.com/gtag/js?id=${this.measurementId}`;
    document.head.appendChild(script);

    window.dataLayer = window.dataLayer || [];
    window.gtag = function gtag() {
      // gtag expects the real `arguments` object.
      // eslint-disable-next-line prefer-rest-params
      window.dataLayer.push(arguments);
    };
    window.gtag('js', new Date());
    window.gtag('config', this.measurementId);
  }

  /** Custom events, visible in GA4 > Reports > Realtime. */
  event(name: string, params: Record<string, unknown> = {}): void {
    window.gtag?.('event', name, params);
  }
}
