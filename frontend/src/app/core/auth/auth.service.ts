import { HttpClient, HttpContext } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, catchError, finalize, firstValueFrom, map, of, shareReplay } from 'rxjs';
import { environment } from '../../../environments/environment';
import { ToastService } from '../../shared/toast/toast.service';
import { SKIP_AUTH, SKIP_ERROR_TOAST } from '../http/http-context';
import { AuthResponse, LoginRequest, RegisterRequest } from '../models/auth.model';
import { User, UserRole } from '../models/user.model';

/**
 * Session state for the whole app.
 *
 * - Access token: kept in memory only (a signal). Not in localStorage, so injected scripts cannot
 *   read it from storage, and it disappears when the tab closes.
 * - Refresh token: an HttpOnly cookie set by core-service. JavaScript never sees it; the browser
 *   sends it automatically to /api/v1/auth/* only.
 * - Page reload: memory is wiped, so the app calls /auth/refresh at startup to get a new access token.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly toast = inject(ToastService);
  private readonly baseUrl = `${environment.apiBaseUrl}/auth`;

  private readonly accessTokenState = signal<string | null>(null);
  private readonly expiresAtState = signal<number | null>(null);
  private readonly userState = signal<User | null>(null);

  readonly currentUser = this.userState.asReadonly();
  readonly accessTokenExpiresAt = this.expiresAtState.asReadonly();
  readonly isAuthenticated = computed(() => this.userState() !== null);
  readonly isAdmin = computed(() => this.userState()?.role === 'ADMIN');

  /** One shared refresh call, however many requests hit 401 at the same moment. */
  private refreshInFlight: Observable<string> | null = null;

  accessToken(): string | null {
    return this.accessTokenState();
  }

  login(request: LoginRequest): Observable<User> {
    return this.http
      .post<AuthResponse>(`${this.baseUrl}/login`, request, authCallOptions())
      .pipe(map((response) => this.startSession(response)));
  }

  register(request: RegisterRequest): Observable<User> {
    return this.http
      .post<AuthResponse>(`${this.baseUrl}/register`, request, authCallOptions())
      .pipe(map((response) => this.startSession(response)));
  }

  refreshAccessToken(): Observable<string> {
    if (!this.refreshInFlight) {
      this.refreshInFlight = this.http.post<AuthResponse>(`${this.baseUrl}/refresh`, null, authCallOptions()).pipe(
        map((response) => {
          this.startSession(response);
          return response.accessToken;
        }),
        finalize(() => {
          this.refreshInFlight = null;
        }),
        shareReplay({ bufferSize: 1, refCount: false }),
      );
    }
    return this.refreshInFlight;
  }

  /** Runs once before the first route renders (see app.config.ts). Never rejects. */
  restoreSession(): Promise<void> {
    return firstValueFrom(
      this.refreshAccessToken().pipe(
        map(() => undefined),
        catchError(() => of(undefined)),
      ),
    );
  }

  logout(): void {
    this.http
      .post<void>(`${this.baseUrl}/logout`, null, authCallOptions())
      .pipe(catchError(() => of(null)))
      .subscribe();
    this.clearSession();
    void this.router.navigateByUrl('/login');
  }

  /** Called when a refresh fails mid-session (token reused, revoked, expired, account disabled). */
  expireSession(): void {
    if (!this.isAuthenticated()) {
      return;
    }
    const returnUrl = this.router.url;
    this.clearSession();
    this.toast.info('Your session has ended. Please sign in again.');
    void this.router.navigate(['/login'], { queryParams: { returnUrl } });
  }

  hasAnyRole(roles: readonly UserRole[]): boolean {
    const user = this.userState();
    return user !== null && roles.includes(user.role);
  }

  private startSession(response: AuthResponse): User {
    this.accessTokenState.set(response.accessToken);
    this.expiresAtState.set(Date.now() + response.expiresIn * 1000);
    this.userState.set(response.user);
    return response.user;
  }

  private clearSession(): void {
    this.accessTokenState.set(null);
    this.expiresAtState.set(null);
    this.userState.set(null);
  }
}

/** withCredentials sends/receives the refresh cookie; auth calls handle their own errors. */
function authCallOptions(): { withCredentials: boolean; context: HttpContext } {
  return {
    withCredentials: true,
    context: new HttpContext().set(SKIP_AUTH, true).set(SKIP_ERROR_TOAST, true),
  };
}
