import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, finalize, map, shareReplay, tap } from 'rxjs';
import { environment } from '../../environments/environment';
import { RoleName, SessionResponse, SessionUser } from './models';

interface Session {
  expiresAt: string;
  user: SessionUser;
}

const STORAGE_KEY = 'fleet.session';
/** Refresh the session when it has less than this left. */
const REFRESH_WINDOW_MS = 2 * 60 * 1000;

export interface RegisterRequest {
  companyName: string;
  fullName: string;
  email: string;
  username: string;
  password: string;
  phone?: string | null;
}

/**
 * Session state. The JWT itself lives in an HttpOnly cookie set by the server, so this service
 * (and any script on the page) never sees it; we only keep the expiry time and the minimal profile.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);

  private readonly session = signal<Session | null>(this.restore());
  private refreshing$: Observable<SessionResponse> | null = null;

  readonly user = computed(() => this.session()?.user ?? null);
  readonly roles = computed(() => this.user()?.roles ?? []);
  readonly mustChangePassword = computed(() => !!this.user()?.mustChangePassword);

  isAuthenticated(): boolean {
    const session = this.session();
    return !!session && new Date(session.expiresAt).getTime() > Date.now();
  }

  hasAnyRole(roles: readonly (RoleName | string)[] | undefined | null): boolean {
    if (!roles || roles.length === 0) {
      return true;
    }
    const mine = this.roles();
    return roles.some(role => mine.includes(role as RoleName));
  }

  login(username: string, password: string): Observable<SessionUser> {
    return this.http.post<SessionResponse>(`${environment.apiUrl}/auth/login`, { username, password })
      .pipe(tap(response => this.store(response)), map(response => response.user));
  }

  /** New company sign-up; the person becomes its manager and is signed in. */
  register(request: RegisterRequest): Observable<SessionUser> {
    return this.http.post<SessionResponse>(`${environment.apiUrl}/auth/register`, request)
      .pipe(tap(response => this.store(response)), map(response => response.user));
  }

  shouldRefresh(): boolean {
    const session = this.session();
    if (!session) {
      return false;
    }
    const remaining = new Date(session.expiresAt).getTime() - Date.now();
    return remaining > 0 && remaining < REFRESH_WINDOW_MS;
  }

  /** One shared refresh call, however many requests are waiting for it. */
  refresh(): Observable<SessionResponse> {
    if (!this.refreshing$) {
      this.refreshing$ = this.http.post<SessionResponse>(`${environment.apiUrl}/auth/refresh`, {}).pipe(
        tap(response => this.store(response)),
        finalize(() => (this.refreshing$ = null)),
        shareReplay(1)
      );
    }
    return this.refreshing$;
  }

  changePassword(currentPassword: string, newPassword: string): Observable<SessionUser> {
    return this.http.post<SessionResponse>(`${environment.apiUrl}/auth/change-password`, { currentPassword, newPassword })
      .pipe(tap(response => this.store(response)), map(response => response.user));
  }

  /** The server rejected a call because the temporary password was not changed yet. */
  requirePasswordChange(): void {
    const user = this.user();
    if (user && !user.mustChangePassword) {
      this.updateUser({ ...user, mustChangePassword: true });
    }
    this.router.navigate(['/profile']);
  }

  homeUrl(): string {
    return this.mustChangePassword() ? '/profile' : '/dashboard';
  }

  updateUser(user: SessionUser): void {
    const session = this.session();
    if (session) {
      this.persist({ ...session, user });
    }
  }

  /** Clears the local session and asks the server to delete the auth cookie. */
  logout(reason?: 'expired' | 'updated'): void {
    const hadSession = !!this.session();
    this.session.set(null);
    try {
      localStorage.removeItem(STORAGE_KEY);
    } catch {
      /* storage unavailable */
    }
    if (hadSession) {
      this.http.post(`${environment.apiUrl}/auth/logout`, {}).subscribe({ error: () => undefined });
    }
    this.router.navigate(['/login'], reason ? { queryParams: { reason } } : {});
  }

  private store(response: SessionResponse): void {
    this.persist({ expiresAt: response.expiresAt, user: response.user });
  }

  private persist(session: Session): void {
    this.session.set(session);
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(session));
    } catch {
      /* storage unavailable: session lives in memory only */
    }
  }

  private restore(): Session | null {
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      if (!raw) {
        return null;
      }
      const session = JSON.parse(raw) as Session;
      if (!session.user || !Array.isArray(session.user.roles)) {
        localStorage.removeItem(STORAGE_KEY);
        return null;
      }
      return new Date(session.expiresAt).getTime() > Date.now() ? session : null;
    } catch {
      return null;
    }
  }
}
