import { provideHttpClient, withInterceptors } from '@angular/common/http';
import {
  ApplicationConfig,
  inject,
  provideAppInitializer,
  provideBrowserGlobalErrorListeners,
} from '@angular/core';
import { provideRouter } from '@angular/router';
import { provideApi } from '@ccards/api-client';
import { appRoutes } from './app.routes';
import { authInterceptor } from '@core/auth/auth.interceptor';
import { AuthStore } from '@core/auth/auth.store';
import { errorInterceptor } from '@core/http/error.interceptor';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideRouter(appRoutes),
    // The error interceptor comes first so that it sees the result after a token renewal.
    provideHttpClient(withInterceptors([errorInterceptor, authInterceptor])),
    // Before the first navigation, so the guards know whether a session survived the reload.
    provideAppInitializer(() => inject(AuthStore).restore()),
    // Same-origin: `nx serve web` proxies /api to the backend (proxy.conf.json).
    provideApi(''),
  ],
};
