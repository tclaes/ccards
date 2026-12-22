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
import { provideApi } from '@ccards/api-client';
import { AuthStore } from '@core/auth/auth.store';
import { errorInterceptor } from '@core/http/error.interceptor';
import { NotificationService } from '@core/notification/notification.service';
import { ResetPasswordPage } from './reset-password-page';

describe('ResetPasswordPage', () => {
  let fixture: ComponentFixture<ResetPasswordPage>;
  let http: HttpTestingController;
  let el: HTMLElement;

  function open(query: Record<string, string>): void {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([errorInterceptor])),
        provideHttpClientTesting(),
        provideApi(''),
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { queryParamMap: convertToParamMap(query) } },
        },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(ResetPasswordPage);
    el = fixture.nativeElement as HTMLElement;
    document.body.append(el);
    fixture.detectChanges();
  }

  afterEach(() => {
    el.remove();
    http.verify();
  });

  const input = () => el.querySelector('input') as HTMLInputElement;
  const toasts = () => TestBed.inject(NotificationService).notifications();

  async function settle(): Promise<void> {
    await new Promise((resolve) => setTimeout(resolve));
    fixture.detectChanges();
  }

  async function submitWith(password: string): Promise<void> {
    input().value = password;
    input().dispatchEvent(new Event('input'));
    el.querySelector('form')?.dispatchEvent(new Event('submit'));
    fixture.detectChanges();
    await settle();
  }

  async function answer(status: number, body: object | null): Promise<void> {
    http
      .expectOne('/api/auth/reset-password')
      .flush(body, { status, statusText: 'Whatever' });
    await settle();
  }

  it('hides the new password and lets the browser suggest one', () => {
    open({ token: 'abc' });

    expect(input().type).toBe('password');
    expect(input().getAttribute('autocomplete')).toBe('new-password');
  });

  it('checks the password rule before sending anything', async () => {
    open({ token: 'abc' });

    await submitWith('short1');

    expect(el.textContent).toContain('at least 12 characters');
    http.expectNone('/api/auth/reset-password');
  });

  it('sends the token with the new password and then links to log in', async () => {
    open({ token: 'abc' });
    await submitWith('new password 42');

    const request = http.expectOne('/api/auth/reset-password');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({
      token: 'abc',
      password: 'new password 42',
    });
    request.flush(null, { status: 204, statusText: 'No Content' });
    await settle();

    expect(el.querySelector('[role="status"]')?.textContent).toContain(
      'Your password is changed',
    );
    expect(el.querySelector('a')?.getAttribute('href')).toBe('/login');
  });

  it('ends the login in this browser after a reset', async () => {
    open({ token: 'abc' });
    const auth = TestBed.inject(AuthStore);
    auth
      .login({ email: 'tom@example.com', password: 'old password 42' })
      .subscribe();
    http
      .expectOne('/api/auth/login')
      .flush({
        accessToken: 't',
        tokenType: 'Bearer',
        expiresIn: 900,
        userId: 'tom',
      });
    expect(auth.isLoggedIn()).toBe(true);

    await submitWith('new password 42');
    await answer(204, null);
    http
      .expectOne('/api/auth/logout')
      .flush(null, { status: 204, statusText: 'No Content' });
    await settle();

    expect(auth.isLoggedIn()).toBe(false);
    expect(el.querySelector('[role="status"]')?.textContent).toContain(
      'Your password is changed',
    );
  });

  it('explains a refused link without a toast and offers a new one', async () => {
    open({ token: 'abc' });
    await submitWith('new password 42');

    await answer(400, {
      title: 'Bad Request',
      status: 400,
      detail: 'This password reset link is invalid or has expired.',
    });

    expect(el.querySelector('[role="alert"]')?.textContent).toContain(
      'invalid or has expired',
    );
    expect(el.querySelector('a')?.getAttribute('href')).toBe(
      '/forgot-password',
    );
    expect(el.querySelector('form')).toBeNull();
    expect(toasts()).toEqual([]);
  });

  it('treats a link without a token as invalid and offers no form', () => {
    open({});

    expect(el.textContent).toContain('invalid or has expired');
    expect(el.querySelector('form')).toBeNull();
  });

  it('shows a password problem from the server at the field', async () => {
    open({ token: 'abc' });
    await submitWith('new password 42');

    await answer(400, {
      title: 'Bad Request',
      status: 400,
      errors: [
        { field: 'password', message: 'must have a letter and a digit' },
      ],
    });

    expect(el.querySelector('form')).not.toBeNull();
    expect(el.textContent).toContain('must have a letter and a digit');
    expect(toasts()).toEqual([]);
  });

  it('notifies a server failure and keeps the form', async () => {
    open({ token: 'abc' });
    await submitWith('new password 42');

    await answer(500, { status: 500 });

    expect(el.querySelector('form')).not.toBeNull();
    expect(toasts()).toHaveLength(1);
  });
});
