import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { catchError, debounceTime, distinctUntilChanged, map, of, switchMap, tap } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { Page } from '../../core/models/page.model';
import { ROLE_LABELS, User, UserRole } from '../../core/models/user.model';
import { AvatarComponent } from '../../shared/avatar/avatar.component';
import { IconComponent } from '../../shared/icon/icon.component';
import { ModalComponent } from '../../shared/modal/modal.component';
import { SkeletonComponent } from '../../shared/skeleton/skeleton.component';
import { ToastService } from '../../shared/toast/toast.service';
import { AddMemberDialogComponent } from './add-member-dialog.component';
import { MemberQuery, MemberSortField, TeamApiService } from './team-api.service';

interface RoleFilter {
  value: UserRole | '';
  label: string;
}

@Component({
  selector: 'app-team',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    ReactiveFormsModule,
    DatePipe,
    AvatarComponent,
    IconComponent,
    SkeletonComponent,
    ModalComponent,
    AddMemberDialogComponent,
  ],
  templateUrl: './team.component.html',
  styleUrl: './team.component.scss',
})
export class TeamComponent {
  private readonly api = inject(TeamApiService);
  private readonly toast = inject(ToastService);
  private readonly auth = inject(AuthService);

  protected readonly roleLabels = ROLE_LABELS;
  protected readonly roleFilters: RoleFilter[] = [
    { value: '', label: 'All' },
    { value: 'ADMIN', label: 'Admins' },
    { value: 'ANALYST', label: 'Analysts' },
    { value: 'VIEWER', label: 'Viewers' },
  ];
  protected readonly pageSizes = [10, 20, 50];
  protected readonly skeletonRows = [1, 2, 3, 4, 5];

  protected readonly searchControl = new FormControl('', { nonNullable: true });
  protected readonly search = signal('');
  protected readonly role = signal<UserRole | ''>('');
  protected readonly page = signal(0);
  protected readonly size = signal(10);
  protected readonly sortField = signal<MemberSortField>('createdAt');
  protected readonly sortDirection = signal<'asc' | 'desc'>('desc');
  private readonly reloadTick = signal(0);

  protected readonly loading = signal(true);
  protected readonly loadFailed = signal(false);
  protected readonly result = signal<Page<User> | null>(null);

  protected readonly addOpen = signal(false);
  protected readonly pendingStatusChange = signal<User | null>(null);
  protected readonly statusSaving = signal(false);
  protected readonly currentUserId = computed(() => this.auth.currentUser()?.id ?? null);

  protected readonly rangeLabel = computed(() => {
    const page = this.result();
    if (!page || page.totalElements === 0) {
      return 'No members';
    }
    const from = page.page * page.size + 1;
    const to = Math.min(from + page.content.length - 1, page.totalElements);
    return `${from}–${to} of ${page.totalElements}`;
  });

  /** Everything that affects the request, as one signal. Any change triggers exactly one reload. */
  private readonly query = computed<MemberQuery>(() => {
    this.reloadTick();
    return {
      search: this.search(),
      role: this.role(),
      page: this.page(),
      size: this.size(),
      sortField: this.sortField(),
      sortDirection: this.sortDirection(),
    };
  });

  constructor() {
    // Debounced search: wait until typing pauses, skip duplicates, restart from page 1.
    this.searchControl.valueChanges
      .pipe(
        debounceTime(300),
        map((value) => value.trim()),
        distinctUntilChanged(),
        takeUntilDestroyed(),
      )
      .subscribe((value) => {
        this.page.set(0);
        this.search.set(value);
      });

    // switchMap cancels the in-flight request when a newer query arrives (no out-of-order results).
    toObservable(this.query)
      .pipe(
        tap(() => this.loading.set(true)),
        switchMap((query) => this.api.list(query).pipe(catchError(() => of(null)))),
        takeUntilDestroyed(),
      )
      .subscribe((page) => {
        this.loading.set(false);
        this.loadFailed.set(page === null);
        if (page) {
          this.result.set(page);
        }
      });
  }

  protected setRole(role: UserRole | ''): void {
    this.page.set(0);
    this.role.set(role);
  }

  protected toggleSort(field: MemberSortField): void {
    if (this.sortField() === field) {
      this.sortDirection.update((direction) => (direction === 'asc' ? 'desc' : 'asc'));
    } else {
      this.sortField.set(field);
      this.sortDirection.set('asc');
    }
    this.page.set(0);
  }

  protected ariaSort(field: MemberSortField): 'ascending' | 'descending' | 'none' {
    if (this.sortField() !== field) {
      return 'none';
    }
    return this.sortDirection() === 'asc' ? 'ascending' : 'descending';
  }

  protected changePageSize(event: Event): void {
    this.page.set(0);
    this.size.set(Number((event.target as HTMLSelectElement).value));
  }

  protected goToPage(page: number): void {
    this.page.set(page);
  }

  protected onMemberCreated(): void {
    this.addOpen.set(false);
    this.reloadTick.update((tick) => tick + 1);
  }

  protected confirmStatusChange(): void {
    const member = this.pendingStatusChange();
    if (!member) {
      return;
    }
    const nextStatus = member.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE';
    this.statusSaving.set(true);
    this.api.updateStatus(member.id, nextStatus).subscribe({
      next: (updated) => {
        this.statusSaving.set(false);
        this.pendingStatusChange.set(null);
        this.toast.success(`${updated.fullName} is now ${updated.status === 'ACTIVE' ? 'active' : 'disabled'}.`);
        this.reloadTick.update((tick) => tick + 1);
      },
      error: () => this.statusSaving.set(false),
    });
  }

  protected roleTone(role: UserRole): string {
    return role === 'ADMIN' ? 'brand' : role === 'ANALYST' ? 'info' : 'neutral';
  }
}
