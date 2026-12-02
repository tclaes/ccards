import { Component, input, output, signal } from '@angular/core';
import { form, required, submit } from '@angular/forms/signals';
import type { LoginRequest } from '@ccards/api-client';
import { requiredText } from '@shared/utils/form/required-text';
import { InputField } from '@ui';

/** The e-mail and password of a person logging in. Dumb: it only reports what was typed. */
@Component({
  selector: 'app-login-form',
  imports: [InputField],
  template: `
    <form novalidate (submit)="submit($event)">
      <app-input-field
        label="E-mail address"
        type="email"
        autocomplete="email"
        [field]="form.email"
      />
      <app-input-field
        label="Password"
        type="password"
        autocomplete="current-password"
        [field]="form.password"
      />
      <button type="submit" [disabled]="submitting()">Log in</button>
    </form>
  `,
})
export class LoginForm {
  /** A login is on its way; blocks a double submit. */
  readonly submitting = input(false);
  readonly submitted = output<LoginRequest>();

  protected readonly form = form(
    signal({ email: '', password: '' }),
    (path) => {
      requiredText(path.email, 'E-mail address');
      required(path.password, { message: 'Password is required' });
    },
  );

  protected submit(event: Event): void {
    event.preventDefault();
    void submit(this.form, {
      action: async () => {
        const { email, password } = this.form().value();
        this.submitted.emit({ email: email.trim(), password });
        return undefined;
      },
      onInvalid: (field) =>
        field().errorSummary()[0]?.fieldTree().focusBoundControl(),
    });
  }
}
