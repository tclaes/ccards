import { HttpContext } from '@angular/common/http';
import { Service, computed, inject, signal } from '@angular/core';
import { AuthService } from '@ccards/api-client';
import type { AccessTokenResponse, LoginRequest } from '@ccards/api-client';
import {
  Observable,
  catchError,
  defer,
  finalize,
  firstValueFrom,
  map,
  of,
  shareReplay,
  tap,
} from 'rxjs';
import { SKIP_ERROR_NOTIFICATION } from '../http/error.interceptor';
import { NotificationService } from '../notification/notification.service';

const ACCOUNT_SWITCHED_MESSAGE =
  'Someone logged in with another account in this browser, so this tab was logged out. Log in again to continue.';

/** The callers of these calls show their own failures. */
function ownErrors() {
  return { context: new HttpContext().set(SKIP_ERROR_NOTIFICATION, true) };
}

/**
 * Set when a logout could not reach the API: the HttpOnly refresh cookie is then still valid and
 * this browser must not log in from it again. Cleared by the next login. (Not a secret.)
 */
const LOGGED_OUT_KEY = 'ccards.logged-out';

/** Returns whether the marker could be stored. */
function setLoggedOutMarker(value: boolean): boolean {
  try {
    if (value) localStorage.setItem(LOGGED_OUT_KEY, '1');
    else localStorage.removeItem(LOGGED_OUT_KEY);
    return true;
  } catch {
    return false;
  }
}

/** Storage that cannot be read counts as marked: logging in again by hand is the safe default. */
function hasLoggedOutMarker(): boolean {
  try {
    return localStorage.getItem(LOGGED_OUT_KEY) !== null;
  } catch {
    return true;
  }
}

/**
 * The login session of this browser tab. The access token lives in memory only; the
 * refresh token is an HttpOnly cookie that the browser sends to `/api/auth/*` by itself. All tabs
 * share that cookie, so after a login elsewhere it can belong to another account than this tab.
 */
@Service()
export class AuthStore {
  readonly #api = inject(AuthService);
  readonly #notifications = inject(NotificationService);
  readonly #login = signal<AccessTokenResponse | undefined>(undefined);
  #pendingRefresh?: Observable<string>;
  /** Raised by every logout, so a refresh that started before it can tell it is out of date. */
  #session = 0;

  readonly accessToken = computed(() => this.#login()?.accessToken);
  readonly userId = computed(() => this.#login()?.userId);
  readonly isLoggedIn = computed(() => this.#login() !== undefined);

  /** Errors (for example a 401 for wrong credentials) go to the caller. */
  login(credentials: LoginRequest): Observable<void> {
    return this.#api.login(credentials, 'body', false, ownErrors()).pipe(
      tap((response) => {
        setLoggedOutMarker(false);
        this.#login.set(response);
      }),
      map(() => undefined),
    );
  }

  /**
   * Exchanges the refresh cookie for a new access token. A refresh token works once, so calls
   * that arrive while one is on its way share it. A failure ends the session, and so does a token
   * for another account: this tab must not carry on as someone else.
   */
  refresh(): Observable<string> {
    if (this.#pendingRefresh) return this.#pendingRefresh;
    // A logout ends the session: a refresh from before it must neither set nor hand out a token.
    const session = this.#session;
    const isCurrent = () => session === this.#session;
    const userId = this.userId();
    const refresh: Observable<string> = this.#api
      .refreshToken(undefined, 'body', false, ownErrors())
      .pipe(
        tap((response) => {
          if (!isCurrent()) {
            throw new Error('The session ended during the refresh');
          }
          if (userId && response.userId !== userId) {
            this.#notifications.error(ACCOUNT_SWITCHED_MESSAGE);
            throw new Error('The refresh returned another account');
          }
        }),
        tap({
          next: (response) => this.#login.set(response),
          error: () => {
            if (isCurrent()) this.#login.set(undefined);
          },
        }),
        map((response) => response.accessToken),
        finalize(() => {
          if (this.#pendingRefresh === refresh)
            this.#pendingRefresh = undefined;
        }),
        shareReplay({ bufferSize: 1, refCount: false }),
      );
    this.#pendingRefresh = refresh;
    return refresh;
  }

  /** Logs in again from the cookie, if there is a valid one; otherwise the app starts logged out. */
  async restore(): Promise<void> {
    if (hasLoggedOutMarker()) return;
    await firstValueFrom(
      this.refresh().pipe(
        // No cookie, or one that no longer works, simply means nobody is logged in.
        catchError(() => of(undefined)),
      ),
    );
  }

  /**
   * Ends the session here even when the API cannot be reached, so nobody is stuck logged in.
   * A failed call leaves the refresh cookie valid; the marker keeps `restore()` from using it.
   */
  logout(): Observable<void> {
    return defer(() => {
      this.#session++;
      this.#pendingRefresh = undefined;
      return this.#api.logout(undefined, 'body', false, ownErrors()).pipe(
        tap(() => setLoggedOutMarker(false)),
        catchError(() => {
          const marked = setLoggedOutMarker(true);
          this.#notifications.error(
            marked
              ? 'You are logged out here, but the server could not end your session. Log in and out again once you are online.'
              : 'You are logged out here, but the server could not end your session and this browser cannot remember that. Do not leave this device unattended.',
          );
          return of(undefined);
        }),
        tap(() => this.#login.set(undefined)),
        map(() => undefined),
      );
    });
  }
}
