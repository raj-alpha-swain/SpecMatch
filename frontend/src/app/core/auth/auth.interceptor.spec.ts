import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { AuthResponse } from '../models/auth.model';
import { authInterceptor } from './auth.interceptor';
import { AuthService } from './auth.service';

const user = {
  id: 1,
  email: 'raj@acme.test',
  fullName: 'Raj Sharma',
  role: 'ADMIN' as const,
  status: 'ACTIVE' as const,
  phone: null,
  organizationId: 7,
  organizationName: 'Acme',
  lastLoginAt: null,
  createdAt: '2026-12-01T10:00:00Z',
};

function authResponse(token: string): AuthResponse {
  return { accessToken: token, tokenType: 'Bearer', expiresIn: 900, user };
}

describe('authInterceptor', () => {
  let http: HttpClient;
  let backend: HttpTestingController;
  let auth: AuthService;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([{ path: 'login', children: [] }]),
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpClient);
    backend = TestBed.inject(HttpTestingController);
    auth = TestBed.inject(AuthService);

    const login = firstValueFrom(auth.login({ email: 'raj@acme.test', password: 'x' }));
    backend.expectOne('/api/v1/auth/login').flush(authResponse('token-1'));
    await login;
  });

  afterEach(() => backend.verify());

  it('attaches the access token to API calls but not to auth calls', () => {
    http.get('/api/v1/users/me').subscribe();
    const request = backend.expectOne('/api/v1/users/me');
    expect(request.request.headers.get('Authorization')).toBe('Bearer token-1');
    request.flush(user);
  });

  it('refreshes once on 401 and replays the request with the new token', async () => {
    const result = firstValueFrom(http.get('/api/v1/users/me'));

    backend.expectOne('/api/v1/users/me').flush(null, { status: 401, statusText: 'Unauthorized' });
    const refresh = backend.expectOne('/api/v1/auth/refresh');
    expect(refresh.request.headers.has('Authorization')).toBe(false);
    expect(refresh.request.withCredentials).toBe(true);
    refresh.flush(authResponse('token-2'));

    const retried = backend.expectOne('/api/v1/users/me');
    expect(retried.request.headers.get('Authorization')).toBe('Bearer token-2');
    retried.flush(user);

    await expect(result).resolves.toEqual(user);
  });

  it('shares one refresh between concurrent 401s', () => {
    http.get('/api/v1/users/me').subscribe();
    http.get('/api/v1/users').subscribe();

    backend.expectOne('/api/v1/users/me').flush(null, { status: 401, statusText: 'Unauthorized' });
    backend.expectOne('/api/v1/users').flush(null, { status: 401, statusText: 'Unauthorized' });

    backend.expectOne('/api/v1/auth/refresh').flush(authResponse('token-2'));
    backend.expectOne('/api/v1/users/me').flush(user);
    backend.expectOne('/api/v1/users').flush({});
  });

  it('ends the session when the refresh fails', async () => {
    const result = firstValueFrom(http.get('/api/v1/users/me'));

    backend.expectOne('/api/v1/users/me').flush(null, { status: 401, statusText: 'Unauthorized' });
    backend.expectOne('/api/v1/auth/refresh').flush(null, { status: 401, statusText: 'Unauthorized' });

    await expect(result).rejects.toBeTruthy();
    expect(auth.isAuthenticated()).toBe(false);
    expect(auth.accessToken()).toBeNull();
  });
});
