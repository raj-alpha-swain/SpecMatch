import { HttpContext, HttpContextToken } from '@angular/common/http';

/** Request is an auth call (login/refresh/...): never attach a Bearer token, never retry on 401. */
export const SKIP_AUTH = new HttpContextToken<boolean>(() => false);

/** Caller shows its own error UI (inline form error, silent badge), so no global toast. */
export const SKIP_ERROR_TOAST = new HttpContextToken<boolean>(() => false);

export function quietRequest(): { context: HttpContext } {
  return { context: new HttpContext().set(SKIP_ERROR_TOAST, true) };
}
