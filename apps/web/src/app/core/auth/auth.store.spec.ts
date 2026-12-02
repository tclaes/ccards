import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
} from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideApi } from '@ccards/api-client';
import { AuthStore } from './auth.store';

describe('AuthStore', () => {
  let store: AuthStore;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideApi(''),
      ],
    });
    store = TestBed.inject(AuthStore);
    http = TestBed.inject(HttpTestingController);
  });

  const tokens = (accessToken: string) => ({
    accessToken,
    tokenType: 'Bearer',
    expiresIn: 900,
  });

  const unauthorized = { status: 401, statusText: 'Unauthorized' };

  it('starts logged out', () => {
    expect(store.isLoggedIn()).toBe(false);
    expect(store.accessToken()).toBeUndefined();
  });

  it('logs in with the access token from the API', () => {
    store.login({ email: 'tom@example.com', password: 'secret' }).subscribe();
    const request = http.expectOne('/api/auth/login');
    expect(request.request.body).toEqual({
      email: 'tom@example.com',
      password: 'secret',
    });
    request.flush(tokens('abc'));

    expect(store.isLoggedIn()).toBe(true);
    expect(store.accessToken()).toBe('abc');
  });

  it('keeps the token out of web storage', () => {
    store.login({ email: 'tom@example.com', password: 'secret' }).subscribe();
    http.expectOne('/api/auth/login').flush(tokens('abc'));

    expect(
      JSON.stringify({ ...localStorage, ...sessionStorage }),
    ).not.toContain('abc');
  });

  it('passes a failed login to the caller and stays logged out', () => {
    let status: number | undefined;
    store
      .login({ email: 'tom@example.com', password: 'wrong' })
      .subscribe({ error: (e) => (status = e.status) });
    http.expectOne('/api/auth/login').flush({}, unauthorized);

    expect(status).toBe(401);
    expect(store.isLoggedIn()).toBe(false);
  });

  it('shares one refresh between calls that arrive together', () => {
    const received: string[] = [];
    store.refresh().subscribe((t) => received.push(t));
    store.refresh().subscribe((t) => received.push(t));
    http.expectOne('/api/auth/refresh').flush(tokens('renewed'));

    expect(received).toEqual(['renewed', 'renewed']);
    expect(store.accessToken()).toBe('renewed');
  });

  it('refreshes again for a later call', () => {
    store.refresh().subscribe();
    http.expectOne('/api/auth/refresh').flush(tokens('one'));
    store.refresh().subscribe();
    http.expectOne('/api/auth/refresh').flush(tokens('two'));

    expect(store.accessToken()).toBe('two');
  });

  it('ends the session when the refresh fails', () => {
    store.login({ email: 'tom@example.com', password: 'secret' }).subscribe();
    http.expectOne('/api/auth/login').flush(tokens('abc'));

    store.refresh().subscribe({ error: () => undefined });
    http.expectOne('/api/auth/refresh').flush({}, unauthorized);

    expect(store.isLoggedIn()).toBe(false);
  });

  it('restores the session from the refresh cookie', async () => {
    const restored = store.restore();
    http.expectOne('/api/auth/refresh').flush(tokens('abc'));
    await restored;

    expect(store.isLoggedIn()).toBe(true);
  });

  it('starts logged out without an error when there is no valid cookie', async () => {
    const restored = store.restore();
    http.expectOne('/api/auth/refresh').flush({}, unauthorized);

    await expect(restored).resolves.toBeUndefined();
    expect(store.isLoggedIn()).toBe(false);
  });

  it('logs out through the API and forgets the token', () => {
    store.login({ email: 'tom@example.com', password: 'secret' }).subscribe();
    http.expectOne('/api/auth/login').flush(tokens('abc'));

    store.logout().subscribe();
    http.expectOne('/api/auth/logout').flush(null, {
      status: 204,
      statusText: 'No Content',
    });

    expect(store.isLoggedIn()).toBe(false);
  });

  it('logs out locally even when the API call fails', () => {
    store.login({ email: 'tom@example.com', password: 'secret' }).subscribe();
    http.expectOne('/api/auth/login').flush(tokens('abc'));

    let done = false;
    store.logout().subscribe(() => (done = true));
    http
      .expectOne('/api/auth/logout')
      .flush({}, { status: 500, statusText: 'Server Error' });

    expect(done).toBe(true);
    expect(store.isLoggedIn()).toBe(false);
  });
});
