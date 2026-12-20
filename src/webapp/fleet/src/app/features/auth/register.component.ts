import { Component, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { AuthService } from '../../core/auth.service';
import { LanguageService } from '../../core/language.service';
import { applyServerErrors, errorMessage } from '../../core/errors';
import { FieldErrorComponent } from '../../shared/ui.components';
import { AuthBrandComponent } from './auth-brand.component';

/** A new company signs up; the person becomes its manager. */
@Component({
  selector: 'app-register',
  imports: [ReactiveFormsModule, RouterLink, TranslatePipe, FieldErrorComponent, AuthBrandComponent],
  styleUrl: './auth-layout.css',
  changeDetection: ChangeDetectionStrategy.Eager,
  template: `
    <div class="auth">
      <app-auth-brand />
      <section class="auth-panel">
        <div class="auth-top">
          <button type="button" class="btn btn-light btn-sm" (click)="language.toggle()">
            <i class="bi bi-translate"></i>{{ language.lang() === 'ar' ? 'English' : 'العربية' }}
          </button>
        </div>
        <form class="auth-form wide" [formGroup]="form" (ngSubmit)="submit()" novalidate>
          <h1>{{ 'REGISTER.TITLE' | translate }}</h1>
          <p class="lead">{{ 'REGISTER.SUBTITLE' | translate }}</p>
          @if (error()) {
            <div class="alert alert-danger mb-3" role="alert"><i class="bi bi-exclamation-circle"></i><span>{{ error()! | translate }}</span></div>
          }
          <div class="form-grid">
            <div class="field span-12">
              <label for="companyName">{{ 'REGISTER.COMPANY_NAME' | translate }}</label>
              <input id="companyName" class="input" formControlName="companyName" autocomplete="organization" />
              <app-field-error [control]="form.controls.companyName" />
            </div>
            <div class="field span-6">
              <label for="fullName">{{ 'REGISTER.FULL_NAME' | translate }}</label>
              <input id="fullName" class="input" formControlName="fullName" autocomplete="name" />
              <app-field-error [control]="form.controls.fullName" />
            </div>
            <div class="field span-6">
              <label for="phone">{{ 'COMMON.PHONE' | translate }}</label>
              <input id="phone" class="input ltr" formControlName="phone" autocomplete="tel" />
              <app-field-error [control]="form.controls.phone" />
            </div>
            <div class="field span-6">
              <label for="email">{{ 'COMMON.EMAIL' | translate }}</label>
              <input id="email" class="input ltr" type="email" formControlName="email" autocomplete="email" />
              <app-field-error [control]="form.controls.email" />
            </div>
            <div class="field span-6">
              <label for="username">{{ 'AUTH.USERNAME' | translate }}</label>
              <input id="username" class="input ltr" formControlName="username" autocomplete="username" />
              <app-field-error [control]="form.controls.username" />
            </div>
            <div class="field span-12">
              <label for="password">{{ 'AUTH.PASSWORD' | translate }}</label>
              <input id="password" class="input" type="password" formControlName="password" autocomplete="new-password" />
              <app-field-error [control]="form.controls.password" />
            </div>
          </div>
          <button type="submit" class="btn btn-primary btn-block submit" [disabled]="loading()">
            @if (loading()) { <span class="spinner"></span> } @else { <i class="bi bi-rocket-takeoff"></i> }
            {{ 'REGISTER.SUBMIT' | translate }}
          </button>
          <p class="auth-alt">{{ 'REGISTER.HAVE_ACCOUNT' | translate }} <a routerLink="/login">{{ 'AUTH.LOGIN' | translate }}</a></p>
        </form>
      </section>
    </div>
  `
})
export class RegisterComponent {
  private readonly fb = inject(FormBuilder);
  private readonly auth = inject(AuthService);
  readonly language = inject(LanguageService);

  readonly form = this.fb.nonNullable.group({
    companyName: ['', [Validators.required, Validators.maxLength(120)]],
    fullName: ['', [Validators.required, Validators.maxLength(120)]],
    phone: ['', Validators.maxLength(30)],
    email: ['', [Validators.required, Validators.email]],
    username: ['', [Validators.required, Validators.pattern(/^[A-Za-z0-9._-]{3,60}$/)]],
    password: ['', [Validators.required, Validators.minLength(8)]]
  });
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);

  submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.loading.set(true);
    this.error.set(null);
    const value = this.form.getRawValue();
    this.auth.register({ ...value, username: value.username.trim(), phone: value.phone || null }).subscribe({
      next: () => window.location.replace(this.auth.homeUrl()),
      error: err => {
        this.loading.set(false);
        if (!applyServerErrors(this.form, err)) {
          this.error.set(errorMessage(err));
        }
      }
    });
  }
}
