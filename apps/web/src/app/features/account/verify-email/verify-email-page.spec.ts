import { provideHttpClient, withInterceptors } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
} from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import {
  ActivatedRoute,
  convertToParamMap,
  provideRouter,
} from '@angular/router';
import { of } from 'rxjs';
import { errorInterceptor } from '../../../core/http/error.interceptor';
import { NotificationService } from '../../../core/notification/notification.service';
import { VerifyEmailPage } from './verify-email-page';

describe('VerifyEmailPage', () => {
  let fixture: ComponentFixture<VerifyEmailPage>;
  let http: HttpTestingController;
  let el: HTMLElement;

  async function open(query: Record<string, string>): Promise<void> {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([errorInterceptor])),
        provideHttpClientTesting(),
        {
          provide: ActivatedRoute,
          useValue: { queryParamMap: of(convertToParamMap(query)) },
        },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(VerifyEmailPage);
    el = fixture.nativeElement as HTMLElement;
    await settle();
  }

  // Not whenStable(): a pending HTTP request keeps the app unstable.
  async function settle(): Promise<void> {
    fixture.detectChanges();
    await new Promise((resolve) => setTimeout(resolve));
    fixture.detectChanges();
  }

  afterEach(() => http.verify());

  const verifyRequest = () =>
    http.expectOne((r) => r.url.endsWith('/api/auth/verify-email'));

  const problem = (status: number) => ({
    status,
    statusText: 'Error',
  });

  const toasts = () => TestBed.inject(NotificationService).notifications();

  it('confirms the token from the link once and shows that it is busy', async () => {
    await open({ token: 'abc' });

    expect(el.textContent).toContain('Verifying your e-mail address');
    const request = verifyRequest();
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ token: 'abc' });
    request.flush(null, { status: 204, statusText: 'No Content' });
  });

  it('says the account is active and links to the cards', async () => {
    await open({ token: 'abc' });

    verifyRequest().flush(null, { status: 204, statusText: 'No Content' });
    await settle();

    expect(el.querySelector('[role="status"]')?.textContent).toContain(
      'your account is active',
    );
    expect(el.querySelector('a')?.getAttribute('href')).toBe('/cards');
  });

  it('explains a rejected link without a toast and offers a new one', async () => {
    await open({ token: 'abc' });

    verifyRequest().flush({ status: 400 }, problem(400));
    await settle();

    expect(el.querySelector('[role="alert"]')?.textContent).toContain(
      'invalid or has expired',
    );
    expect(el.querySelector('app-resend-verification-form')).not.toBeNull();
    expect(toasts()).toEqual([]);
  });

  it('treats a link without a token as invalid and calls nothing', async () => {
    await open({});

    http.expectNone((r) => r.url.endsWith('/api/auth/verify-email'));
    expect(el.textContent).toContain('invalid or has expired');
    expect(el.querySelector('app-resend-verification-form')).not.toBeNull();
  });

  it('offers to try again when the server fails, and retries', async () => {
    await open({ token: 'abc' });

    verifyRequest().flush({ status: 500 }, problem(500));
    await settle();

    expect(el.textContent).toContain('could not verify your e-mail address');
    expect(toasts()).toEqual([]);
    el.querySelector<HTMLButtonElement>('app-state-message button')?.click();
    await settle();
    verifyRequest().flush(null, { status: 204, statusText: 'No Content' });
    await settle();
    expect(el.textContent).toContain('your account is active');
  });

  it('sends a new link for the address and shows a neutral confirmation', async () => {
    await open({});
    const input = el.querySelector('input[type="email"]') as HTMLInputElement;
    input.value = 'tom@example.com';
    input.dispatchEvent(new Event('input'));
    el.querySelector('form')?.dispatchEvent(new Event('submit'));
    await settle();

    const request = http.expectOne((r) =>
      r.url.endsWith('/api/auth/resend-verification'),
    );
    expect(request.request.body).toEqual({ email: 'tom@example.com' });
    request.flush(null, { status: 202, statusText: 'Accepted' });
    await settle();

    expect(el.querySelector('form')).toBeNull();
    expect(el.textContent).toContain(
      'If an account at that address is waiting for verification',
    );
  });
});
