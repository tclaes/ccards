import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import {
  ActivatedRouteSnapshot,
  Router,
  RouterStateSnapshot,
  UrlTree,
} from '@angular/router';
import { provideRouter } from '@angular/router';
import { authGuard, guestGuard } from './auth.guards';
import { AuthStore } from './auth.store';

describe('route guards', () => {
  const loggedIn = signal(false);

  beforeEach(() => {
    loggedIn.set(false);
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: AuthStore, useValue: { isLoggedIn: loggedIn } },
      ],
    });
  });

  const run = (guard: typeof authGuard, url: string) =>
    TestBed.runInInjectionContext(() =>
      guard({} as ActivatedRouteSnapshot, { url } as RouterStateSnapshot),
    );

  const serialize = (result: unknown) =>
    TestBed.inject(Router).serializeUrl(result as UrlTree);

  it('sends a logged-out visitor to the login page and remembers the page', () => {
    expect(serialize(run(authGuard, '/cards/new'))).toBe(
      '/login?returnUrl=%2Fcards%2Fnew',
    );
  });

  it('lets a logged-in person through', () => {
    loggedIn.set(true);

    expect(run(authGuard, '/cards')).toBe(true);
  });

  it('keeps a logged-in person away from the guest pages', () => {
    loggedIn.set(true);

    expect(serialize(run(guestGuard, '/login'))).toBe('/cards');
  });

  it('lets a guest see the guest pages', () => {
    expect(run(guestGuard, '/login')).toBe(true);
  });
});
