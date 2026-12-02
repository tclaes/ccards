import { HttpContext, HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthService } from '@ccards/api-client';
import type { RegisterRequest } from '@ccards/api-client';
import type { FormProblem } from '@shared/utils/form/form-problem.model';
import { firstValueFrom } from 'rxjs';
import {
  SKIP_ERROR_NOTIFICATION,
  describeHttpError,
  isValidationProblem,
} from '@core/http/error.interceptor';
import { NotificationService } from '@core/notification/notification.service';
import { RegisterForm } from './register-form';

const EMAIL_TAKEN_MESSAGE =
  'An account with this e-mail address already exists';

/** Creates an account; the verification link in the e-mail it triggers finishes the sign-up. */
@Component({
  selector: 'app-register-page',
  imports: [RegisterForm, RouterLink],
  template: `
    <h1>Create an account</h1>
    @if (registeredEmail(); as address) {
      <p role="status">
        We sent a verification link to {{ address }}. Open it to activate your
        account, then log in.
      </p>
      <a routerLink="/login">Go to log in</a>
    } @else {
      <app-register-form [register]="register" />
      <p>Already have an account? <a routerLink="/login">Log in</a></p>
    }
  `,
  styleUrl: './register-page.css',
})
export class RegisterPage {
  readonly #api = inject(AuthService);
  readonly #notifications = inject(NotificationService);

  protected readonly registeredEmail = signal<string | undefined>(undefined);

  protected readonly register = (value: RegisterRequest) =>
    this.#persist(value);

  async #persist(value: RegisterRequest): Promise<readonly FormProblem[]> {
    try {
      await firstValueFrom(
        this.#api.registerUser(value, 'body', false, {
          context: new HttpContext().set(SKIP_ERROR_NOTIFICATION, true),
        }),
      );
    } catch (error) {
      return this.#problemsFrom(error);
    }
    this.registeredEmail.set(value.email);
    return [];
  }

  /** What the form should show for a failed registration; other failures are notified. */
  #problemsFrom(error: unknown): readonly FormProblem[] {
    if (!(error instanceof HttpErrorResponse)) throw error;
    if (error.status === 409) {
      return [{ field: 'email', message: EMAIL_TAKEN_MESSAGE }];
    }
    if (error.status === 400 && isValidationProblem(error.error)) {
      return error.error.errors;
    }
    this.#notifications.error(describeHttpError(error));
    return [];
  }
}
