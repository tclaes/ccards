/** The API's password rules that can be checked without a round trip; the API stays the authority. */
const MIN_PASSWORD_LENGTH = 12;

export function passwordError(password: string): string | undefined {
  if (password.length < MIN_PASSWORD_LENGTH) {
    return `Password needs at least ${MIN_PASSWORD_LENGTH} characters`;
  }
  if (!/\p{L}/u.test(password) || !/\p{Nd}/u.test(password)) {
    return 'Password needs at least one letter and one digit';
  }
  return undefined;
}
