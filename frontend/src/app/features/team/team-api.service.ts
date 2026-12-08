import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { environment } from '../../../environments/environment';
import { quietRequest } from '../../core/http/http-context';
import { Page } from '../../core/models/page.model';
import { User, UserRole, UserStatus } from '../../core/models/user.model';

export type MemberSortField = 'fullName' | 'role' | 'status' | 'lastLoginAt' | 'createdAt';

export interface MemberQuery {
  search: string;
  role: UserRole | '';
  page: number;
  size: number;
  sortField: MemberSortField;
  sortDirection: 'asc' | 'desc';
}

export interface CreateMemberRequest {
  fullName: string;
  email: string;
  role: UserRole;
  password: string;
  phone: string | null;
}

@Injectable({ providedIn: 'root' })
export class TeamApiService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiBaseUrl}/users`;

  list(query: MemberQuery): Observable<Page<User>> {
    let params = new HttpParams()
      .set('page', query.page)
      .set('size', query.size)
      .set('sort', `${query.sortField},${query.sortDirection}`);
    if (query.search) {
      params = params.set('q', query.search);
    }
    if (query.role) {
      params = params.set('role', query.role);
    }
    return this.http.get<Page<User>>(this.baseUrl, { params });
  }

  /** Cheap count: ask for a single row and read totalElements. */
  count(role?: UserRole): Observable<number> {
    let params = new HttpParams().set('size', 1);
    if (role) {
      params = params.set('role', role);
    }
    return this.http
      .get<Page<User>>(this.baseUrl, { ...quietRequest(), params })
      .pipe(map((page) => page.totalElements));
  }

  /** Quiet: the dialog renders validation/conflict errors next to the fields. */
  create(request: CreateMemberRequest): Observable<User> {
    return this.http.post<User>(this.baseUrl, request, quietRequest());
  }

  updateStatus(userId: number, status: UserStatus): Observable<User> {
    return this.http.patch<User>(`${this.baseUrl}/${userId}/status`, { status });
  }
}
