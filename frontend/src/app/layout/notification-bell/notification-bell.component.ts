import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, ElementRef, OnInit, inject, signal } from '@angular/core';
import { AppNotification, NotificationService } from '../../core/notifications/notification.service';
import { IconComponent } from '../../shared/icon/icon.component';
import { SkeletonComponent } from '../../shared/skeleton/skeleton.component';

/**
 * Bell + dropdown backed by insight-service. Day 5 makes it live: a `notification:new` socket event
 * will bump the badge without polling.
 */
@Component({
  selector: 'app-notification-bell',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [IconComponent, SkeletonComponent, DatePipe],
  host: {
    '(document:click)': 'onDocumentClick($event)',
    '(document:keydown.escape)': 'open.set(false)',
  },
  templateUrl: './notification-bell.component.html',
  styleUrl: './notification-bell.component.scss',
})
export class NotificationBellComponent implements OnInit {
  private readonly notifications = inject(NotificationService);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  protected readonly open = signal(false);
  protected readonly unread = signal<number | null>(null);
  protected readonly items = signal<AppNotification[]>([]);
  protected readonly loading = signal(false);
  protected readonly unavailable = signal(false);

  ngOnInit(): void {
    this.refreshCount();
  }

  protected toggle(): void {
    const opening = !this.open();
    this.open.set(opening);
    if (opening) {
      this.loadLatest();
    }
  }

  protected markAllRead(): void {
    this.notifications.markAllRead().subscribe(() => {
      this.unread.set(0);
      this.items.update((list) => list.map((item) => ({ ...item, read: true })));
    });
  }

  protected onDocumentClick(event: MouseEvent): void {
    if (this.open() && !this.host.nativeElement.contains(event.target as Node)) {
      this.open.set(false);
    }
  }

  private refreshCount(): void {
    this.notifications.unreadCount().subscribe({
      next: (count) => {
        this.unread.set(count);
        this.unavailable.set(false);
      },
      error: () => this.unavailable.set(true),
    });
  }

  private loadLatest(): void {
    this.loading.set(true);
    this.notifications.latest().subscribe({
      next: (page) => {
        this.items.set(page.content);
        this.loading.set(false);
        this.unavailable.set(false);
      },
      error: () => {
        this.loading.set(false);
        this.unavailable.set(true);
      },
    });
  }
}
