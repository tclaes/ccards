import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import type { LoginRequest } from '@ccards/api-client';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { DEFAULT_PAGE, RETURN_URL_PARAM } from '@core/auth/auth.model';
import { AuthStore } from '@core/auth/auth.store';
import { describeHttpError } from '@core/http/error.interceptor';
import { NotificationService } from '@core/notification/notification.service';
import { LoginForm } from './login-form';

const REJECTED_MESSAGE =
  'The e-mail address or password is incorrect, or the account is not verified yet.';

/** Only a path inside this app is a safe place to send someone to after logging in. */
function safeReturnUrl(url: string | null): string {
  if (url === null || !url.startsWith('/') || url.startsWith('//')) {
    return DEFAULT_PAGE;
  }
  return url;
}

/** Logs a person in and sends them to the page they came for. */
@Component({
  selector: 'app-login-page',
  imports: [LoginForm, RouterLink],
  template: `
    <h1>Log in</h1>
    @if (rejected()) {
      <p role="alert">
        {{ rejectedMessage }}
        <a routerLink="/verify-email">Send a new verification e-mail</a>
      </p>
    }
    <app-login-form [submitting]="submitting()" (submitted)="logIn($event)" />
    <p><a routerLink="/forgot-password">Forgot your password?</a></p>
    <p>No account yet? <a routerLink="/register">Register</a></p>
  `,
  styleUrl: './login-page.css',
})
export class LoginPage {
  readonly #auth = inject(AuthStore);
  readonly #router = inject(Router);
  readonly #notifications = inject(NotificationService);
  readonly #returnUrl =
    inject(ActivatedRoute).snapshot.queryParamMap.get(RETURN_URL_PARAM);

  protected readonly rejectedMessage = REJECTED_MESSAGE;
  protected readonly submitting = signal(false);
  protected readonly rejected = signal(false);

  protected logIn(credentials: LoginRequest): void {
    this.submitting.set(true);
    this.rejected.set(false);
    this.#auth.login(credentials).subscribe({
      next: () =>
        void this.#router.navigateByUrl(safeReturnUrl(this.#returnUrl)),
      error: (error: unknown) => this.#fail(error),
    });
  }

  /** A 401 is explained here; anything else is a failure of the call itself. */
  #fail(error: unknown): void {
    this.submitting.set(false);
    if (!(error instanceof HttpErrorResponse)) throw error;
    if (error.status === 401) {
      this.rejected.set(true);
      return;
    }
    this.#notifications.error(describeHttpError(error));
  }
}
