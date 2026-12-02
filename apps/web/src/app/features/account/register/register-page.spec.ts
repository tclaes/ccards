import { provideHttpClient, withInterceptors } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
} from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideApi } from '@ccards/api-client';
import { errorInterceptor } from '@core/http/error.interceptor';
import { NotificationService } from '@core/notification/notification.service';
import { RegisterPage } from './register-page';

describe('RegisterPage', () => {
  let fixture: ComponentFixture<RegisterPage>;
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
    fixture = TestBed.createComponent(RegisterPage);
    el = fixture.nativeElement as HTMLElement;
    document.body.append(el);
    fixture.detectChanges();
  });

  afterEach(() => el.remove());

  const input = (label: string) =>
    Array.from(el.querySelectorAll('label'))
      .find((l) => l.textContent?.includes(label))!
      .querySelector('input')!;

  async function submit(email: string, password: string): Promise<void> {
    for (const [label, value] of [
      ['E-mail', email],
      ['Password', password],
    ]) {
      input(label).value = value;
      input(label).dispatchEvent(new Event('input'));
    }
    el.querySelector('form')!.dispatchEvent(new Event('submit'));
    fixture.detectChanges();
    await new Promise((resolve) => setTimeout(resolve));
    fixture.detectChanges();
  }

  async function answer(status: number, body: object = {}): Promise<void> {
    http
      .expectOne('/api/auth/register')
      .flush(body, { status, statusText: 'Whatever' });
    await new Promise((resolve) => setTimeout(resolve));
    fixture.detectChanges();
  }

  it('hides the password while typing', () => {
    expect(input('Password').type).toBe('password');
  });

  it('registers and tells the person to check their inbox', async () => {
    await submit('tom@example.com', 'a-long-password-1');
    const request = http.expectOne('/api/auth/register');
    expect(request.request.body).toEqual({
      email: 'tom@example.com',
      password: 'a-long-password-1',
    });
    request.flush(
      { id: '1', email: 'tom@example.com' },
      { status: 201, statusText: 'Created' },
    );
    await new Promise((resolve) => setTimeout(resolve));
    fixture.detectChanges();

    expect(el.querySelector('[role="status"]')?.textContent).toContain(
      'tom@example.com',
    );
    expect(el.querySelector('a[href="/login"]')).not.toBeNull();
    expect(el.querySelector('form')).toBeNull();
  });

  it.each([
    ['a malformed e-mail', 'not-an-email', 'a-long-password-1', 'valid e-mail'],
    ['a short password', 'tom@example.com', 'short1', 'at least 12 characters'],
    [
      'a password without a digit',
      'tom@example.com',
      'only-letters-here',
      'one digit',
    ],
    [
      'a password without a letter',
      'tom@example.com',
      '123456789012',
      'one letter',
    ],
  ])('sends nothing for %s', async (_name, email, password, message) => {
    await submit(email, password);

    http.expectNone('/api/auth/register');
    expect(el.textContent).toContain(message);
  });

  it('says the e-mail is taken, without a toast', async () => {
    await submit('tom@example.com', 'a-long-password-1');
    await answer(409, { title: 'Conflict', status: 409 });

    expect(el.textContent).toContain('already exists');
    expect(el.querySelector('a[href="/login"]')).not.toBeNull();
    expect(TestBed.inject(NotificationService).notifications()).toEqual([]);
  });

  it('shows the errors of the server at their fields', async () => {
    await submit('tom@example.com', 'a-long-password-1');
    await answer(400, {
      title: 'Bad Request',
      status: 400,
      errors: [{ field: 'password', message: 'Password is too common' }],
    });

    expect(el.textContent).toContain('Password is too common');
    expect(el.querySelector('form')).not.toBeNull();
  });

  it('shows the generic notification for a server error', async () => {
    await submit('tom@example.com', 'a-long-password-1');
    await answer(500, { title: 'Server Error', status: 500 });

    expect(TestBed.inject(NotificationService).notifications()).toHaveLength(1);
    expect(el.querySelector('form')).not.toBeNull();
  });
});
