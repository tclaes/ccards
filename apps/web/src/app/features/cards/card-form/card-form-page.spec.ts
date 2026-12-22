import { provideHttpClient, withInterceptors } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
} from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import {
  ActivatedRoute,
  Router,
  convertToParamMap,
  provideRouter,
} from '@angular/router';
import { BehaviorSubject } from 'rxjs';
import { BarcodeType, provideApi } from '@ccards/api-client';
import type { Card } from '@ccards/api-client';
import { errorInterceptor } from '@core/http/error.interceptor';
import { DIALOG_CHOICE } from '@ui';
import { NotificationService } from '@core/notification/notification.service';
import { BarcodeScanner } from '../card-scan/barcode-scanner';
import type { ScannedBarcode } from '../card-scan/card-scan.model';
import { CardFormPage } from './card-form-page';

@Component({ template: '' })
class Overview {}

const saved = {
  id: 'c1',
  name: 'Clubkaart',
  store: 'Delhaize',
  cardNumber: 'AB-1',
  barcodeType: BarcodeType.Code128,
  note: 'hello',
  version: 3,
  createdAt: '2026-01-01T00:00:00Z',
  updatedAt: '2026-01-01T00:00:00Z',
} as Card;

// jsdom has no modal dialog behaviour, so stub the two methods the dialog uses.
function stubDialog(): void {
  const proto = HTMLDialogElement.prototype;
  proto.showModal = function (this: HTMLDialogElement) {
    this.setAttribute('open', '');
  };
  proto.close = function (this: HTMLDialogElement, value?: string) {
    if (value !== undefined) this.returnValue = value;
    this.removeAttribute('open');
    this.dispatchEvent(new Event('close'));
  };
}

