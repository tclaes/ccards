import { ComponentFixture, TestBed } from '@angular/core/testing';
import { CheckoutBarcode } from './checkout-barcode';

describe('CheckoutBarcode', () => {
  let fixture: ComponentFixture<CheckoutBarcode>;
  let el: HTMLElement;

  beforeEach(() => {
    fixture = TestBed.createComponent(CheckoutBarcode);
    fixture.componentRef.setInput('src', '/api/cards/1/barcode?format=svg');
    fixture.componentRef.setInput('number', '5412345678900');
    fixture.componentRef.setInput('name', 'Clubkaart');
    fixture.detectChanges();
    el = fixture.nativeElement as HTMLElement;
  });

  it('shows the barcode image and the number', () => {
    const img = el.querySelector('img');
    expect(img?.getAttribute('src')).toBe('/api/cards/1/barcode?format=svg');
    expect(img?.getAttribute('alt')).toBe('Barcode of Clubkaart');
    expect(el.querySelector('.number')?.textContent).toBe('5412345678900');
  });

  it('forces the light scheme so the frame stays white', () => {
    expect(el.getAttribute('data-theme')).toBe('light');
  });

  it('keeps the number readable and explains when the image fails', () => {
    el.querySelector('img')?.dispatchEvent(new Event('error'));
    fixture.detectChanges();
    expect(el.querySelector('img')).toBeNull();
    expect(el.querySelector('[role="alert"]')?.textContent).toContain(
      'could not be shown',
    );
    expect(el.querySelector('.number')?.textContent).toBe('5412345678900');
  });

  it('shows only the number while the image is still loading', () => {
    fixture.componentRef.setInput('src', undefined);
    fixture.detectChanges();
    expect(el.querySelector('img')).toBeNull();
    expect(el.querySelector('[role="alert"]')).toBeNull();
    expect(el.querySelector('.number')?.textContent).toBe('5412345678900');
  });

  it('explains when the image could not be loaded', () => {
    fixture.componentRef.setInput('src', undefined);
    fixture.componentRef.setInput('failed', true);
    fixture.detectChanges();
    expect(el.querySelector('[role="alert"]')?.textContent).toContain(
      'could not be shown',
    );
  });

  it('offers a retry after a failure and shows the image again', () => {
    let retries = 0;
    fixture.componentInstance.retried.subscribe(() => retries++);
    el.querySelector('img')?.dispatchEvent(new Event('error'));
    fixture.detectChanges();

    el.querySelector('button')?.click();
    fixture.detectChanges();

    expect(retries).toBe(1);
    expect(el.querySelector('img')).not.toBeNull();
  });
});
