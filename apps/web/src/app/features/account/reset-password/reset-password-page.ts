import { HttpContext, HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { AuthService } from '@ccards/api-client';
import { AuthStore } from '@core/auth/auth.store';
import type { FormProblem } from '@shared/utils/form/form-problem.model';
import { firstValueFrom } from 'rxjs';
import {
  SKIP_ERROR_NOTIFICATION,
  describeHttpError,
  isValidationProblem,
} from '@core/http/error.interceptor';
import { NotificationService } from '@core/notification/notification.service';
import { NewPasswordForm } from './new-password-form';
import { RESET_VIEW, type ResetView } from './reset-password.model';

/** Opened from the link in the reset e-mail: sets a new password with the link's token. */
@Component({
  selector: 'app-reset-password-page',
  imports: [NewPasswordForm, RouterLink],
  template: `
    <h1>Choose a new password</h1>
    @switch (view()) {
      @case (views.done) {
        <p role="status">
          Your password is changed. You are logged out on every device; log in
          with your new password.
        </p>
        <a routerLink="/login">Go to log in</a>
      }
      @case (views.invalid) {
        <p role="alert">This password reset link is invalid or has expired.</p>
        <a routerLink="/forgot-password">Send a new link</a>
      }
      @default {
        <app-new-password-form [reset]="reset" />
      }
    }
  `,
  styleUrl: './reset-password-page.css',
})
export class ResetPasswordPage {
  readonly #api = inject(AuthService);
  readonly #auth = inject(AuthStore);
  readonly #notifications = inject(NotificationService);
  readonly #token =
    inject(ActivatedRoute).snapshot.queryParamMap.get('token') ?? '';

  protected readonly views = RESET_VIEW;
  readonly #result = signal<ResetView>(RESET_VIEW.form);
  protected readonly view = computed<ResetView>(() =>
    this.#token ? this.#result() : RESET_VIEW.invalid,
  );

  protected readonly reset = (password: string) => this.#persist(password);

  async #persist(password: string): Promise<readonly FormProblem[]> {
    try {
      await firstValueFrom(
        // The page explains a failure itself, so no toast for it.
        this.#api.resetPassword(
          { token: this.#token, password },
          'body',
          false,
          { context: new HttpContext().set(SKIP_ERROR_NOTIFICATION, true) },
        ),
      );
    } catch (error) {
      return this.#problemsFrom(error);
    }
    // The reset revoked this browser's login too; end it here so "Go to log in" is not sent on to the cards.
    if (this.#auth.isLoggedIn()) await firstValueFrom(this.#auth.logout());
    this.#result.set(RESET_VIEW.done);
    return [];
  }

  /** Field errors go to the form; a 400 without them means the token was refused. */
  #problemsFrom(error: unknown): readonly FormProblem[] {
    if (!(error instanceof HttpErrorResponse)) throw error;
    if (error.status === 400 && isValidationProblem(error.error)) {
      return error.error.errors;
    }
    if (error.status === 400) {
      this.#result.set(RESET_VIEW.invalid);
      return [];
    }
    this.#notifications.error(describeHttpError(error));
    return [];
  }
}
