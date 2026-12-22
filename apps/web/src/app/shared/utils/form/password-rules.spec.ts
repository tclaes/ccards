import { passwordError } from './password-rules';

describe('passwordError', () => {
  it('accepts a long password with a letter and a digit', () => {
    expect(passwordError('correct horse 42')).toBeUndefined();
  });

  it('counts any decimal digit, as the API does', () => {
    expect(passwordError('abcdefghijk\u0661')).toBeUndefined();
  });

  it('asks for 12 characters', () => {
    expect(passwordError('short1')).toContain('at least 12 characters');
  });

  it('asks for a digit', () => {
    expect(passwordError('only letters here')).toContain('one digit');
  });
});
