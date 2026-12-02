import { HttpContext } from '@angular/common/http';
import { Service, computed, inject, signal } from '@angular/core';
import { AuthService } from '@ccards/api-client';
import type { LoginRequest } from '@ccards/api-client';
import {
  Observable,
  catchError,
  finalize,
  firstValueFrom,
  map,
  of,
  shareReplay,
  tap,
} from 'rxjs';
import { SKIP_ERROR_NOTIFICATION } from '../http/error.interceptor';

/** The callers of these calls show their own failures. */
function ownErrors() {
  return { context: new HttpContext().set(SKIP_ERROR_NOTIFICATION, true) };
}

/**
 * The login session of this browser tab. The access token lives in memory only; the
 * refresh token is an HttpOnly cookie that the browser sends to `/api/auth/*` by itself.
 */
@Service()
export class AuthStore {
  readonly #api = inject(AuthService);
  readonly #token = signal<string | undefined>(undefined);
  #pendingRefresh?: Observable<string>;

  readonly accessToken = this.#token.asReadonly();
  readonly isLoggedIn = computed(() => this.#token() !== undefined);

  /** Errors (for example a 401 for wrong credentials) go to the caller. */
  login(credentials: LoginRequest): Observable<void> {
    return this.#api.login(credentials, 'body', false, ownErrors()).pipe(
      tap((response) => this.#token.set(response.accessToken)),
      map(() => undefined),
    );
  }

  /**
   * Exchanges the refresh cookie for a new access token. A refresh token works once, so calls
   * that arrive while one is on its way share it. A failure ends the session.
   */
  refresh(): Observable<string> {
    this.#pendingRefresh ??= this.#api
      .refreshToken(undefined, 'body', false, ownErrors())
      .pipe(
        map((response) => response.accessToken),
        tap({
          next: (token) => this.#token.set(token),
          error: () => this.#token.set(undefined),
        }),
        finalize(() => (this.#pendingRefresh = undefined)),
        shareReplay({ bufferSize: 1, refCount: false }),
      );
    return this.#pendingRefresh;
  }

  /** Logs in again from the cookie, if there is a valid one; otherwise the app starts logged out. */
  async restore(): Promise<void> {
    await firstValueFrom(
      this.refresh().pipe(
        // No cookie, or one that no longer works, simply means nobody is logged in.
        catchError(() => of(undefined)),
      ),
    );
  }

  /** Ends the session here even when the API cannot be reached, so nobody is stuck logged in. */
  logout(): Observable<void> {
    return this.#api.logout(undefined, 'body', false, ownErrors()).pipe(
      catchError(() => of(undefined)),
      tap(() => this.#token.set(undefined)),
      map(() => undefined),
    );
  }
}
