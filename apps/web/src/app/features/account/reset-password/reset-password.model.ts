/** Where a request for a reset link stands. */
export const FORGOT_STATE = {
  idle: 'idle',
  sending: 'sending',
  sent: 'sent',
} as const;

export type ForgotState = (typeof FORGOT_STATE)[keyof typeof FORGOT_STATE];

/** What the reset page shows. */
export const RESET_VIEW = {
  form: 'form',
  done: 'done',
  /** The link has no token, or the API rejected it (unknown, expired, used). */
  invalid: 'invalid',
} as const;

export type ResetView = (typeof RESET_VIEW)[keyof typeof RESET_VIEW];
