import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
} from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { provideApi } from '@ccards/api-client';
import { App } from './app';
import { appRoutes } from './app.routes';
import { AuthStore } from '@core/auth/auth.store';

describe('App shell', () => {
  let fixture: ComponentFixture<App>;
  let router: Router;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [
        provideRouter(appRoutes),
        provideHttpClient(),
        provideHttpClientTesting(),
        provideApi(''),
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(App);
    router = TestBed.inject(Router);
  });

  async function navigateTo(url: string): Promise<HTMLElement> {
    await router.navigateByUrl(url);
    // Not whenStable(): the page's pending HTTP request keeps the app unstable.
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  function logIn(): void {
    TestBed.inject(AuthStore)
      .login({ email: 'tom@example.com', password: 'secret' })
      .subscribe();
    TestBed.inject(HttpTestingController)
      .expectOne('/api/auth/login')
      .flush({
        accessToken: 'abc',
        tokenType: 'Bearer',
        expiresIn: 900,
        userId: 'tom',
      });
  }

  describe('logged out', () => {
    it('sends a visitor of the card overview to the login page', async () => {
      const shell = await navigateTo('/');
      expect(router.url).toBe('/login?returnUrl=%2Fcards');
      expect(shell.querySelector('app-login-page')).not.toBeNull();
    });

    it('shows the registration page', async () => {
      const shell = await navigateTo('/register');
      expect(shell.querySelector('app-register-page')).not.toBeNull();
    });

    it('shows the verification page to anyone', async () => {
      const shell = await navigateTo('/verify-email');
      expect(shell.querySelector('app-verify-email-page')).not.toBeNull();
    });
  });

  describe('logged in', () => {
    beforeEach(() => logIn());

    it('shows the card overview on the root route', async () => {
      const shell = await navigateTo('/');
      expect(router.url).toBe('/cards');
      expect(shell.querySelector('app-cards-page')).not.toBeNull();
    });

    it('redirects unknown routes to the card overview', async () => {
      const shell = await navigateTo('/does-not-exist');
      expect(router.url).toBe('/cards');
      expect(shell.querySelector('app-cards-page')).not.toBeNull();
    });

    it('keeps a logged-in person off the login page', async () => {
      await navigateTo('/login');
      expect(router.url).toBe('/cards');
    });
  });
});
