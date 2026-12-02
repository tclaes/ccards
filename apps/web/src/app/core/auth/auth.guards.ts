import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { DEFAULT_PAGE, RETURN_URL_PARAM } from './auth.model';
import { AuthStore } from './auth.store';

/** Lets a logged-in person through; anyone else goes to the login page and returns afterwards. */
export const authGuard: CanActivateFn = (_route, state) =>
  inject(AuthStore).isLoggedIn() ||
  inject(Router).createUrlTree(['/login'], {
    queryParams: { [RETURN_URL_PARAM]: state.url },
  });

/** For the login and registration pages: a logged-in person has no use for them. */
export const guestGuard: CanActivateFn = () =>
  !inject(AuthStore).isLoggedIn() ||
  inject(Router).createUrlTree([DEFAULT_PAGE]);