describe('CardFormPage', () => {
  let fixture: ComponentFixture<CardFormPage>;
  let http: HttpTestingController;
  let el: HTMLElement;
  let navigate: ReturnType<typeof vi.spyOn>;
  // The route's `:id`; the query string always carries an `id` too, which must be ignored.
  const pathParams = new BehaviorSubject(convertToParamMap({}));

  beforeEach(() => {
    stubDialog();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([{ path: 'cards', component: Overview }]),
        {
          provide: ActivatedRoute,
          useValue: {
            paramMap: pathParams,
            queryParamMap: convertToParamMap({ id: 'from-query' }),
          },
        },
        provideHttpClient(withInterceptors([errorInterceptor])),
        provideHttpClientTesting(),
        // Same-origin, as in the app.
        provideApi(''),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    navigate = vi.spyOn(TestBed.inject(Router), 'navigate');
  });

  // Not whenStable(): a pending HTTP request keeps the app unstable.
  async function settle(): Promise<void> {
    fixture.detectChanges();
    await new Promise((resolve) => setTimeout(resolve));
    fixture.detectChanges();
  }

  async function open(id?: string): Promise<void> {
    pathParams.next(convertToParamMap(id ? { id } : {}));
    fixture = TestBed.createComponent(CardFormPage);
    el = fixture.nativeElement as HTMLElement;
    await settle();
  }

  async function openEdit(card: Card = saved): Promise<void> {
    await open(card.id);
    http.expectOne(`/api/cards/${card.id}`).flush(card);
    await settle();
  }

  const input = (label: string) =>
    Array.from(el.querySelectorAll('label'))
      .find((l) => l.textContent?.trim().startsWith(label))!
      .querySelector<
        HTMLInputElement | HTMLTextAreaElement | HTMLSelectElement
      >('input, textarea, select')!;

  async function fill(label: string, value: string): Promise<void> {
    const control = input(label);
    control.value = value;
    control.dispatchEvent(new Event('input'));
    control.dispatchEvent(new Event('change'));
    control.dispatchEvent(new Event('blur'));
    await settle();
  }

  async function submit(): Promise<void> {
    el.querySelector('form')!.dispatchEvent(new Event('submit'));
    await settle();
  }

  const request = (method: string, url = '/api/cards') =>
    http.expectOne((r) => r.method === method && r.url === url);

  async function fillValidCreate(): Promise<void> {
    await fill('Name', 'Clubkaart');
    await fill('Store', 'Delhaize');
    await fill('Card number', 'AB-1234');
  }

  const toasts = () => TestBed.inject(NotificationService).notifications();

  describe('create', () => {
    beforeEach(() => open());

    it('shows required errors and sends nothing for an empty form', async () => {
      await submit();

      expect(el.textContent).toContain('Name is required');
      expect(el.textContent).toContain('Store is required');
      expect(input('Name').getAttribute('aria-invalid')).toBe('true');
      const errorId = input('Name').getAttribute('aria-describedby');
      expect(el.querySelector(`#${errorId}`)?.textContent).toContain(
        'Name is required',
      );
      http.expectNone('/api/cards');
    });

    it('starts without error marks on untouched fields', () => {
      expect(input('Name').hasAttribute('aria-invalid')).toBe(false);
      expect(input('Name').hasAttribute('aria-describedby')).toBe(false);
    });

    it('shows an error for a name that is too long', async () => {
      await fill('Name', 'x'.repeat(101));
      expect(el.textContent).toContain('Name can have at most 100 characters');
    });

    it('rejects a wrong check digit and re-checks when the type changes', async () => {
      await fill('Card number', '4006381333932');
      expect(el.textContent).not.toContain('check digit');

      await fill('Barcode type', BarcodeType.Ean13);
      expect(el.textContent).toContain('13 digits with a valid check digit');

      await fill('Card number', '4006381333931');
      expect(el.textContent).not.toContain('check digit');
    });

    it('creates the card without empty optional fields, then goes to the overview', async () => {
      await fillValidCreate();
      await submit();

      const req = request('POST');
      expect(req.request.body).toEqual({
        name: 'Clubkaart',
        store: 'Delhaize',
        cardNumber: 'AB-1234',
        barcodeType: BarcodeType.Code128,
      });
      req.flush(
        { ...saved, id: 'new' },
        { status: 201, statusText: 'Created' },
      );
      await settle();

      expect(navigate).toHaveBeenCalledWith(['/cards']);
      expect(toasts().map((n) => n.severity)).toEqual(['success']);
    });

    it('sends only one request for a double submit', async () => {
      await fillValidCreate();
      await submit();
      await submit();

      request('POST').flush(saved, { status: 201, statusText: 'Created' });
    });

    it('shows a server error at its field, keeps the values, and clears it on edit', async () => {
      await fillValidCreate();
      await submit();
      request('POST').flush(
        {
          title: 'Bad request',
          status: 400,
          errors: [{ field: 'cardNumber', message: 'already registered' }],
        },
        { status: 400, statusText: 'Bad Request' },
      );
      await settle();

      expect(el.textContent).toContain('already registered');
      expect(input('Card number').getAttribute('aria-invalid')).toBe('true');
      expect(input('Name').value).toBe('Clubkaart');
      expect(toasts()).toEqual([]);

      await fill('Card number', 'AB-12345');
      expect(el.textContent).not.toContain('already registered');
    });

    it('shows an error for a field that is not on the form in the general area', async () => {
      await fillValidCreate();
      await submit();
      request('POST').flush(
        {
          title: 'Bad request',
          status: 400,
          errors: [{ field: 'ownerId', message: 'is unknown' }],
        },
        { status: 400, statusText: 'Bad Request' },
      );
      await settle();

      expect(el.querySelector('[role="alert"]')?.textContent).toContain(
        'ownerId: is unknown',
      );
      expect(toasts()).toEqual([]);
    });

    it('shows the global notification for a server failure and keeps the values', async () => {
      await fillValidCreate();
      await submit();
      request('POST').flush(
        { title: 'Server error', status: 500 },
        { status: 500, statusText: 'Server Error' },
      );
      await settle();

      expect(toasts()).toHaveLength(1);
      expect(toasts()[0].severity).toBe('error');
      expect(input('Name').value).toBe('Clubkaart');
    });

    it('ignores an id in the query string and stays a create form', () => {
      http.expectNone('/api/cards/from-query');
      expect(el.querySelector('h1')?.textContent).toContain('Add card');
    });

    it('shows the global notification for a 400 without a body', async () => {
      await fillValidCreate();
      await submit();
      request('POST').flush(null, { status: 400, statusText: 'Bad Request' });
      await settle();

      expect(toasts()).toHaveLength(1);
    });

    it('shows a server error for the barcode type at that field', async () => {
      await fillValidCreate();
      await submit();
      request('POST').flush(
        {
          title: 'Bad request',
          status: 400,
          errors: [{ field: 'barcodeType', message: 'is not supported' }],
        },
        { status: 400, statusText: 'Bad Request' },
      );
      await settle();

      const select = input('Barcode type');
      expect(select.getAttribute('aria-invalid')).toBe('true');
      expect(
        el.querySelector(`#${select.getAttribute('aria-describedby')}`)
          ?.textContent,
      ).toContain('is not supported');
    });

    describe('scan', () => {
      const ean: ScannedBarcode = {
        cardNumber: '4006381333931',
        barcodeType: BarcodeType.Ean13,
      };
      const scanner = () =>
        fixture.debugElement.query(By.directive(BarcodeScanner));

      // The scanner itself has its own tests; here there is no camera, so it only warns.
      beforeEach(() => {
        vi.spyOn(console, 'warn').mockImplementation(() => undefined);
      });

      async function scan(result: ScannedBarcode | undefined): Promise<void> {
        Array.from(el.querySelectorAll('button'))
          .find((b) => b.textContent?.includes('Scan barcode'))!
          .click();
        await settle();
        scanner().componentInstance.closed.emit(result);
        await settle();
      }

      it('fills in the number and type, and keeps the other fields', async () => {
        await fill('Name', 'Clubkaart');
        await scan(ean);

        expect(input('Card number').value).toBe('4006381333931');
        expect(input('Barcode type').value).toBe(BarcodeType.Ean13);
        expect(input('Name').value).toBe('Clubkaart');
        expect(scanner()).toBeNull();
        http.expectNone('/api/cards');
      });

      it('fills in the same card again after a change by hand', async () => {
        await scan({ ...ean });
        await fill('Card number', '1');
        await scan({ ...ean });

        expect(input('Card number').value).toBe('4006381333931');
      });

      it('leaves the form as it was when cancelled', async () => {
        await fill('Card number', 'AB-1');
        await scan(undefined);

        expect(input('Card number').value).toBe('AB-1');
        expect(scanner()).toBeNull();
      });

      it('validates a scanned number like a typed one', async () => {
        await fillValidCreate();
        await scan({
          cardNumber: 'x'.repeat(101),
          barcodeType: BarcodeType.QrCode,
        });
        await submit();

        expect(el.textContent).toContain('at most 100 characters');
        http.expectNone('/api/cards');
      });
    });

    it('has no delete action', () => {
      expect(el.textContent).not.toContain('Delete');
    });
  });

  describe('edit', () => {
    it('pre-fills the form from the card', async () => {
      await openEdit();

      expect(input('Name').value).toBe('Clubkaart');
      expect(input('Store').value).toBe('Delhaize');
      expect(input('Card number').value).toBe('AB-1');
      expect(input('Barcode type').value).toBe(BarcodeType.Code128);
      expect(input('Colour').value).toBe('');
      expect(input('Note').value).toBe('hello');
    });

    it('sends only the changed field and the version as merge-patch', async () => {
      await openEdit();
      await fill('Name', 'Bonus');
      await submit();

      const req = request('PATCH', '/api/cards/c1');
      expect(req.request.headers.get('Content-Type')).toBe(
        'application/merge-patch+json',
      );
      expect(req.request.body).toEqual({ name: 'Bonus', version: 3 });
      req.flush({ ...saved, name: 'Bonus', version: 4 });
      await settle();
      expect(navigate).toHaveBeenCalledWith(['/cards']);
    });

    it('does not reopen the scanner for another card', async () => {
      vi.spyOn(console, 'warn').mockImplementation(() => undefined);
      await openEdit();
      fixture.debugElement
        .query(By.css('app-card-form'))
        .triggerEventHandler('scanRequested');
      await settle();
      expect(
        fixture.debugElement.query(By.directive(BarcodeScanner)),
      ).not.toBeNull();

      pathParams.next(convertToParamMap({ id: 'c2' }));
      await settle();
      http.expectOne('/api/cards/c2').flush({ ...saved, id: 'c2' });
      await settle();

      expect(input('Name').value).toBe('Clubkaart');
      expect(
        fixture.debugElement.query(By.directive(BarcodeScanner)),
      ).toBeNull();
    });

    it('sends a scanned number and type as changes', async () => {
      await openEdit();
      fixture.debugElement
        .query(By.css('app-card-form'))
        .triggerEventHandler('scanRequested');
      vi.spyOn(console, 'warn').mockImplementation(() => undefined);
      await settle();
      fixture.debugElement
        .query(By.directive(BarcodeScanner))
        .componentInstance.closed.emit({
          cardNumber: '96385074',
          barcodeType: BarcodeType.Ean8,
        });
      await settle();
      await submit();

      expect(request('PATCH', '/api/cards/c1').request.body).toEqual({
        cardNumber: '96385074',
        barcodeType: BarcodeType.Ean8,
        version: 3,
      });
    });

    it('sets a cleared optional field to null', async () => {
      await openEdit();
      await fill('Note', '');
      await submit();

      const req = request('PATCH', '/api/cards/c1');
      expect(req.request.body).toEqual({ note: null, version: 3 });
      req.flush({ ...saved, note: undefined, version: 4 });
    });

    it('sends nothing when nothing changed', async () => {
      await openEdit();
      await submit();

      http.expectNone('/api/cards/c1');
      expect(navigate).toHaveBeenCalledWith(['/cards']);
    });

    it('shows a loading state until the card arrives', async () => {
      await open('c1');

      expect(el.querySelector('[role="status"]')?.textContent).toContain(
        'Loading card',
      );
      expect(el.querySelector('form')).toBeNull();
      http.expectOne('/api/cards/c1');
    });

    it('shows a load error with a retry that fetches again, without a toast', async () => {
      await open('c1');
      http
        .expectOne('/api/cards/c1')
        .flush(
          { title: 'Server error', status: 500 },
          { status: 500, statusText: 'Server Error' },
        );
      await settle();

      expect(el.querySelector('[role="alert"]')?.textContent).toContain(
        'could not load',
      );
      expect(toasts()).toEqual([]);

      el.querySelector('button')?.click();
      await settle();
      http.expectOne('/api/cards/c1').flush(saved);
      await settle();
      expect(input('Name').value).toBe('Clubkaart');
    });

    it('shows a not-found state with a link back for an unknown card', async () => {
      await open('missing');
      http
        .expectOne('/api/cards/missing')
        .flush(
          { title: 'Not found', status: 404 },
          { status: 404, statusText: 'Not Found' },
        );
      await settle();

      expect(el.textContent).toContain('does not exist');
      expect(el.querySelector('a[href="/cards"]')).not.toBeNull();
      expect(el.querySelector('form')).toBeNull();
      expect(toasts()).toEqual([]);
    });

    it('explains a conflict, keeps the entered values and reloads on request', async () => {
      await openEdit();
      await fill('Name', 'Mine');
      await submit();
      request('PATCH', '/api/cards/c1').flush(
        { title: 'Conflict', status: 409 },
        { status: 409, statusText: 'Conflict' },
      );
      await settle();

      expect(el.querySelector('[role="alert"]')?.textContent).toContain(
        'changed elsewhere',
      );
      expect(input('Name').value).toBe('Mine');
      expect(toasts()).toEqual([]);

      Array.from(el.querySelectorAll('button'))
        .find((b) => b.textContent?.includes('Reload'))!
        .click();
      await settle();
      // Nothing can be typed while the reload is pending.
      expect(el.querySelector('form')).toBeNull();
      http
        .expectOne('/api/cards/c1')
        .flush({ ...saved, name: 'Theirs', version: 4 });
      await settle();

      expect(input('Name').value).toBe('Theirs');
      expect(el.querySelector('[role="alert"]')).toBeNull();
    });

    describe('delete', () => {
      const dialog = () => el.querySelector('dialog')!;
      const deleteButton = () =>
        Array.from(
          el.querySelectorAll<HTMLButtonElement>('.actions button'),
        ).find((b) => b.textContent?.includes('Delete'))!;

      beforeEach(async () => {
        await openEdit();
        deleteButton().click();
        await settle();
      });

      it('asks first, naming the card', () => {
        expect(dialog().open).toBe(true);
        expect(dialog().textContent).toContain('Delete Clubkaart?');
        expect(dialog().textContent).toContain('cannot be undone');
        http.expectNone('/api/cards/c1');
      });

      it('deletes after confirming and returns to the overview', async () => {
        dialog().close(DIALOG_CHOICE.confirm);
        await settle();

        request('DELETE', '/api/cards/c1').flush(null, {
          status: 204,
          statusText: 'No Content',
        });
        await settle();
        expect(navigate).toHaveBeenCalledWith(['/cards']);
      });

      it('sends nothing when cancelled', async () => {
        dialog().close(DIALOG_CHOICE.cancel);
        await settle();

        http.expectNone('/api/cards/c1');
        expect(dialog().open).toBe(false);
        expect(input('Name').value).toBe('Clubkaart');
      });

      it('stays on the page with a notification when deleting fails', async () => {
        dialog().close(DIALOG_CHOICE.confirm);
        await settle();
        request('DELETE', '/api/cards/c1').flush(
          { title: 'Server error', status: 500 },
          { status: 500, statusText: 'Server Error' },
        );
        await settle();

        expect(navigate).not.toHaveBeenCalled();
        expect(toasts()).toHaveLength(1);
      });
    });
  });
});
