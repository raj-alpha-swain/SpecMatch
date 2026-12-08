import { ChangeDetectionStrategy, Component, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { ROLE_LABELS, UserRole } from '../../core/models/user.model';
import { RealtimeService } from '../../core/realtime/realtime.service';
import { AvatarComponent } from '../../shared/avatar/avatar.component';
import { IconComponent, IconName } from '../../shared/icon/icon.component';
import { NotificationBellComponent } from '../notification-bell/notification-bell.component';

interface NavItem {
  path: string;
  label: string;
  icon: IconName;
  roles: UserRole[] | null;
}

/** Analyze (Day 2), Catalogue (Day 2), Bulk jobs (Day 4) and Analytics (Day 7) join this list as they are built. */
const NAV_ITEMS: NavItem[] = [
  { path: '/dashboard', label: 'Dashboard', icon: 'dashboard', roles: null },
  { path: '/team', label: 'Team', icon: 'users', roles: ['ADMIN'] },
];

@Component({
  selector: 'app-shell',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterOutlet, RouterLink, RouterLinkActive, IconComponent, AvatarComponent, NotificationBellComponent],
  templateUrl: './shell.component.html',
  styleUrl: './shell.component.scss',
})
export class ShellComponent implements OnInit, OnDestroy {
  private readonly auth = inject(AuthService);
  protected readonly realtime = inject(RealtimeService);

  protected readonly user = this.auth.currentUser;
  protected readonly navOpen = signal(false);
  protected readonly roleLabel = computed(() => {
    const user = this.user();
    return user ? ROLE_LABELS[user.role] : '';
  });
  protected readonly navItems = computed(() => {
    const items: NavItem[] = [];
    for (const item of NAV_ITEMS) {
      if (item.roles === null || this.auth.hasAnyRole(item.roles)) {
        items.push(item);
      }
    }
    return items;
  });
  protected readonly connectionLabel = computed(() => {
    switch (this.realtime.state()) {
      case 'online':
        return 'Live';
      case 'connecting':
        return 'Connecting';
      default:
        return 'Offline';
    }
  });

  ngOnInit(): void {
    this.realtime.connect();
  }

  ngOnDestroy(): void {
    this.realtime.disconnect();
  }

  protected logout(): void {
    this.realtime.disconnect();
    this.auth.logout();
  }
}
