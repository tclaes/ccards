import { HttpContext, HttpErrorResponse } from '@angular/common/http';
import {
  Component,
  computed,
  inject,
  linkedSignal,
  resource,
  signal,
} from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router } from '@angular/router';
import { CardsService } from '@ccards/api-client';
import type { Card } from '@ccards/api-client';
import { ConfirmDialog, LoadingIndicator, NotFound } from '@ui';
import { firstValueFrom, map } from 'rxjs';
import {
  SKIP_ERROR_NOTIFICATION,
  describeHttpError,
  isValidationProblem,
} from '@core/http/error.interceptor';
import { NotificationService } from '@core/notification/notification.service';
import type { FormProblem } from '@shared/utils/form/form-problem.model';
import { BarcodeScanner } from '../card-scan/barcode-scanner';
import type { ScannedBarcode } from '../card-scan/card-scan.model';
import { CardForm } from './card-form';
import {
  type CardFormValue,
  EMPTY_CARD_FORM,
  toCardInput,
  toCardPatch,
  toFormValue,
} from './card-form.model';
import { CardLoadError } from './card-load-error';

/** This page shows its own errors, so the interceptor must not also raise a notification. */
function ownErrors() {
  return { context: new HttpContext().set(SKIP_ERROR_NOTIFICATION, true) };
}

const CONFLICT_MESSAGE =
  'This card was changed elsewhere. Reload it to see the latest version, then try again.';

/** Adds a card (`/cards/new`) or edits one (`/cards/:id/edit`). */
@Component({
  selector: 'app-card-form-page',
  imports: [
    BarcodeScanner,
    CardForm,
    CardLoadError,
    ConfirmDialog,
    LoadingIndicator,
    NotFound,
  ],
  template: `
    <h1>{{ id() ? 'Edit card' : 'Add card' }}</h1>
    @switch (view()) {
      @case ('not-found') {
        <app-not-found
          message="This card does not exist (anymore)."
          linkLabel="Back to cards"
          linkTo="/cards"
        />
      }
      @case ('error') {
        <app-card-load-error (retry)="card.reload()" />
      }
      @case ('loading') {
        <app-loading-indicator message="Loading card…" />
      }
      @case ('form') {
        <app-card-form
          [value]="formValue()"
          [editing]="!!id()"
          [scanned]="scanned()"
          [save]="save"
          (scanRequested)="scanning.set(true)"
          (deleteRequested)="confirmingDelete.set(true)"
          (reloadRequested)="card.reload()"
        />
        @if (scanning()) {
          <app-barcode-scanner (closed)="onScannerClosed($event)" />
        }
        @if (card.value(); as saved) {
          <app-confirm-dialog
            [open]="confirmingDelete()"
            [title]="'Delete ' + saved.name + '?'"
            message="This cannot be undone."
            confirmLabel="Delete"
            (confirmed)="remove(saved.id)"
            (cancelled)="confirmingDelete.set(false)"
          />
        }
      }
    }
  `,
  styleUrl: './card-form-page.css',
})
export class CardFormPage {
  private readonly api = inject(CardsService);
  private readonly router = inject(Router);
  private readonly notifications = inject(NotificationService);

  /**
   * The `:id` path parameter; absent on `/cards/new`. Read from the route, not bound
   * as an input, because input binding would also accept `?id=` from the query string.
   */
  private readonly id = toSignal(
    inject(ActivatedRoute).paramMap.pipe(map((p) => p.get('id') ?? undefined)),
  );

  protected readonly confirmingDelete = signal(false);
  /** Off again for another card, so going back in the history does not reopen the camera. */
  protected readonly scanning = linkedSignal({
    source: this.id,
    computation: () => false,
  });
  protected readonly scanned = signal<ScannedBarcode | undefined>(undefined);

  protected readonly card = resource({
    params: () => this.id(),
    loader: ({ params }) =>
      firstValueFrom(this.api.getCard(params, 'body', false, ownErrors())),
  });

  protected readonly view = computed(() => {
    if (this.isNotFound()) return 'not-found';
    if (this.card.error()) return 'error';
    // Also while reloading, so nothing typed now is replaced when the reload ends.
    if (this.id() && this.card.isLoading()) return 'loading';
    return 'form';
  });

  protected readonly formValue = computed<CardFormValue>(() =>
    // `value()` throws while the resource is in its error state.
    this.card.hasValue() ? toFormValue(this.card.value()) : EMPTY_CARD_FORM,
  );

  protected readonly save = (value: CardFormValue) => this.persist(value);

  private isNotFound(): boolean {
    const error = this.card.error();
    // Depending on how the resource wraps a failure, the HTTP error is the error or its cause.
    const http = error instanceof HttpErrorResponse ? error : error?.cause;
    return http instanceof HttpErrorResponse && http.status === 404;
  }

  protected onScannerClosed(barcode: ScannedBarcode | undefined): void {
    this.scanning.set(false);
    // Cancelled: keep the form as it is.
    if (!barcode) return;
    this.scanned.set(barcode);
  }

  protected async remove(id: string): Promise<void> {
    this.confirmingDelete.set(false);
    try {
      await firstValueFrom(this.api.deleteCard(id, 'body', false, ownErrors()));
    } catch (error) {
      this.notifyFailure(error);
      return;
    }
    await this.router.navigate(['/cards']);
  }

  private async persist(value: CardFormValue): Promise<readonly FormProblem[]> {
    const saved = this.card.hasValue() ? this.card.value() : undefined;
    try {
      await (saved ? this.update(saved, value) : this.create(value));
    } catch (error) {
      return this.problemsFrom(error);
    }
    this.notifications.success('Card saved');
    await this.router.navigate(['/cards']);
    return [];
  }

  private async create(value: CardFormValue): Promise<void> {
    await firstValueFrom(
      this.api.createCard(toCardInput(value), 'body', false, ownErrors()),
    );
  }

  private async update(saved: Card, value: CardFormValue): Promise<void> {
    const patch = toCardPatch(saved, value);
    // Only `version` left: nothing changed, so there is nothing to send.
    if (Object.keys(patch).length === 1) return;
    await firstValueFrom(
      this.api.patchCard(saved.id, patch, 'body', false, ownErrors()),
    );
  }

  /** What the form should show for a failed save; failures that are not about the form are notified. */
  private problemsFrom(error: unknown): readonly FormProblem[] {
    if (!(error instanceof HttpErrorResponse)) throw error;
    if (error.status === 409) return [{ message: CONFLICT_MESSAGE }];
    if (error.status === 400 && isValidationProblem(error.error)) {
      return error.error.errors;
    }
    this.notifyFailure(error);
    return [];
  }

  /** Our own calls opt out of the interceptor's toast, so a failure we do not show elsewhere is notified here. */
  private notifyFailure(error: unknown): void {
    if (!(error instanceof HttpErrorResponse)) throw error;
    this.notifications.error(describeHttpError(error));
  }
}
