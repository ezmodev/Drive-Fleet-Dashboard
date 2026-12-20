import { Component, OnInit, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { AuthService } from '../../core/auth.service';
import { LanguageService } from '../../core/language.service';
import { errorMessage } from '../../core/errors';
import { FieldErrorComponent } from '../../shared/ui.components';
import { AuthBrandComponent } from './auth-brand.component';

@Component({
  selector: 'app-login',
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
        <form class="auth-form" [formGroup]="form" (ngSubmit)="submit()" novalidate>
          <h1>{{ 'AUTH.WELCOME' | translate }}</h1>
          <p class="lead">{{ 'AUTH.LOGIN_SUBTITLE' | translate }}</p>

          @if (info()) {
            <div class="alert alert-info mb-3"><i class="bi bi-info-circle"></i><span>{{ info()! | translate }}</span></div>
          }
          @if (error()) {
            <div class="alert alert-danger mb-3" role="alert"><i class="bi bi-exclamation-circle"></i><span>{{ error()! | translate }}</span></div>
          }

          <div class="field">
            <label for="username">{{ 'AUTH.USERNAME' | translate }}</label>
            <div class="input-icon">
              <i class="bi bi-person"></i>
              <input id="username" class="input ltr" formControlName="username" autocomplete="username" />
            </div>
            <app-field-error [control]="form.controls.username" />
          </div>

          <div class="field">
            <label for="password">{{ 'AUTH.PASSWORD' | translate }}</label>
            <div class="input-icon">
              <i class="bi bi-lock"></i>
              <input id="password" class="input" [type]="showPassword() ? 'text' : 'password'" formControlName="password"
                     autocomplete="current-password" style="padding-inline-end:44px" />
              <button type="button" class="btn-icon trailing" (click)="showPassword.set(!showPassword())"
                      [attr.aria-label]="'AUTH.TOGGLE_PASSWORD' | translate">
                <i class="bi" [class.bi-eye]="!showPassword()" [class.bi-eye-slash]="showPassword()"></i>
              </button>
            </div>
            <app-field-error [control]="form.controls.password" />
          </div>

          <button type="submit" class="btn btn-primary btn-block submit" [disabled]="loading()">
            @if (loading()) { <span class="spinner"></span> } @else { <i class="bi bi-box-arrow-in-right"></i> }
            {{ 'AUTH.LOGIN' | translate }}
          </button>

          <div class="login-cta">
            <span class="login-cta-title">{{ 'AUTH.NO_ACCOUNT' | translate }}</span>
            <div class="login-cta-buttons">
              <a class="btn btn-light" routerLink="/register"><i class="bi bi-rocket-takeoff"></i>{{ 'AUTH.REGISTER_LINK' | translate }}</a>
            </div>
          </div>
        </form>
      </section>
    </div>
  `
})
export class LoginComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly auth = inject(AuthService);
  private readonly route = inject(ActivatedRoute);
  readonly language = inject(LanguageService);

  readonly form = this.fb.nonNullable.group({
    username: ['', Validators.required],
    password: ['', Validators.required]
  });
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);
  readonly info = signal<string | null>(null);
  readonly showPassword = signal(false);

  ngOnInit(): void {
    const reason = this.route.snapshot.queryParamMap.get('reason');
    if (reason === 'expired') {
      this.info.set('AUTH.SESSION_EXPIRED');
    } else if (reason === 'updated') {
      this.info.set('AUTH.UPDATED_SIGN_IN');
    }
  }

  submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.loading.set(true);
    this.error.set(null);
    const { username, password } = this.form.getRawValue();
    this.auth.login(username.trim(), password).subscribe({
      // a full page load, so the sign-in request (with the typed password) leaves the browser's network log
      next: () => window.location.replace(this.auth.homeUrl()),
      error: err => {
        this.loading.set(false);
        this.error.set(err?.status === 401 && !err?.error?.message?.match(/^[A-Z_]+$/) ? 'AUTH.INVALID_CREDENTIALS' : errorMessage(err));
      }
    });
  }
}
