import { ChangeDetectionStrategy, Component, inject, input, output, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { finalize } from 'rxjs';
import { readApiError } from '../../core/http/problem';
import { User, UserRole } from '../../core/models/user.model';
import { FieldErrorComponent } from '../../shared/forms/field-error.component';
import { ModalComponent } from '../../shared/modal/modal.component';
import { ToastService } from '../../shared/toast/toast.service';
import { TeamApiService } from './team-api.service';

const PHONE_PATTERN = /^\+?[0-9 ()-]{7,20}$/;

@Component({
  selector: 'app-add-member-dialog',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ModalComponent, ReactiveFormsModule, FieldErrorComponent],
  templateUrl: './add-member-dialog.component.html',
})
export class AddMemberDialogComponent {
  private readonly api = inject(TeamApiService);
  private readonly toast = inject(ToastService);

  readonly open = input(false);
  readonly closed = output<void>();
  readonly created = output<User>();

  protected readonly form = inject(NonNullableFormBuilder).group({
    fullName: ['', [Validators.required, Validators.maxLength(120)]],
    email: ['', [Validators.required, Validators.email]],
    role: ['ANALYST' as UserRole, [Validators.required]],
    password: ['', [Validators.required, Validators.minLength(12), Validators.maxLength(128)]],
    phone: ['', [Validators.pattern(PHONE_PATTERN)]],
  });
  protected readonly submitting = signal(false);
  protected readonly formError = signal<string | null>(null);

  protected submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const value = this.form.getRawValue();
    this.submitting.set(true);
    this.formError.set(null);
    this.api
      .create({ ...value, phone: value.phone.trim() || null })
      .pipe(finalize(() => this.submitting.set(false)))
      .subscribe({
        next: (user) => {
          this.toast.success(`${user.fullName} was added as ${user.role.toLowerCase()}.`);
          this.created.emit(user);
          this.reset();
        },
        error: (error: unknown) => {
          const apiError = readApiError(error);
          if (apiError.code === 'EMAIL_ALREADY_REGISTERED') {
            this.form.controls.email.setErrors({ server: apiError.message });
            return;
          }
          let mapped = false;
          for (const [field, message] of Object.entries(apiError.fieldErrors)) {
            const control = this.form.get(field);
            if (control) {
              control.setErrors({ server: message });
              control.markAsTouched();
              mapped = true;
            }
          }
          if (!mapped) {
            this.formError.set(apiError.message);
          }
        },
      });
  }

  /** Strong random initial password the admin can share; the member should change it later. */
  protected generatePassword(): void {
    const alphabet = 'ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789';
    const bytes = new Uint32Array(16);
    crypto.getRandomValues(bytes);
    let password = '';
    for (const byte of bytes) {
      password += alphabet[byte % alphabet.length];
    }
    this.form.controls.password.setValue(password);
    this.form.controls.password.markAsDirty();
  }

  protected cancel(): void {
    this.reset();
    this.closed.emit();
  }

  private reset(): void {
    this.form.reset();
    this.formError.set(null);
  }
}
