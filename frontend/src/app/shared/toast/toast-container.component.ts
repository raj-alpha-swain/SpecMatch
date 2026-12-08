import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { IconComponent, IconName } from '../icon/icon.component';
import { ToastKind, ToastService } from './toast.service';

const ICON_BY_KIND: Record<ToastKind, IconName> = {
  success: 'check',
  error: 'alert',
  warning: 'alert',
  info: 'info',
};

@Component({
  selector: 'app-toast-container',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [IconComponent],
  template: `
    <div class="toast-stack" aria-live="polite">
      @for (toast of toastService.toasts(); track toast.id) {
        <div class="toast" [attr.data-kind]="toast.kind" role="status"
             animate.enter="enter-fade-up" animate.leave="leave-fade-down">
          <app-icon class="toast-icon" [name]="iconFor(toast.kind)" />
          <p>{{ toast.message }}</p>
          <button type="button" class="icon-btn toast-close" (click)="toastService.dismiss(toast.id)" aria-label="Dismiss">
            <app-icon name="close" [size]="16" />
          </button>
        </div>
      }
    </div>
  `,
  styles: `
    .toast-stack {
      position: fixed;
      right: 20px;
      bottom: 20px;
      z-index: 1000;
      display: grid;
      gap: 10px;
      width: min(380px, calc(100vw - 40px));
    }
    .toast {
      display: grid;
      grid-template-columns: auto 1fr auto;
      align-items: start;
      gap: 10px;
      padding: 12px 8px 12px 14px;
      background: var(--surface);
      border: 1px solid var(--border);
      border-left: 3px solid var(--info);
      border-radius: var(--radius);
      box-shadow: var(--shadow);
    }
    .toast p { padding-top: 1px; }
    .toast[data-kind='success'] { border-left-color: var(--success); .toast-icon { color: var(--success); } }
    .toast[data-kind='error'] { border-left-color: var(--danger); .toast-icon { color: var(--danger); } }
    .toast[data-kind='warning'] { border-left-color: var(--warning); .toast-icon { color: var(--warning); } }
    .toast[data-kind='info'] .toast-icon { color: var(--info); }
    .toast-icon { margin-top: 2px; }
    .toast-close { width: 26px; height: 26px; }
  `,
})
export class ToastContainerComponent {
  protected readonly toastService = inject(ToastService);

  protected iconFor(kind: ToastKind): IconName {
    return ICON_BY_KIND[kind];
  }
}
