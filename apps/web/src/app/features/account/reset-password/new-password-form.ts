import { Component, input, signal } from '@angular/core';
import {
  type TreeValidationResult,
  form,
  required,
  submit,
  validate,
} from '@angular/forms/signals';
import type { FormProblem } from '@shared/utils/form/form-problem.model';
import { passwordError } from '@shared/utils/form/password-rules';
import { InputField } from '@ui';

/**
 * The new password, with the rules the browser can check. Dumb: it knows nothing about HTTP.
 * `reset` is a function rather than an output so the problems the server finds flow back into
 * the submit and show at the field.
 */
@Component({
  selector: 'app-new-password-form',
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
        label="New password"
        type="password"
        autocomplete="new-password"
        [field]="form.password"
      />
      <button type="submit" [disabled]="form().submitting()">
        Change password
      </button>
    </form>
  `,
})
export class NewPasswordForm {
  /** Sets the password and returns what the server found wrong; empty means nothing to show. */
  readonly reset =
    input.required<(password: string) => Promise<readonly FormProblem[]>>();

  protected readonly form = form(signal({ password: '' }), (path) => {
    required(path.password, { message: 'Password is required' });
    validate(path.password, ({ value }) => {
      if (value() === '') return undefined;
      const message = passwordError(value());
      return message ? { kind: 'password', message } : undefined;
    });
  });

  protected submit(event: Event): void {
    event.preventDefault();
    void submit(this.form, {
      action: async () =>
        this.#toErrors(await this.reset()(this.form.password().value())),
      onInvalid: (field) =>
        field().errorSummary()[0]?.fieldTree().focusBoundControl(),
    });
  }

  /** A password problem shows at the field, any other in the form's own area. */
  #toErrors(problems: readonly FormProblem[]): TreeValidationResult {
    return problems.map((problem) => {
      if (problem.field === 'password') {
        return {
          fieldTree: this.form.password,
          kind: 'server',
          message: problem.message,
        };
      }
      const prefix = problem.field ? `${problem.field}: ` : '';
      return { kind: 'server', message: prefix + problem.message };
    });
  }
}
