import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { environment } from '../../../environments/environment';
import { quietRequest } from '../http/http-context';
import { Page } from '../models/page.model';

export type NotificationType =
  | 'BULK_JOB_COMPLETED'
  | 'BULK_JOB_FAILED'
  | 'STANDARD_REVISED'
  | 'STANDARD_WITHDRAWN'
  | 'AI_BUDGET_WARNING'
  | 'SYSTEM';

export interface AppNotification {
  id: number;
  type: NotificationType;
  title: string;
  message: string;
  /** What the notification is about, e.g. BULK_JOB 12 or STANDARD 4411. */
  subjectType: 'BULK_JOB' | 'ANALYSIS' | 'STANDARD' | null;
  subjectId: number | null;
  read: boolean;
  createdAt: string;
}

/**
 * Served by insight-service. The dev proxy (and Nginx later) route /api/v1/notifications there,
 * so the app does not need to know a second hostname. Calls are "quiet": if insight-service is down
 * the bell degrades silently instead of spamming toasts.
 */
@Injectable({ providedIn: 'root' })
export class NotificationService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiBaseUrl}/notifications`;

  unreadCount(): Observable<number> {
    return this.http
      .get<{ count: number }>(`${this.baseUrl}/unread-count`, quietRequest())
      .pipe(map((response) => response.count));
  }

  latest(size = 8): Observable<Page<AppNotification>> {
    return this.http.get<Page<AppNotification>>(this.baseUrl, { ...quietRequest(), params: { size } });
  }

  markAllRead(): Observable<number> {
    return this.http
      .post<{ updated: number }>(`${this.baseUrl}/read-all`, null)
      .pipe(map((response) => response.updated));
  }
}
