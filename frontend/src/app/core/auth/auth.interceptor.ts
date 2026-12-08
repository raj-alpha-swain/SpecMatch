import { HttpErrorResponse, HttpInterceptorFn, HttpRequest } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, switchMap, throwError } from 'rxjs';
import { SKIP_AUTH } from '../http/http-context';
import { AuthService } from './auth.service';

/**
 * 1. Adds `Authorization: Bearer <access token>` to API calls.
 * 2. On 401 (token expired), refreshes ONCE and replays the original request with the new token.
 * 3. If the refresh itself fails, the session is over: clear state and go to /login.
 */
export const authInterceptor: HttpInterceptorFn = (request, next) => {
  if (request.context.get(SKIP_AUTH)) {
    return next(request);
  }
  const auth = inject(AuthService);
  const token = auth.accessToken();
  if (!token) {
    return next(request);
  }

  return next(withBearer(request, token)).pipe(
    catchError((error: unknown) => {
      if (!(error instanceof HttpErrorResponse) || error.status !== 401) {
        return throwError(() => error);
      }
      return auth.refreshAccessToken().pipe(
        catchError((refreshError: unknown) => {
          auth.expireSession();
          return throwError(() => refreshError);
        }),
        switchMap((freshToken) => next(withBearer(request, freshToken))),
      );
    }),
  );
};

function withBearer(request: HttpRequest<unknown>, token: string): HttpRequest<unknown> {
  return request.clone({ setHeaders: { Authorization: `Bearer ${token}` } });
}
