import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  afterRenderEffect,
  input,
  output,
  viewChild,
} from '@angular/core';
import { IconComponent } from '../icon/icon.component';

let nextModalId = 0;

/**
 * Accessible modal built on the native <dialog> element: focus trapping, Esc handling and the
 * top layer come from the browser. The parent owns `open`; the modal only asks to close.
 */
@Component({
  selector: 'app-modal',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [IconComponent],
  template: `
    <dialog #dialog class="modal" [attr.aria-labelledby]="titleId"
            (cancel)="onCancel($event)" (click)="onDialogClick($event)">
      <div class="modal-panel">
        <header class="modal-header">
          <h2 [id]="titleId">{{ heading() }}</h2>
          <button type="button" class="icon-btn" (click)="closed.emit()" aria-label="Close dialog">
            <app-icon name="close" />
          </button>
        </header>
        <div class="modal-body">
          <ng-content />
        </div>
        <footer class="modal-footer">
          <ng-content select="[modal-actions]" />
        </footer>
      </div>
    </dialog>
  `,
  styles: `
    .modal {
      width: min(520px, calc(100vw - 32px));
      max-height: calc(100vh - 64px);
      padding: 0;
      border: 0;
      border-radius: var(--radius-lg);
      background: var(--surface);
      color: var(--text);
      box-shadow: var(--shadow-lg);
    }
    .modal[open] { animation: pop-in 200ms var(--ease); }
    .modal::backdrop {
      background: rgb(15 23 42 / 45%);
      backdrop-filter: blur(2px);
      animation: fade-in 200ms ease;
    }
    .modal-panel { display: grid; }
    .modal-header {
      display: flex;
      align-items: center;
      justify-content: space-between;
      padding: 16px 16px 8px 24px;
    }
    .modal-body { padding: 8px 24px; }
    .modal-footer {
      display: flex;
      justify-content: flex-end;
      gap: 8px;
      padding: 16px 24px 20px;
    }
  `,
})
export class ModalComponent {
  readonly open = input(false);
  readonly heading = input.required<string>();
  readonly closed = output<void>();

  protected readonly titleId = `modal-title-${nextModalId++}`;
  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');

  constructor() {
    afterRenderEffect(() => {
      const element = this.dialog().nativeElement;
      const shouldBeOpen = this.open();
      if (shouldBeOpen && !element.open) {
        element.showModal();
      } else if (!shouldBeOpen && element.open) {
        element.close();
      }
    });
  }

  /** Esc key: keep the dialog in sync with the parent's state instead of closing on its own. */
  protected onCancel(event: Event): void {
    event.preventDefault();
    this.closed.emit();
  }

  /** A click whose target is the <dialog> itself landed on the backdrop. */
  protected onDialogClick(event: MouseEvent): void {
    if (event.target === this.dialog().nativeElement) {
      this.closed.emit();
    }
  }
}
