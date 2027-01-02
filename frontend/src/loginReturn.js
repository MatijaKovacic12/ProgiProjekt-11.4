const PATH_KEY = 'loginReturnPath';
const PENDING_KEY = 'loginPending';

export function rememberLoginOrigin() {
  const { pathname, search } = window.location;
  if (pathname === '/login') return;

  if (pathname.startsWith('/tours/') || pathname === '/my-bookings') {
    sessionStorage.setItem(PATH_KEY, pathname + search);
  } else {
    sessionStorage.removeItem(PATH_KEY);
  }
}

export function markLoginStarted() {
  sessionStorage.setItem(PENDING_KEY, 'true');
}

export function clearLoginPending() {
  sessionStorage.removeItem(PENDING_KEY);
}

export function clearLoginReturn() {
  sessionStorage.removeItem(PATH_KEY);
  clearLoginPending();
}

export function takeLoginReturnPath() {
  const path = sessionStorage.getItem(PENDING_KEY) ? sessionStorage.getItem(PATH_KEY) : null;
  clearLoginReturn();
  return path;
}
