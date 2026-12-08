import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { forkJoin, interval, map } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { ROLE_LABELS } from '../../core/models/user.model';
import { RealtimeService } from '../../core/realtime/realtime.service';
import { AvatarComponent } from '../../shared/avatar/avatar.component';
import { IconComponent, IconName } from '../../shared/icon/icon.component';
import { SkeletonComponent } from '../../shared/skeleton/skeleton.component';
import { TeamApiService } from '../team/team-api.service';

interface TeamStats {
  members: number;
  analysts: number;
  viewers: number;
}

interface StatTile {
  key: keyof TeamStats;
  label: string;
  icon: IconName;
}

/**
 * Day 1 dashboard: workspace, live presence and session health. Analysis KPIs (specs analysed,
 * top standards, acceptance rate) replace the stat tiles once analyses (Day 2) and analytics (Day 7) exist.
 */
@Component({
  selector: 'app-dashboard',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DatePipe, RouterLink, AvatarComponent, IconComponent, SkeletonComponent],
  templateUrl: './dashboard.component.html',
  styleUrl: './dashboard.component.scss',
})
export class DashboardComponent implements OnInit {
  private readonly auth = inject(AuthService);
  private readonly teamApi = inject(TeamApiService);
  protected readonly realtime = inject(RealtimeService);

  protected readonly user = this.auth.currentUser;
  protected readonly isAdmin = this.auth.isAdmin;
  protected readonly today = new Date();
  protected readonly stats = signal<TeamStats | null>(null);
  protected readonly statsFailed = signal(false);
  protected readonly tiles: StatTile[] = [
    { key: 'members', label: 'Members', icon: 'users' },
    { key: 'analysts', label: 'Analysts', icon: 'activity' },
    { key: 'viewers', label: 'Viewers', icon: 'shield' },
  ];
  protected readonly myUserId = computed(() => String(this.user()?.id ?? ''));

  protected readonly firstName = computed(() => this.user()?.fullName.split(' ')[0] ?? '');
  protected readonly roleLabel = computed(() => {
    const user = this.user();
    return user ? ROLE_LABELS[user.role] : '';
  });
  protected readonly greeting = computed(() => {
    const hour = this.today.getHours();
    return hour < 12 ? 'Good morning' : hour < 17 ? 'Good afternoon' : 'Good evening';
  });

  /** Ticks every second; destroyed automatically with the component. */
  private readonly now = toSignal(interval(1000).pipe(map(() => Date.now())), { initialValue: Date.now() });
  protected readonly tokenCountdown = computed(() => {
    const expiresAt = this.auth.accessTokenExpiresAt();
    if (!expiresAt) {
      return '--:--';
    }
    const seconds = Math.max(0, Math.round((expiresAt - this.now()) / 1000));
    const minutes = Math.floor(seconds / 60);
    return `${String(minutes).padStart(2, '0')}:${String(seconds % 60).padStart(2, '0')}`;
  });
  protected readonly tokenExpired = computed(() => {
    const expiresAt = this.auth.accessTokenExpiresAt();
    return expiresAt !== null && expiresAt <= this.now();
  });

  ngOnInit(): void {
    if (!this.isAdmin()) {
      return;
    }
    forkJoin({
      members: this.teamApi.count(),
      analysts: this.teamApi.count('ANALYST'),
      viewers: this.teamApi.count('VIEWER'),
    }).subscribe({
      next: (stats) => this.stats.set(stats),
      error: () => this.statsFailed.set(true),
    });
  }
}
