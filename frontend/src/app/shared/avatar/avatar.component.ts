import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

const PALETTE = ['#0f766e', '#1f4fd1', '#7c3aed', '#b45309', '#be185d', '#0369a1', '#4d7c0f'];

@Component({
  selector: 'app-avatar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <span class="avatar" [style.background]="color()" [style.width.px]="size()" [style.height.px]="size()"
          [style.font-size.px]="size() * 0.4" [attr.title]="name()">{{ initials() }}</span>
  `,
  styles: `
    .avatar {
      display: inline-grid;
      place-items: center;
      border-radius: 50%;
      color: #fff;
      font-weight: 650;
      letter-spacing: 0.02em;
      user-select: none;
    }
  `,
})
export class AvatarComponent {
  readonly name = input.required<string>();
  readonly size = input(32);

  protected readonly initials = computed(() => {
    const parts = this.name().trim().split(/\s+/).filter(Boolean);
    const first = parts[0]?.[0] ?? '?';
    const last = parts.length > 1 ? parts[parts.length - 1][0] : '';
    return (first + last).toUpperCase();
  });

  /** Same name, same color, every time. */
  protected readonly color = computed(() => {
    let hash = 0;
    for (const char of this.name()) {
      hash = (hash * 31 + char.charCodeAt(0)) | 0;
    }
    return PALETTE[Math.abs(hash) % PALETTE.length];
  });
}
