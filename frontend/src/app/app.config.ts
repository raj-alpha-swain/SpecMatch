import { provideHttpClient, withFetch, withInterceptors } from '@angular/common/http';
import { ApplicationConfig, inject, provideAppInitializer, provideBrowserGlobalErrorListeners } from '@angular/core';
import {
  provideRouter,
  withComponentInputBinding,
  withInMemoryScrolling,
  withViewTransitions,
} from '@angular/router';
import { routes } from './app.routes';
import { authInterceptor } from './core/auth/auth.interceptor';
import { AuthService } from './core/auth/auth.service';
import { errorInterceptor } from './core/http/error.interceptor';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideRouter(
      routes,
      withComponentInputBinding(), // route/query params arrive as component inputs
      withViewTransitions(), // smooth page transitions via the View Transitions API
      withInMemoryScrolling({ scrollPositionRestoration: 'top' }),
    ),
    // Order matters: requests pass auth -> error; responses pass error -> auth.
    provideHttpClient(withFetch(), withInterceptors([authInterceptor, errorInterceptor])),
    // Restore the session from the refresh cookie before the first route is resolved.
    provideAppInitializer(() => inject(AuthService).restoreSession()),
  ],
};
