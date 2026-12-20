import { HttpErrorResponse, HttpInterceptorFn, HttpRequest } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, of, switchMap, throwError } from 'rxjs';
import { environment } from '../../environments/environment';
import { AuthService } from './auth.service';
import { LanguageService } from './language.service';
import { ToastService } from './toast.service';
import { serverMessageKey } from './server-messages';

const PUBLIC_CALLS = ['/auth/login', '/auth/logout', '/auth/register'];

/**
 * Sends the auth cookie and language with API calls, refreshes the session shortly before it expires,
 * and turns auth failures into a redirect to the login page.
 */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  if (!req.url.startsWith(environment.apiUrl)) {
    return next(req);
  }
  const auth = inject(AuthService);
  const language = inject(LanguageService);
  const toast = inject(ToastService);

  const path = req.url.substring(environment.apiUrl.length);
  const isPublic = PUBLIC_CALLS.some(prefix => path.startsWith(prefix));
  const isRefresh = path.startsWith('/auth/refresh');

  const decorate = (request: HttpRequest<unknown>): HttpRequest<unknown> => {
    // The auth cookie is HttpOnly: we only ask the browser to send it (withCredentials) and add
    // the anti-CSRF header the server requires for cookie-authenticated writes.
    const headers = request.headers
      .set('Accept-Language', language.lang())
      .set('X-Requested-With', 'XMLHttpRequest');
    return request.clone({ headers, withCredentials: true });
  };

  const send$ = !isPublic && !isRefresh && auth.shouldRefresh()
    ? auth.refresh().pipe(catchError(() => of(null)), switchMap(() => next(decorate(req))))
    : next(decorate(req));

  return send$.pipe(catchError((error: HttpErrorResponse) => {
    const message = (error.error as { message?: string } | null)?.message;
    if (error.status === 401 && !isPublic) {
      // a new version was deployed: every session ends and users sign in again
      const updated = message === 'SESSION_ENDED_BY_UPDATE';
      if (auth.user()) {
        toast.info(updated ? 'AUTH.UPDATED_SIGN_IN' : 'AUTH.SESSION_EXPIRED');
      }
      auth.logout(updated ? 'updated' : 'expired');
    } else if (error.status === 403 && message === 'PASSWORD_CHANGE_REQUIRED') {
      auth.requirePasswordChange();
    } else if (error.status === 403 && !isPublic && !message?.match(/^[A-Z_]+$/)) {
      toast.error('ERRORS.FORBIDDEN');
    } else if (error.status === 0) {
      toast.error('ERRORS.NETWORK');
    } else if (error.status >= 500) {
      toast.error(message ? serverMessageKey(message) : 'ERRORS.SERVER');
    }
    return throwError(() => error);
  }));
};
