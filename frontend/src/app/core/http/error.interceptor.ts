import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, throwError } from 'rxjs';
import { ToastService } from '../../shared/toast/toast.service';
import { SKIP_ERROR_TOAST } from './http-context';
import { readApiError } from './problem';

/**
 * Last line of error UX: any failed request that nobody handles locally becomes a toast.
 * 401s are left to the auth interceptor (it refreshes or ends the session).
 */
export const errorInterceptor: HttpInterceptorFn = (request, next) => {
  const toast = inject(ToastService);
  return next(request).pipe(
    catchError((error: unknown) => {
      const handledElsewhere =
        request.context.get(SKIP_ERROR_TOAST) || (error instanceof HttpErrorResponse && error.status === 401);
      if (!handledElsewhere) {
        toast.error(readApiError(error).message);
      }
      return throwError(() => error);
    }),
  );
};
