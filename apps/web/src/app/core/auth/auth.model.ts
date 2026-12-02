/** The query parameter that remembers the page a logged-out person wanted. */
export const RETURN_URL_PARAM = 'returnUrl';

/** Calls under this path are about the login session itself: they never carry the access token. */
export const AUTH_API_PATH = '/api/auth/';

/** Where a person lands after logging in when no page was remembered. */
export const DEFAULT_PAGE = '/cards';
