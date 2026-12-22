import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
} from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideApi } from '@ccards/api-client';
import { NotificationService } from '../notification/notification.service';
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
    localStorage.clear();
    store = TestBed.inject(AuthStore);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    vi.restoreAllMocks();
    localStorage.clear();
  });

  const tokens = (accessToken: string, userId = 'tom') => ({
    accessToken,
    userId,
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

  it('ends the session when the refresh returns another account', () => {
    store.login({ email: 'tom@example.com', password: 'secret' }).subscribe();
    http.expectOne('/api/auth/login').flush(tokens('abc'));

    const received: string[] = [];
    let failed = false;
    store.refresh().subscribe({
      next: (token) => received.push(token),
      error: () => (failed = true),
    });
    http.expectOne('/api/auth/refresh').flush(tokens('of-ann', 'ann'));

    expect(received).toEqual([]);
    expect(failed).toBe(true);
    expect(store.isLoggedIn()).toBe(false);
    expect(
      TestBed.inject(NotificationService).notifications()[0].message,
    ).toContain('another account');
  });

  it('can log in as another account after that', () => {
    store.login({ email: 'tom@example.com', password: 'secret' }).subscribe();
    http.expectOne('/api/auth/login').flush(tokens('abc'));
    store.refresh().subscribe({ error: () => undefined });
    http.expectOne('/api/auth/refresh').flush(tokens('of-ann', 'ann'));

    store.login({ email: 'ann@example.com', password: 'secret' }).subscribe();
    http.expectOne('/api/auth/login').flush(tokens('new', 'ann'));
    store.refresh().subscribe();
    http.expectOne('/api/auth/refresh').flush(tokens('renewed', 'ann'));

    expect(store.accessToken()).toBe('renewed');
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

  it('does not log in from the cookie after a failed logout, until the next login', async () => {
    store.logout().subscribe();
    http
      .expectOne('/api/auth/logout')
      .flush({}, { status: 500, statusText: 'Server Error' });

    // A reload creates a new store; the marker lives in web storage.
    await store.restore();
    http.expectNone('/api/auth/refresh');
    expect(store.isLoggedIn()).toBe(false);

    store.login({ email: 'tom@example.com', password: 'secret' }).subscribe();
    http.expectOne('/api/auth/login').flush(tokens('abc'));
    const restored = store.restore();
    http.expectOne('/api/auth/refresh').flush(tokens('def'));
    await restored;
    expect(store.accessToken()).toBe('def');
  });

  it('does not let a refresh that was on its way during logout restore the session', () => {
    store.login({ email: 'tom@example.com', password: 'secret' }).subscribe();
    http.expectOne('/api/auth/login').flush(tokens('abc'));

    let late: string | undefined;
    let failed = false;
    store.refresh().subscribe({
      next: (token) => (late = token),
      error: () => (failed = true),
    });
    const refresh = http.expectOne('/api/auth/refresh');
    store.logout().subscribe();
    http.expectOne('/api/auth/logout').flush(null, {
      status: 204,
      statusText: 'No Content',
    });
    refresh.flush(tokens('late'));

    expect(late).toBeUndefined();
    expect(failed).toBe(true);
    expect(store.isLoggedIn()).toBe(false);
  });

  it('starts a new refresh after logout instead of reusing an older one', () => {
    store.refresh().subscribe({ error: () => undefined });
    const old = http.expectOne('/api/auth/refresh');
    store.logout().subscribe();
    http.expectOne('/api/auth/logout').flush(null, {
      status: 204,
      statusText: 'No Content',
    });

    store.refresh().subscribe();
    http.expectOne('/api/auth/refresh').flush(tokens('fresh'));
    old.flush({}, unauthorized);

    expect(store.accessToken()).toBe('fresh');
  });

  it('tells the person when the server could not end the session', () => {
    const notifications = TestBed.inject(NotificationService);
    store.logout().subscribe();
    http
      .expectOne('/api/auth/logout')
      .flush({}, { status: 500, statusText: 'Server Error' });

    expect(notifications.notifications()).toHaveLength(1);
  });

  it('does not log in from the cookie when web storage cannot be read', async () => {
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('blocked');
    });
    await store.restore();

    http.expectNone('/api/auth/refresh');
    expect(store.isLoggedIn()).toBe(false);
  });

  it('still logs out locally and warns when web storage cannot be written', () => {
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('blocked');
    });
    store.logout().subscribe();
    http
      .expectOne('/api/auth/logout')
      .flush({}, { status: 500, statusText: 'Server Error' });

    expect(store.isLoggedIn()).toBe(false);
    expect(
      TestBed.inject(NotificationService).notifications()[0].message,
    ).toContain('cannot remember');
  });
});
