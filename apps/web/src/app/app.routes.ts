import { Route } from '@angular/router';
import { authGuard, guestGuard } from '@core/auth/auth.guards';

export const appRoutes: Route[] = [
  { path: '', pathMatch: 'full', redirectTo: 'cards' },
  {
    path: 'login',
    canActivate: [guestGuard],
    loadComponent: () =>
      import('./features/account/login/login-page').then((m) => m.LoginPage),
  },
  {
    path: 'register',
    canActivate: [guestGuard],
    loadComponent: () =>
      import('./features/account/register/register-page').then(
        (m) => m.RegisterPage,
      ),
  },
  {
    path: 'verify-email',
    loadComponent: () =>
      import('./features/account/verify-email/verify-email-page').then(
        (m) => m.VerifyEmailPage,
      ),
  },
  {
    path: 'forgot-password',
    canActivate: [guestGuard],
    loadComponent: () =>
      import('./features/account/reset-password/forgot-password-page').then(
        (m) => m.ForgotPasswordPage,
      ),
  },
  {
    path: 'reset-password',
    loadComponent: () =>
      import('./features/account/reset-password/reset-password-page').then(
        (m) => m.ResetPasswordPage,
      ),
  },
  {
    path: 'cards',
    canActivate: [authGuard],
    children: [
      {
        path: 'new',
        loadComponent: () =>
          import('./features/cards/card-form/card-form-page').then(
            (m) => m.CardFormPage,
          ),
      },
      {
        path: ':id/edit',
        loadComponent: () =>
          import('./features/cards/card-form/card-form-page').then(
            (m) => m.CardFormPage,
          ),
      },
      {
        path: ':id',
        loadComponent: () =>
          import('./features/cards/checkout/checkout-page').then(
            (m) => m.CheckoutPage,
          ),
      },
      {
        path: '',
        loadComponent: () =>
          import('./features/cards/cards-page/cards-page').then(
            (m) => m.CardsPage,
          ),
      },
    ],
  },
  { path: '**', redirectTo: 'cards' },
];
