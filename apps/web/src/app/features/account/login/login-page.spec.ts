import { provideHttpClient, withInterceptors } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
} from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import {
  ActivatedRoute,
  Router,
  convertToParamMap,
  provideRouter,
} from '@angular/router';
import { provideApi } from '@ccards/api-client';
import { AuthStore } from '@core/auth/auth.store';
import { errorInterceptor } from '@core/http/error.interceptor';
import { NotificationService } from '@core/notification/notification.service';
import { LoginPage } from './login-page';

describe('LoginPage', () => {
  let fixture: ComponentFixture<LoginPage>;
  let http: HttpTestingController;
  let router: Router;
  let el: HTMLElement;

  async function setup(returnUrl?: string): Promise<void> {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([errorInterceptor])),
        provideHttpClientTesting(),
        provideApi(''),
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: {
              queryParamMap: convertToParamMap(returnUrl ? { returnUrl } : {}),
            },
          },
        },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
    vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);
    fixture = TestBed.createComponent(LoginPage);
    el = fixture.nativeElement as HTMLElement;
    document.body.append(el);
    fixture.detectChanges();
  }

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

  const answerLogin = (status: number) =>
    http
      .expectOne('/api/auth/login')
      .flush(
        status === 200
          ? {
              accessToken: 'abc',
              tokenType: 'Bearer',
              expiresIn: 900,
              userId: 'tom',
            }
          : { title: 'Unauthorized', status },
        { status, statusText: 'Whatever' },
      );

  const alert = () => el.querySelector('p[role="alert"]');

  it('logs in and goes to the card overview', async () => {
    await setup();
    await submit('tom@example.com', 'secret');
    answerLogin(200);

    expect(TestBed.inject(AuthStore).isLoggedIn()).toBe(true);
    expect(router.navigateByUrl).toHaveBeenCalledWith('/cards');
  });

  it('goes back to the page that was asked for', async () => {
    await setup('/cards/new');
    await submit('tom@example.com', 'secret');
    answerLogin(200);

    expect(router.navigateByUrl).toHaveBeenCalledWith('/cards/new');
  });

  it.each(['https://evil.example/', '//evil.example/'])(
    'ignores a return address that leaves the app (%s)',
    async (returnUrl) => {
      await setup(returnUrl);
      await submit('tom@example.com', 'secret');
      answerLogin(200);

      expect(router.navigateByUrl).toHaveBeenCalledWith('/cards');
    },
  );

  it('sends nothing when a field is empty and shows the errors', async () => {
    await setup();
    await submit('', '');

    http.expectNone('/api/auth/login');
    expect(el.textContent).toContain('E-mail address is required');
    expect(el.textContent).toContain('Password is required');
  });

  it('explains a refused login in one message, with a link to a new verification mail, and no toast', async () => {
    await setup();
    await submit('tom@example.com', 'wrong');
    answerLogin(401);
    fixture.detectChanges();

    expect(alert()?.textContent).toContain('incorrect');
    expect(alert()?.textContent).toContain('not verified');
    expect(alert()?.querySelector('a')?.getAttribute('href')).toBe(
      '/verify-email',
    );
    expect(TestBed.inject(NotificationService).notifications()).toEqual([]);
    expect(input('E-mail').value).toBe('tom@example.com');
  });

  it('shows the message of a rate limit and keeps the form filled in', async () => {
    await setup();
    await submit('tom@example.com', 'secret');
    http
      .expectOne('/api/auth/login')
      .flush(
        { title: 'Too Many Requests', status: 429, detail: 'Wait a while.' },
        { status: 429, statusText: 'Too Many Requests' },
      );
    fixture.detectChanges();

    expect(TestBed.inject(NotificationService).notifications()[0].message).toBe(
      'Wait a while.',
    );
    expect(alert()).toBeNull();
    expect(input('E-mail').value).toBe('tom@example.com');
  });

  it('shows the generic notification for a server error and keeps the form filled in', async () => {
    await setup();
    await submit('tom@example.com', 'secret');
    answerLogin(500);
    fixture.detectChanges();

    expect(TestBed.inject(NotificationService).notifications()).toHaveLength(1);
    expect(alert()).toBeNull();
    expect(input('E-mail').value).toBe('tom@example.com');
    expect(
      el.querySelector<HTMLButtonElement>('button[type="submit"]')!.disabled,
    ).toBe(false);
  });

  it('links to the registration page', async () => {
    await setup();

    expect(el.querySelector('a[href="/register"]')).not.toBeNull();
  });

  it('links to the password reset', async () => {
    await setup();

    expect(el.querySelector('a[href="/forgot-password"]')).not.toBeNull();
  });
});
