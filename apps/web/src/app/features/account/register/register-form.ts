import { Component, input, signal } from '@angular/core';
import {
  type TreeValidationResult,
  email,
  form,
  required,
  submit,
  validate,
} from '@angular/forms/signals';
import type { RegisterRequest } from '@ccards/api-client';
import type { FormProblem } from '@shared/utils/form/form-problem.model';
import { requiredText } from '@shared/utils/form/required-text';
import { InputField } from '@ui';
import { passwordError } from '@shared/utils/form/password-rules';

/**
 * The e-mail and password of a new account, with their validation. Dumb: it knows nothing
 * about HTTP. `register` is a function rather than an output because the problems the server
 * finds have to flow back into the submit to show them at the fields.
 */
@Component({
  selector: 'app-register-form',
  imports: [InputField],
  template: `
    <form novalidate (submit)="submit($event)">
      @if (form().errors().length) {
        <div role="alert">
          @for (error of form().errors(); track $index) {
            <p>{{ error.message }}</p>
          }
        </div>
      }
      <app-input-field
        label="E-mail address"
        type="email"
        autocomplete="email"
        [field]="form.email"
      />
      <app-input-field
        label="Password"
        type="password"
        autocomplete="new-password"
        [field]="form.password"
      />
      <button type="submit" [disabled]="form().submitting()">Register</button>
    </form>
  `,
})
export class RegisterForm {
  /** Registers the person and returns what the server found wrong; empty means nothing to show. */
  readonly register =
    input.required<
      (value: RegisterRequest) => Promise<readonly FormProblem[]>
    >();

  protected readonly form = form(
    signal({ email: '', password: '' }),
    (path) => {
      requiredText(path.email, 'E-mail address');
      email(path.email, { message: 'Enter a valid e-mail address' });
      required(path.password, { message: 'Password is required' });
      validate(path.password, ({ value }) => {
        if (value() === '') return undefined;
        const message = passwordError(value());
        return message ? { kind: 'password', message } : undefined;
      });
    },
  );

  protected submit(event: Event): void {
    event.preventDefault();
    void submit(this.form, {
      action: async () => {
        const { email, password } = this.form().value();
        return this.#toErrors(
          await this.register()({ email: email.trim(), password }),
        );
      },
      onInvalid: (field) =>
        field().errorSummary()[0]?.fieldTree().focusBoundControl(),
    });
  }

  /** A problem for a field shows at that field, any other in the form's own area. */
  #toErrors(problems: readonly FormProblem[]): TreeValidationResult {
    return problems.map((problem) => {
      const fieldTree =
        problem.field === 'email' || problem.field === 'password'
          ? this.form[problem.field]
          : undefined;
      if (fieldTree) {
        return { fieldTree, kind: 'server', message: problem.message };
      }
      const prefix = problem.field ? `${problem.field}: ` : '';
      return { kind: 'server', message: prefix + problem.message };
    });
  }
}
