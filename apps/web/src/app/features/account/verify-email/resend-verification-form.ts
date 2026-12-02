import { Component, input, output, signal } from '@angular/core';
import { email, form, submit } from '@angular/forms/signals';
import { requiredText } from '@shared/utils/form/required-text';
import { InputField } from '@ui';

/** Asks for the address to send a new verification link to. Dumb: it only reports the address. */
@Component({
  selector: 'app-resend-verification-form',
  imports: [InputField],
  template: `
    <form novalidate aria-labelledby="resend-heading" (submit)="submit($event)">
      <h2 id="resend-heading">Send a new link</h2>
      <app-input-field
        label="E-mail address"
        type="email"
        autocomplete="email"
        [field]="form.email"
      />
      <button type="submit" [disabled]="sending()">Send a new link</button>
    </form>
  `,
})
export class ResendVerificationForm {
  /** A request is on its way; blocks a double submit. */
  readonly sending = input(false);
  readonly requested = output<string>();

  protected readonly form = form(signal({ email: '' }), (path) => {
    requiredText(path.email, 'E-mail address');
    email(path.email, { message: 'Enter a valid e-mail address' });
  });

  protected submit(event: Event): void {
    event.preventDefault();
    void submit(this.form, {
      action: async () => {
        this.requested.emit(this.form.email().value().trim());
        return undefined;
      },
      onInvalid: (field) =>
        field().errorSummary()[0]?.fieldTree().focusBoundControl(),
    });
  }
}
