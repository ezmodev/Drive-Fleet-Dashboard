import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from './auth.service';
import { ToastService } from './toast.service';

/** Only signed-in users; others go to the login page. */
export const authGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  return auth.isAuthenticated() ? true : inject(Router).createUrlTree(['/login']);
};

/** Routes declare `data: { roles: [...] }`; the backend enforces the same rules with @PreAuthorize. */
export const roleGuard: CanActivateFn = route => {
  const auth = inject(AuthService);
  const roles = route.data['roles'] as string[] | undefined;
  if (auth.hasAnyRole(roles)) {
    return true;
  }
  inject(ToastService).error('ERRORS.FORBIDDEN');
  return inject(Router).createUrlTree([auth.homeUrl()]);
};

/** Keeps signed-in users away from the login page. */
export const guestGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  return auth.isAuthenticated() ? inject(Router).createUrlTree([auth.homeUrl()]) : true;
};
