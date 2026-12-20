import { Component, OnInit, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { ToastService } from '../../core/toast.service';
import { applyServerErrors, errorMessage } from '../../core/errors';
import { Company, WorkSchedule } from '../../core/models';
import { FieldErrorComponent, PageHeaderComponent } from '../../shared/ui.components';
import { WorkHoursComponent, workHoursForm, workHoursValue } from '../../shared/work-hours.component';

/** Company settings: name, time zone, speed limits, fuel gap alert, and default work hours. */
@Component({
  selector: 'app-settings',
  imports: [ReactiveFormsModule, TranslatePipe, FieldErrorComponent, PageHeaderComponent, WorkHoursComponent],
  changeDetection: ChangeDetectionStrategy.Eager,
  template: `
    <div class="page" style="max-width:900px">
      <app-page-header title="SETTINGS.TITLE" subtitle="SETTINGS.SUBTITLE" icon="bi-gear" />
      <form class="card" [formGroup]="form" (ngSubmit)="saveCompany()" novalidate>
        <div class="card-header"><h3><i class="bi bi-building"></i>{{ 'SETTINGS.COMPANY' | translate }}</h3></div>
        <div class="card-body">
          <div class="form-grid">
            <div class="field span-6">
              <label for="name">{{ 'SETTINGS.COMPANY_NAME' | translate }} *</label>
              <input id="name" class="input" formControlName="name" />
              <app-field-error [control]="form.controls.name" />
            </div>
            <div class="field span-6">
              <label for="timezone">{{ 'SETTINGS.TIMEZONE' | translate }}</label>
              <input id="timezone" class="input ltr" formControlName="timezone" />
              <app-field-error [control]="form.controls.timezone" />
            </div>
            <div class="field span-4">
              <label for="city">{{ 'SETTINGS.SPEED_CITY' | translate }}</label>
              <input id="city" class="input" type="number" formControlName="speedLimitCityKmh" />
              <app-field-error [control]="form.controls.speedLimitCityKmh" />
            </div>
            <div class="field span-4">
              <label for="highway">{{ 'SETTINGS.SPEED_HIGHWAY' | translate }}</label>
              <input id="highway" class="input" type="number" formControlName="speedLimitHighwayKmh" />
              <app-field-error [control]="form.controls.speedLimitHighwayKmh" />
            </div>
            <div class="field span-4">
              <label for="fuelGap">{{ 'SETTINGS.FUEL_GAP' | translate }}</label>
              <input id="fuelGap" class="input" type="number" formControlName="fuelGapPct" />
              <div class="field-hint">{{ 'SETTINGS.FUEL_GAP_HINT' | translate }}</div>
              <app-field-error [control]="form.controls.fuelGapPct" />
            </div>
          </div>
        </div>
        <div class="form-actions">
          <button type="submit" class="btn btn-primary" [disabled]="saving()">{{ 'COMMON.SAVE' | translate }}</button>
        </div>
      </form>

      <div class="card">
        <div class="card-header"><h3><i class="bi bi-clock"></i>{{ 'WORK_HOURS.COMPANY_TITLE' | translate }}</h3></div>
        <div class="card-body">
          <p class="muted">{{ 'WORK_HOURS.COMPANY_HINT' | translate }}</p>
          <app-work-hours [form]="hoursForm" />
        </div>
        <div class="form-actions">
          <button type="button" class="btn btn-primary" (click)="saveHours()">{{ 'COMMON.SAVE' | translate }}</button>
        </div>
      </div>
    </div>
  `
})
export class SettingsComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly auth = inject(AuthService);
  private readonly toast = inject(ToastService);

  readonly form = inject(FormBuilder).nonNullable.group({
    name: ['', [Validators.required, Validators.maxLength(120)]],
    timezone: ['Africa/Cairo', Validators.required],
    speedLimitCityKmh: [80, [Validators.required, Validators.min(20), Validators.max(200)]],
    speedLimitHighwayKmh: [100, [Validators.required, Validators.min(20), Validators.max(200)]],
    fuelGapPct: [15, [Validators.required, Validators.min(1), Validators.max(100)]]
  });
  hoursForm = workHoursForm();
  readonly saving = signal(false);

  ngOnInit(): void {
    this.api.get<Company>('/company').subscribe(c => this.form.patchValue(c));
    this.api.get<WorkSchedule>('/company/work-schedule').subscribe(h => (this.hoursForm = workHoursForm(h)));
  }

  saveCompany(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.saving.set(true);
    this.api.put<Company>('/company', this.form.getRawValue()).subscribe({
      next: company => {
        this.saving.set(false);
        this.toast.success('COMMON.SAVED');
        const user = this.auth.user();
        if (user) {
          this.auth.updateUser({ ...user, companyName: company.name });
        }
      },
      error: err => {
        this.saving.set(false);
        if (!applyServerErrors(this.form, err)) {
          this.toast.error(errorMessage(err));
        }
      }
    });
  }

  saveHours(): void {
    this.api.put('/company/work-schedule', workHoursValue(this.hoursForm)).subscribe({
      next: () => this.toast.success('COMMON.SAVED'),
      error: err => {
        if (!applyServerErrors(this.hoursForm, err)) {
          this.toast.error(errorMessage(err));
        }
      }
    });
  }
}
