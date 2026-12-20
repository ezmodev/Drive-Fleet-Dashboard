import { Component, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { AbstractControl, FormBuilder, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { TranslatePipe } from '@ngx-translate/core';
import { AuthService } from '../../core/auth.service';
import { ToastService } from '../../core/toast.service';
import { applyServerErrors, errorMessage } from '../../core/errors';
import { FieldErrorComponent, PageHeaderComponent } from '../../shared/ui.components';
import { InitialsPipe } from '../../shared/pipes';

function matchPasswords(group: AbstractControl): ValidationErrors | null {
  const confirm = group.get('confirmPassword');
  if (confirm && confirm.value && confirm.value !== group.get('newPassword')?.value) {
    confirm.setErrors({ mismatch: true });
  }
  return null;
}

/** Signed-in user's profile summary and password change. */
@Component({
    selector: 'app-profile',
    imports: [ReactiveFormsModule, TranslatePipe, FieldErrorComponent, PageHeaderComponent, InitialsPipe],
    changeDetection: ChangeDetectionStrategy.Eager,
    template: `
    <div class="page" style="max-width:900px">
      <app-page-header title="PROFILE.TITLE" subtitle="PROFILE.SUBTITLE" icon="bi-person-circle" />
      @if (auth.mustChangePassword()) {
        <div class="alert alert-warning mb-3"><i class="bi bi-shield-exclamation"></i><span>{{ 'PROFILE.MUST_CHANGE' | translate }}</span></div>
      }
      <div class="card">
        <div class="card-body d-flex gap-3 align-items-center flex-wrap">
          <span class="avatar" style="width:56px;height:56px;font-size:20px">{{ auth.user()?.fullName | initials }}</span>
          <div class="grow">
            <h3 style="font-size:18px">{{ auth.user()?.fullName }}</h3>
            <div class="muted ltr text-start">{{ auth.user()?.username }}</div>
          </div>
          <div class="chip-group">
            @for (role of auth.roles(); track role) { <span class="badge tone-primary plain">{{ 'ENUM.ROLE.' + role | translate }}</span> }
          </div>
        </div>
      </div>

      <form class="card" [formGroup]="form" (ngSubmit)="submit()" novalidate>
        <div class="card-header"><h3><i class="bi bi-shield-lock"></i>{{ 'PROFILE.CHANGE_PASSWORD' | translate }}</h3></div>
        <div class="card-body">
          <div class="form-grid">
            <div class="field span-12">
              <label for="currentPassword">{{ 'PROFILE.CURRENT_PASSWORD' | translate }}</label>
              <input id="currentPassword" class="input" type="password" formControlName="currentPassword" autocomplete="current-password" />
              <app-field-error [control]="form.controls.currentPassword" />
            </div>
            <div class="field span-6">
              <label for="newPassword">{{ 'PROFILE.NEW_PASSWORD' | translate }}</label>
              <input id="newPassword" class="input" type="password" formControlName="newPassword" autocomplete="new-password" />
              <app-field-error [control]="form.controls.newPassword" />
            </div>
            <div class="field span-6">
              <label for="confirmPassword">{{ 'PROFILE.CONFIRM_PASSWORD' | translate }}</label>
              <input id="confirmPassword" class="input" type="password" formControlName="confirmPassword" autocomplete="new-password" />
              <app-field-error [control]="form.controls.confirmPassword" />
            </div>
          </div>
        </div>
        <div class="form-actions">
          <button type="submit" class="btn btn-primary" [disabled]="saving()">
            @if (saving()) { <span class="spinner"></span> }
            {{ 'PROFILE.UPDATE_PASSWORD' | translate }}
          </button>
        </div>
      </form>
    </div>
  `
})
export class ProfileComponent {
  readonly auth = inject(AuthService);
  private readonly toast = inject(ToastService);
  private readonly fb = inject(FormBuilder);

  readonly form = this.fb.nonNullable.group({
    currentPassword: ['', Validators.required],
    newPassword: ['', [Validators.required, Validators.minLength(8)]],
    confirmPassword: ['', Validators.required]
  }, { validators: matchPasswords });
  readonly saving = signal(false);

  submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.saving.set(true);
    const { currentPassword, newPassword } = this.form.getRawValue();
    this.auth.changePassword(currentPassword, newPassword).subscribe({
      next: () => {
        this.saving.set(false);
        this.form.reset();
        this.toast.success('PROFILE.PASSWORD_CHANGED');
      },
      error: err => {
        this.saving.set(false);
        if (!applyServerErrors(this.form, err)) {
          this.toast.error(errorMessage(err));
        }
      }
    });
  }
}
