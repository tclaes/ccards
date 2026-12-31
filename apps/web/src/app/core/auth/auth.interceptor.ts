import {
  HttpErrorResponse,
  HttpInterceptorFn,
  HttpRequest,
} from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, switchMap, throwError } from 'rxjs';
import { AUTH_API_PATH, RETURN_URL_PARAM } from './auth.model';
import { AuthStore } from './auth.store';

function withToken(req: HttpRequest<unknown>, token: string) {
  return req.clone({ setHeaders: { Authorization: `Bearer ${token}` } });
}

/**
 * Sends the access token on API calls. When the API answers 401, the token has probably
 * expired: it is renewed once and the call is repeated. If that fails the session is over.
 * Register it after `errorInterceptor`, so a call that is repeated successfully shows no error.
 */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const isApiCall =
    req.url.startsWith('/api/') && !req.url.startsWith(AUTH_API_PATH);
  const store = inject(AuthStore);
  const token = store.accessToken();
  const userId = store.userId();
  if (!isApiCall || !token) return next(req);

  const router = inject(Router);
  return next(withToken(req, token)).pipe(
    catchError((error: unknown) => {
      if (!(error instanceof HttpErrorResponse) || error.status !== 401) {
        return throwError(() => error);
      }
      // The session ended or changed hands while this call was on its way: it is not for the next one.
      if (store.userId() !== userId) return throwError(() => error);
      // Another call renewed the token while this one was on its way: use that one.
      const current = store.accessToken();
      if (current && current !== token) return next(withToken(req, current));
      return store.refresh().pipe(
        catchError(() => {
          void router.navigate(['/login'], {
            queryParams: { [RETURN_URL_PARAM]: router.url },
          });
          return throwError(() => error);
        }),
        switchMap((renewed) => next(withToken(req, renewed))),
      );
    }),
  );
};
