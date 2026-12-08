import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import {
  AbstractControl,
  NonNullableFormBuilder,
  ReactiveFormsModule,
  ValidationErrors,
  ValidatorFn,
  Validators,
} from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { AuthService } from '../../../core/auth/auth.service';
import { readApiError } from '../../../core/http/problem';
import { ToastService } from '../../../shared/toast/toast.service';
import { FieldErrorComponent } from '../../../shared/forms/field-error.component';
import { IconComponent } from '../../../shared/icon/icon.component';
import { AuthAsideComponent } from '../auth-aside.component';

/** Cross-field validator: puts the error on confirmPassword so it renders under that input. */
const passwordsMatch: ValidatorFn = (group: AbstractControl): ValidationErrors | null => {
  const password = group.get('password');
  const confirm = group.get('confirmPassword');
  if (!password || !confirm) {
    return null;
  }
  const mismatch = confirm.value !== '' && password.value !== confirm.value;
  const otherErrors = { ...(confirm.errors ?? {}) };
  delete otherErrors['mismatch'];
  if (mismatch) {
    confirm.setErrors({ ...otherErrors, mismatch: true });
  } else {
    confirm.setErrors(Object.keys(otherErrors).length ? otherErrors : null);
  }
  return null;
};

@Component({
  selector: 'app-register',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ReactiveFormsModule, RouterLink, FieldErrorComponent, IconComponent, AuthAsideComponent],
  templateUrl: './register.component.html',
  styleUrl: '../auth-layout.scss',
})
export class RegisterComponent {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly toast = inject(ToastService);

  protected readonly form = inject(NonNullableFormBuilder).group(
    {
      organizationName: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(120)]],
      fullName: ['', [Validators.required, Validators.maxLength(120)]],
      email: ['', [Validators.required, Validators.email]],
      password: ['', [Validators.required, Validators.minLength(12), Validators.maxLength(128)]],
      confirmPassword: ['', [Validators.required]],
    },
    { validators: passwordsMatch },
  );
  protected readonly submitting = signal(false);
  protected readonly errorMessage = signal<string | null>(null);

  protected submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const { confirmPassword: _confirm, ...request } = this.form.getRawValue();
    this.submitting.set(true);
    this.errorMessage.set(null);
    this.auth
      .register(request)
      .pipe(finalize(() => this.submitting.set(false)))
      .subscribe({
        next: () => {
          this.toast.success('Workspace created. Welcome to SpecMatch!');
          void this.router.navigateByUrl('/dashboard');
        },
        error: (error: unknown) => this.showServerErrors(error),
      });
  }

  private showServerErrors(error: unknown): void {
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
      this.errorMessage.set(apiError.message);
    }
  }
}
