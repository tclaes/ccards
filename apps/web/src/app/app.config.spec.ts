import { HttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
} from '@angular/common/http/testing';
import { ApplicationInitStatus } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { appConfig } from './app.config';
import { AuthStore } from '@core/auth/auth.store';
import { NotificationService } from '@core/notification/notification.service';

describe('appConfig', () => {
  // A logged-out marker left in web storage by another test would stop the restore.
  beforeEach(() => localStorage.clear());

  it('tries to restore the session from the refresh cookie on start', async () => {
    TestBed.configureTestingModule({
      providers: [...appConfig.providers, provideHttpClientTesting()],
    });
    const initialized = TestBed.inject(ApplicationInitStatus).donePromise;
    TestBed.inject(HttpTestingController)
      .expectOne('/api/auth/refresh')
      .flush({
        accessToken: 'abc',
        tokenType: 'Bearer',
        expiresIn: 900,
        userId: 'tom',
      });
    await initialized;

    expect(TestBed.inject(AuthStore).isLoggedIn()).toBe(true);
  });

  it('shows a notification when an HTTP call fails', () => {
    TestBed.configureTestingModule({
      providers: [...appConfig.providers, provideHttpClientTesting()],
    });
    TestBed.inject(HttpClient)
      .get('/api/cards')
      .subscribe({ error: () => undefined });
    TestBed.inject(HttpTestingController)
      .expectOne('/api/cards')
      .flush(
        { title: 'Not Found', status: 404, detail: 'No such card' },
        { status: 404, statusText: 'Not Found' },
      );

    expect(
      TestBed.inject(NotificationService)
        .notifications()
        .map((n) => n.message),
    ).toEqual(['No such card']);
  });
});
