import { Component, computed, input, signal } from '@angular/core';
import { StateMessage } from '@ui';

/** A barcode image on a white frame with the card number below it. Dumb: plain inputs. */
@Component({
  selector: 'app-checkout-barcode',
  imports: [StateMessage],
  template: `
    @switch (state()) {
      @case ('failed') {
        <app-state-message
          announce="alert"
          message="The barcode could not be shown."
        />
      }
      @case ('shown') {
        <img [src]="src()" [alt]="alt()" (error)="imageFailed.set(true)" />
      }
    }
    <p class="number">{{ number() }}</p>
  `,
  styleUrl: './checkout-barcode.css',
  host: {
    // Pico's light scheme, so the frame stays white (scannable) in dark mode.
    'data-theme': 'light',
  },
})
export class CheckoutBarcode {
  /** The image URL; undefined while it is still loading. */
  readonly src = input.required<string | undefined>();
  /** The image could not be loaded. */
  readonly failed = input(false);
  readonly number = input.required<string>();
  readonly name = input.required<string>();

  protected readonly imageFailed = signal(false);
  protected readonly alt = computed(() => `Barcode of ${this.name()}`);
  protected readonly state = computed(() => {
    if (this.failed() || this.imageFailed()) return 'failed';
    return this.src() ? 'shown' : 'loading';
  });
}
