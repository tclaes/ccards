/** What the verification page shows. */
export const VERIFY_VIEW = {
  verifying: 'verifying',
  verified: 'verified',
  /** The link has no token, or the API rejected it (unknown, expired, used). */
  invalid: 'invalid',
  /** The API could not be reached or failed; trying again may work. */
  failed: 'failed',
} as const;

export type VerifyView = (typeof VERIFY_VIEW)[keyof typeof VERIFY_VIEW];

/** Where a request for a new link stands. */
export const RESEND_STATE = {
  idle: 'idle',
  sending: 'sending',
  sent: 'sent',
} as const;

export type ResendState = (typeof RESEND_STATE)[keyof typeof RESEND_STATE];
