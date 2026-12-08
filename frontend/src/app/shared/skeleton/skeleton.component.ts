import { ChangeDetectionStrategy, Component, input } from '@angular/core';

@Component({
  selector: 'app-skeleton',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { 'aria-hidden': 'true' },
  template: `<span class="skeleton" [style.width]="width()" [style.height]="height()"></span>`,
})
export class SkeletonComponent {
  readonly width = input('100%');
  readonly height = input('14px');
}
