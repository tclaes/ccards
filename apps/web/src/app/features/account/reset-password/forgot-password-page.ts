import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthService } from '@ccards/api-client';
import { ForgotPasswordForm } from './forgot-password-form';
import { FORGOT_STATE, type ForgotState } from './reset-password.model';

/** Asks for a reset link. The confirmation is the same for every address, so it reveals no accounts. */
@Component({
  selector: 'app-forgot-password-page',
  imports: [ForgotPasswordForm, RouterLink],
  template: `
    <h1>Forgot your password?</h1>
    @if (state() === states.sent) {
      <p role="status">
        If an account exists for that address, we sent it a link to choose a new
        password. Check your inbox; the link works for 1 hour.
      </p>
    } @else {
      <p>Enter your e-mail address and we will send you a link to reset it.</p>
      <app-forgot-password-form
        [sending]="state() === states.sending"
        (requested)="request($event)"
      />
    }
    <p><a routerLink="/login">Back to log in</a></p>
  `,
  styleUrl: './forgot-password-page.css',
})
export class ForgotPasswordPage {
  readonly #api = inject(AuthService);

  protected readonly states = FORGOT_STATE;
  protected readonly state = signal<ForgotState>(FORGOT_STATE.idle);

  /** A failed request is shown by the error interceptor; the form stays so the person can retry. */
  protected request(email: string): void {
    this.state.set(FORGOT_STATE.sending);
    this.#api.forgotPassword({ email }).subscribe({
      next: () => this.state.set(FORGOT_STATE.sent),
      error: () => this.state.set(FORGOT_STATE.idle),
    });
  }
}
