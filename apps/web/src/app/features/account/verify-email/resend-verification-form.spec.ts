import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ResendVerificationForm } from './resend-verification-form';

describe('ResendVerificationForm', () => {
  let fixture: ComponentFixture<ResendVerificationForm>;
  let el: HTMLElement;
  let requested: ReturnType<typeof vi.fn<(email: string) => void>>;

  beforeEach(async () => {
    fixture = TestBed.createComponent(ResendVerificationForm);
    el = fixture.nativeElement as HTMLElement;
    requested = vi.fn<(email: string) => void>();
    fixture.componentInstance.requested.subscribe(requested);
    await fixture.whenStable();
  });

  const input = () => el.querySelector('input') as HTMLInputElement;

  async function submitWith(value: string): Promise<void> {
    input().value = value;
    input().dispatchEvent(new Event('input'));
    el.querySelector('form')?.dispatchEvent(new Event('submit'));
    await fixture.whenStable();
  }

  it('is an e-mail field with autofill', () => {
    expect(input().type).toBe('email');
    expect(input().getAttribute('autocomplete')).toBe('email');
  });

  it('requires an address and sends nothing without one', async () => {
    await submitWith('');

    expect(el.textContent).toContain('E-mail address is required');
    expect(requested).not.toHaveBeenCalled();
  });

  it('rejects a malformed address', async () => {
    await submitWith('not-an-email');

    expect(el.textContent).toContain('Enter a valid e-mail address');
    expect(requested).not.toHaveBeenCalled();
  });

  it('emits the trimmed address', async () => {
    await submitWith(' tom@example.com ');

    expect(requested).toHaveBeenCalledExactlyOnceWith('tom@example.com');
  });

  it('blocks a second submit while sending', async () => {
    fixture.componentRef.setInput('sending', true);
    await fixture.whenStable();

    expect(el.querySelector('button')?.disabled).toBe(true);
  });
});
