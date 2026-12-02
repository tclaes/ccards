import { HttpContext, HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, resource, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { AuthService } from '@ccards/api-client';
import { LoadingIndicator, StateMessage } from '@ui';
import { firstValueFrom, map } from 'rxjs';
import { SKIP_ERROR_NOTIFICATION } from '../../../core/http/error.interceptor';
import { ResendVerificationForm } from './resend-verification-form';
import {
  RESEND_STATE,
  type ResendState,
  VERIFY_VIEW,
  type VerifyView,
} from './verify-email.model';

/**
 * Opened from the link in the verification e-mail: confirms the token once and shows the result.
 * An unusable link offers a form to send a new one.
 */
@Component({
  selector: 'app-verify-email-page',
  imports: [LoadingIndicator, ResendVerificationForm, RouterLink, StateMessage],
  template: `
    <h1>Verify your e-mail address</h1>
    @switch (view()) {
      @case (views.verifying) {
        <app-loading-indicator message="Verifying your e-mail address…" />
      }
      @case (views.verified) {
        <p role="status">
          Your e-mail address is verified and your account is active.
        </p>
        <a routerLink="/cards">Go to my cards</a>
      }
      @case (views.failed) {
        <app-state-message
          announce="alert"
          message="We could not verify your e-mail address right now."
          actionLabel="Try again"
          (action)="verification.reload()"
        />
      }
      @default {
        <p role="alert">This verification link is invalid or has expired.</p>
        @if (resend() === resendStates.sent) {
          <p role="status">
            If an account at that address is waiting for verification, we sent
            it a new link. Check your inbox.
          </p>
        } @else {
          <app-resend-verification-form
            [sending]="resend() === resendStates.sending"
            (requested)="sendNewLink($event)"
          />
        }
      }
    }
  `,
  styleUrl: './verify-email-page.css',
})
export class VerifyEmailPage {
  private readonly api = inject(AuthService);

  protected readonly views = VERIFY_VIEW;
  protected readonly resendStates = RESEND_STATE;

  /** An empty token counts as none: there is nothing to verify. */
  private readonly token = toSignal(
    inject(ActivatedRoute).queryParamMap.pipe(
      map((params) => params.get('token') || undefined),
    ),
  );

  /** Runs once per token; without a token the resource stays idle and calls nothing. */
  protected readonly verification = resource({
    params: () => this.token(),
    loader: ({ params }) =>
      firstValueFrom(
        // The page explains a failure itself, so no toast for it.
        this.api.verifyEmail({ token: params }, 'body', false, {
          context: new HttpContext().set(SKIP_ERROR_NOTIFICATION, true),
        }),
      ),
  });

  protected readonly view = computed<VerifyView>(() => {
    if (!this.token()) return VERIFY_VIEW.invalid;
    if (this.verification.isLoading()) return VERIFY_VIEW.verifying;
    const error = this.verification.error();
    if (!error) return VERIFY_VIEW.verified;
    return status(error) === 400 ? VERIFY_VIEW.invalid : VERIFY_VIEW.failed;
  });

  protected readonly resend = signal<ResendState>(RESEND_STATE.idle);

  /** A failed request is shown by the error interceptor; the form stays so the person can retry. */
  protected sendNewLink(email: string): void {
    this.resend.set(RESEND_STATE.sending);
    this.api.resendVerification({ email }).subscribe({
      next: () => this.resend.set(RESEND_STATE.sent),
      error: () => this.resend.set(RESEND_STATE.idle),
    });
  }
}

/** Depending on how the resource wraps a failure, the HTTP error is the error or its cause. */
function status(error: Error): number | undefined {
  const http = error instanceof HttpErrorResponse ? error : error.cause;
  return http instanceof HttpErrorResponse ? http.status : undefined;
}
