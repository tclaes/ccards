import {
  HttpClient,
  provideHttpClient,
  withInterceptors,
} from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
} from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideApi } from '@ccards/api-client';
import { Router, provideRouter } from '@angular/router';
import { errorInterceptor } from '../http/error.interceptor';
import { NotificationService } from '../notification/notification.service';
import { authInterceptor } from './auth.interceptor';
import { AuthStore } from './auth.store';

describe('authInterceptor', () => {
  let client: HttpClient;
  let http: HttpTestingController;
  let store: AuthStore;
  let router: Router;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(
          withInterceptors([errorInterceptor, authInterceptor]),
        ),
        provideHttpClientTesting(),
        provideApi(''),
      ],
    });
    client = TestBed.inject(HttpClient);
    http = TestBed.inject(HttpTestingController);
    store = TestBed.inject(AuthStore);
    router = TestBed.inject(Router);
    vi.spyOn(router, 'navigate').mockResolvedValue(true);
  });

  const tokens = (accessToken: string, userId = 'tom') => ({
    accessToken,
    userId,
    tokenType: 'Bearer',
    expiresIn: 900,
  });
  const unauthorized = { status: 401, statusText: 'Unauthorized' };
  const problem = { title: 'Unauthorized', status: 401 };

  function logIn(token = 'old'): void {
    store.login({ email: 'tom@example.com', password: 'secret' }).subscribe();
    http.expectOne('/api/auth/login').flush(tokens(token));
  }

  it('sends the access token on API calls', () => {
    logIn();
    client.get('/api/cards').subscribe();

    expect(
      http.expectOne('/api/cards').request.headers.get('Authorization'),
    ).toBe('Bearer old');
  });

  it('sends nothing extra while logged out', () => {
    client.get('/api/cards').subscribe();

    expect(
      http.expectOne('/api/cards').request.headers.has('Authorization'),
    ).toBe(false);
  });

  it('sends no token on the auth calls', () => {
    logIn();
    client.post('/api/auth/verify-email', {}).subscribe();

    expect(
      http
        .expectOne('/api/auth/verify-email')
        .request.headers.has('Authorization'),
    ).toBe(false);
  });

  it('renews the token on a 401 and repeats the call without the caller noticing', () => {
    logIn();
    const received: unknown[] = [];
    client.get('/api/cards').subscribe((body) => received.push(body));

    http.expectOne('/api/cards').flush(problem, unauthorized);
    http.expectOne('/api/auth/refresh').flush(tokens('new'));
    const repeated = http.expectOne('/api/cards');
    expect(repeated.request.headers.get('Authorization')).toBe('Bearer new');
    repeated.flush({ ok: true });

    expect(received).toEqual([{ ok: true }]);
    expect(TestBed.inject(NotificationService).notifications()).toEqual([]);
  });

  it('shares one refresh between calls that fail together', () => {
    logIn();
    for (const url of ['/api/a', '/api/b', '/api/c']) {
      client.get(url).subscribe();
    }
    for (const url of ['/api/a', '/api/b', '/api/c']) {
      http.expectOne(url).flush(problem, unauthorized);
    }

    http.expectOne('/api/auth/refresh').flush(tokens('new'));
    for (const url of ['/api/a', '/api/b', '/api/c']) {
      expect(http.expectOne(url).request.headers.get('Authorization')).toBe(
        'Bearer new',
      );
    }
  });

  it('repeats a call that was refused with an older token without refreshing again', () => {
    logIn();
    for (const url of ['/api/a', '/api/b']) client.get(url).subscribe();
    http.expectOne('/api/a').flush(problem, unauthorized);
    http.expectOne('/api/auth/refresh').flush(tokens('new'));
    http.expectOne('/api/a');
    // The refresh is over by the time the answer for the second call arrives.
    http.expectOne('/api/b').flush(problem, unauthorized);

    http.expectNone('/api/auth/refresh');
    expect(http.expectOne('/api/b').request.headers.get('Authorization')).toBe(
      'Bearer new',
    );
  });

  it('ends the session and goes to the login page when the refresh fails', () => {
    logIn();
    let status: number | undefined;
    client.get('/api/cards').subscribe({ error: (e) => (status = e.status) });

    http.expectOne('/api/cards').flush(problem, unauthorized);
    http.expectOne('/api/auth/refresh').flush({}, unauthorized);

    expect(status).toBe(401);
    expect(store.isLoggedIn()).toBe(false);
    expect(router.navigate).toHaveBeenCalledWith(['/login'], {
      queryParams: { returnUrl: router.url },
    });
  });

  it('never repeats a call with the token of another account', () => {
    logIn();
    const statuses: number[] = [];
    for (const url of ['/api/a', '/api/b']) {
      client.get(url).subscribe({ error: (e) => statuses.push(e.status) });
    }

    http.expectOne('/api/a').flush(problem, unauthorized);
    http.expectOne('/api/auth/refresh').flush(tokens('of-ann', 'ann'));
    // Refused after the switch was noticed: a new refresh would log this tab in as Ann.
    http.expectOne('/api/b').flush(problem, unauthorized);

    http.verify();
    expect(statuses).toEqual([401, 401]);
    expect(store.isLoggedIn()).toBe(false);
    expect(router.navigate).toHaveBeenCalledExactlyOnceWith(['/login'], {
      queryParams: { returnUrl: router.url },
    });
  });

  it('does not repeat a call for someone who logged in since', () => {
    logIn();
    let status: number | undefined;
    client.get('/api/a').subscribe({ error: (e) => (status = e.status) });
    const call = http.expectOne('/api/a');
    store.login({ email: 'ann@example.com', password: 'secret' }).subscribe();
    http.expectOne('/api/auth/login').flush(tokens('of-ann', 'ann'));
    call.flush(problem, unauthorized);

    http.verify();
    expect(status).toBe(401);
    expect(store.accessToken()).toBe('of-ann');
  });

  it('does not refresh a second time when the repeated call is also refused', () => {
    logIn();
    let status: number | undefined;
    client.get('/api/cards').subscribe({ error: (e) => (status = e.status) });

    http.expectOne('/api/cards').flush(problem, unauthorized);
    http.expectOne('/api/auth/refresh').flush(tokens('new'));
    http.expectOne('/api/cards').flush(problem, unauthorized);

    expect(status).toBe(401);
    http.expectNone('/api/auth/refresh');
  });

  it('passes other errors on without a refresh', () => {
    logIn();
    let status: number | undefined;
    client.get('/api/cards/1').subscribe({ error: (e) => (status = e.status) });

    http
      .expectOne('/api/cards/1')
      .flush(
        { title: 'Not Found', status: 404 },
        { status: 404, statusText: 'Not Found' },
      );

    expect(status).toBe(404);
    http.expectNone('/api/auth/refresh');
  });
});
