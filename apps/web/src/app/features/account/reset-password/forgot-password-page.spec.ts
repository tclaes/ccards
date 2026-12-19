import { provideHttpClient, withInterceptors } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
} from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideApi } from '@ccards/api-client';
import { errorInterceptor } from '@core/http/error.interceptor';
import { ForgotPasswordPage } from './forgot-password-page';

describe('ForgotPasswordPage', () => {
  let fixture: ComponentFixture<ForgotPasswordPage>;
  let http: HttpTestingController;
  let el: HTMLElement;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([errorInterceptor])),
        provideHttpClientTesting(),
        provideApi(''),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(ForgotPasswordPage);
    el = fixture.nativeElement as HTMLElement;
    document.body.append(el);
    fixture.detectChanges();
  });

  afterEach(() => {
    el.remove();
    http.verify();
  });

  const input = () => el.querySelector('input') as HTMLInputElement;

  async function submitWith(value: string): Promise<void> {
    input().value = value;
    input().dispatchEvent(new Event('input'));
    el.querySelector('form')?.dispatchEvent(new Event('submit'));
    fixture.detectChanges();
    await new Promise((resolve) => setTimeout(resolve));
    fixture.detectChanges();
  }

  it('is an e-mail field with autofill', () => {
    expect(input().type).toBe('email');
    expect(input().getAttribute('autocomplete')).toBe('email');
  });

  it('requires a well-formed address and sends nothing without one', async () => {
    await submitWith('');
    expect(el.textContent).toContain('E-mail address is required');

    await submitWith('not-an-email');
    expect(el.textContent).toContain('Enter a valid e-mail address');

    http.expectNone('/api/auth/forgot-password');
  });

  it('asks for a link and shows the same confirmation for every address', async () => {
    await submitWith(' tom@example.com ');

    const request = http.expectOne('/api/auth/forgot-password');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ email: 'tom@example.com' });
    expect(el.querySelector('button')?.disabled).toBe(true);
    request.flush(null, { status: 202, statusText: 'Accepted' });
    fixture.detectChanges();

    expect(el.querySelector('form')).toBeNull();
    expect(el.querySelector('[role="status"]')?.textContent).toContain(
      'If an account exists for that address',
    );
  });

  it('keeps the form after a failed request so the person can retry', async () => {
    await submitWith('tom@example.com');

    http
      .expectOne('/api/auth/forgot-password')
      .flush({ status: 500 }, { status: 500, statusText: 'Error' });
    fixture.detectChanges();

    expect(el.querySelector('form')).not.toBeNull();
    expect(el.querySelector('button')?.disabled).toBe(false);
  });
});
