import { Component, OnInit, inject, input, signal, ChangeDetectionStrategy } from '@angular/core';
import { FormBuilder, FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiService } from '../../core/api.service';
import { ToastService } from '../../core/toast.service';
import { applyServerErrors, errorMessage } from '../../core/errors';
import { Driver, DriverAssignment, DriverStatus, Vehicle, WorkSchedule } from '../../core/models';
import { FieldErrorComponent, PageHeaderComponent } from '../../shared/ui.components';
import { AppDatePipe } from '../../shared/pipes';
import { WorkHoursComponent, workHoursForm, workHoursValue } from '../../shared/work-hours.component';

/**
 * Add or edit a driver. The manager sets the driver's user name and starting password (no e-mail),
 * picks the vehicle, and can give the driver their own work hours instead of the company's.
 */
@Component({
  selector: 'app-driver-form',
  imports: [ReactiveFormsModule, RouterLink, TranslatePipe, FieldErrorComponent, PageHeaderComponent, AppDatePipe, WorkHoursComponent],
  changeDetection: ChangeDetectionStrategy.Eager,
  template: `
    <div class="page" style="max-width:900px">
      <app-page-header [title]="id() ? 'DRIVERS.EDIT' : 'DRIVERS.ADD'" icon="bi-person-vcard" />

      <form class="card" [formGroup]="form" (ngSubmit)="save()" novalidate>
        <div class="card-header"><h3><i class="bi bi-person"></i>{{ 'DRIVERS.DETAILS' | translate }}</h3></div>
        <div class="card-body">
          <div class="form-grid">
            <div class="field span-6">
              <label for="name">{{ 'COMMON.NAME' | translate }} *</label>
              <input id="name" class="input" formControlName="name" />
              <app-field-error [control]="form.controls.name" />
            </div>
            <div class="field span-6">
              <label for="phone">{{ 'COMMON.PHONE' | translate }}</label>
              <input id="phone" class="input ltr" formControlName="phone" />
              <app-field-error [control]="form.controls.phone" />
            </div>
            @if (!id()) {
              <div class="field span-6">
                <label for="username">{{ 'AUTH.USERNAME' | translate }} *</label>
                <input id="username" class="input ltr" formControlName="username" autocomplete="off" />
                <div class="field-hint">{{ 'DRIVERS.USERNAME_HINT' | translate }}</div>
                <app-field-error [control]="form.controls.username" />
              </div>
              <div class="field span-6">
                <label for="password">{{ 'DRIVERS.START_PASSWORD' | translate }} *</label>
                <input id="password" class="input ltr" formControlName="password" autocomplete="new-password" />
                <div class="field-hint">{{ 'DRIVERS.PASSWORD_HINT' | translate }}</div>
                <app-field-error [control]="form.controls.password" />
              </div>
              <div class="field span-12">
                <label for="vehicleId">{{ 'DRIVERS.VEHICLE' | translate }}</label>
                <select id="vehicleId" class="select" formControlName="vehicleId">
                  <option [ngValue]="null">{{ 'DRIVERS.NO_VEHICLE' | translate }}</option>
                  @for (v of vehicles(); track v.id) { <option [ngValue]="v.id">{{ v.plate }}</option> }
                </select>
              </div>
            } @else {
              <div class="field span-6">
                <label>{{ 'AUTH.USERNAME' | translate }}</label>
                <input class="input ltr" [value]="driver()?.username ?? ''" disabled />
              </div>
              <div class="field span-6">
                <label for="status">{{ 'COMMON.STATUS' | translate }}</label>
                <select id="status" class="select" formControlName="status">
                  <option value="ACTIVE">{{ 'ENUM.DRIVER_STATUS.ACTIVE' | translate }}</option>
                  <option value="DISABLED">{{ 'ENUM.DRIVER_STATUS.DISABLED' | translate }}</option>
                </select>
                <div class="field-hint">{{ 'DRIVERS.DISABLE_HINT' | translate }}</div>
              </div>
            }
          </div>
        </div>
        <div class="form-actions">
          <a class="btn btn-light" routerLink="/drivers">{{ 'COMMON.BACK' | translate }}</a>
          <button type="submit" class="btn btn-primary" [disabled]="saving()">
            @if (saving()) { <span class="spinner"></span> } {{ 'COMMON.SAVE' | translate }}
          </button>
        </div>
      </form>

      @if (id() && driver(); as d) {
        <div class="card">
          <div class="card-header"><h3><i class="bi bi-truck"></i>{{ 'DRIVERS.VEHICLE' | translate }}</h3></div>
          <div class="card-body">
            <div class="form-grid">
              <div class="field span-8">
                <select class="select" [formControl]="vehicleControl" [attr.aria-label]="'DRIVERS.VEHICLE' | translate">
                  <option [ngValue]="null">{{ 'DRIVERS.NO_VEHICLE' | translate }}</option>
                  @for (v of vehicles(); track v.id) { <option [ngValue]="v.id">{{ v.plate }}</option> }
                </select>
                <div class="field-hint">{{ 'DRIVERS.ASSIGN_HINT' | translate }}</div>
              </div>
              <div class="field span-4">
                <button type="button" class="btn btn-primary" (click)="assign()" [disabled]="d.status !== 'ACTIVE' || vehicleControl.value === (d.vehicle?.id ?? null)">
                  <i class="bi bi-link-45deg"></i>{{ 'DRIVERS.ASSIGN' | translate }}</button>
              </div>
            </div>
            @if (history().length) {
              <h4 class="section-title">{{ 'DRIVERS.HISTORY' | translate }}</h4>
              <table class="grid">
                <thead><tr><th>{{ 'DRIVERS.VEHICLE' | translate }}</th><th>{{ 'COMMON.FROM' | translate }}</th><th>{{ 'COMMON.TO' | translate }}</th></tr></thead>
                <tbody>
                  @for (a of history(); track a.id) {
                    <tr><td>{{ a.vehicle.plate }}</td><td>{{ a.fromAt | appDate: 'datetime' }}</td>
                      <td>{{ a.toAt ? (a.toAt | appDate: 'datetime') : ('DRIVERS.NOW' | translate) }}</td></tr>
                  }
                </tbody>
              </table>
            }
          </div>
        </div>

        <div class="card">
          <div class="card-header"><h3><i class="bi bi-clock"></i>{{ 'WORK_HOURS.DRIVER_TITLE' | translate }}</h3></div>
          <div class="card-body">
            <label class="switch mb-3"><input type="checkbox" [formControl]="ownHours" /><span>{{ 'WORK_HOURS.OWN' | translate }}</span></label>
            @if (ownHours.value) { <app-work-hours [form]="hoursForm" /> } @else { <p class="muted">{{ 'WORK_HOURS.USES_COMPANY' | translate }}</p> }
          </div>
          <div class="form-actions">
            <button type="button" class="btn btn-primary" (click)="saveHours()">{{ 'COMMON.SAVE' | translate }}</button>
          </div>
        </div>

        <form class="card" [formGroup]="passwordForm" (ngSubmit)="resetPassword()" novalidate>
          <div class="card-header"><h3><i class="bi bi-key"></i>{{ 'DRIVERS.RESET_PASSWORD' | translate }}</h3></div>
          <div class="card-body">
            <div class="field">
              <label for="newPassword">{{ 'DRIVERS.NEW_PASSWORD' | translate }}</label>
              <input id="newPassword" class="input ltr" formControlName="password" autocomplete="new-password" />
              <div class="field-hint">{{ 'DRIVERS.RESET_HINT' | translate }}</div>
              <app-field-error [control]="passwordForm.controls.password" />
            </div>
          </div>
          <div class="form-actions">
            <button type="submit" class="btn btn-primary">{{ 'DRIVERS.RESET_PASSWORD' | translate }}</button>
          </div>
        </form>
      }
    </div>
  `
})
export class DriverFormComponent implements OnInit {
  readonly id = input<string>();
  private readonly api = inject(ApiService);
  private readonly router = inject(Router);
  private readonly toast = inject(ToastService);
  private readonly fb = inject(FormBuilder);

  readonly form = this.fb.group({
    name: ['', [Validators.required, Validators.maxLength(120)]],
    phone: ['', Validators.maxLength(30)],
    username: ['', [Validators.required, Validators.pattern(/^[A-Za-z0-9._-]{3,60}$/)]],
    password: ['', [Validators.required, Validators.minLength(8), Validators.maxLength(100)]],
    vehicleId: [null as number | null],
    status: ['ACTIVE' as DriverStatus]
  });
  readonly passwordForm = this.fb.nonNullable.group({ password: ['', [Validators.required, Validators.minLength(8), Validators.maxLength(100)]] });
  readonly vehicleControl = new FormControl<number | null>(null);
  readonly ownHours = new FormControl(false, { nonNullable: true });
  hoursForm = workHoursForm();

  readonly driver = signal<Driver | null>(null);
  readonly vehicles = signal<Vehicle[]>([]);
  readonly history = signal<DriverAssignment[]>([]);
  readonly saving = signal(false);

  ngOnInit(): void {
    this.api.get<Vehicle[]>('/vehicles').subscribe(list => this.vehicles.set(list));
    const id = this.id();
    if (id) {
      // the sign-in is set when the driver is added; afterwards only the manager's reset changes it
      this.form.controls.username.disable();
      this.form.controls.password.disable();
      this.load(id);
      this.api.get<WorkSchedule | null>(`/drivers/${id}/work-schedule`).subscribe(hours => {
        this.ownHours.setValue(!!hours);
        this.hoursForm = workHoursForm(hours);
      });
    }
  }

  private load(id: string): void {
    this.api.get<Driver>(`/drivers/${id}`).subscribe(d => {
      this.driver.set(d);
      this.form.patchValue({ name: d.name, phone: d.phone ?? '', status: d.status });
      this.vehicleControl.setValue(d.vehicle?.id ?? null);
    });
    this.api.get<DriverAssignment[]>(`/drivers/${id}/assignments`).subscribe(list => this.history.set(list));
  }

  save(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.saving.set(true);
    const v = this.form.getRawValue();
    const id = this.id();
    const call = id
      ? this.api.put<Driver>(`/drivers/${id}`, { name: v.name, phone: v.phone || null, status: v.status })
      : this.api.post<Driver>('/drivers', { name: v.name, phone: v.phone || null, username: v.username?.trim(), password: v.password, vehicleId: v.vehicleId });
    call.subscribe({
      next: saved => {
        this.saving.set(false);
        this.toast.success('COMMON.SAVED');
        if (id) {
          this.load(id);
        } else {
          this.router.navigate(['/drivers', saved.id, 'edit']);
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

  assign(): void {
    const id = this.id()!;
    this.api.post<Driver>(`/drivers/${id}/assignment`, { vehicleId: this.vehicleControl.value }).subscribe({
      next: () => { this.toast.success('DRIVERS.ASSIGNED'); this.load(id); },
      error: err => this.toast.error(errorMessage(err))
    });
  }

  saveHours(): void {
    const id = this.id()!;
    const call = this.ownHours.value
      ? this.api.put(`/drivers/${id}/work-schedule`, workHoursValue(this.hoursForm))
      : this.api.delete(`/drivers/${id}/work-schedule`);
    call.subscribe({
      next: () => this.toast.success('COMMON.SAVED'),
      error: err => this.toast.error(errorMessage(err))
    });
  }

  resetPassword(): void {
    if (this.passwordForm.invalid) {
      this.passwordForm.markAllAsTouched();
      return;
    }
    this.api.post(`/drivers/${this.id()}/password`, this.passwordForm.getRawValue()).subscribe({
      next: () => { this.passwordForm.reset(); this.toast.success('DRIVERS.PASSWORD_SET'); },
      error: err => {
        if (!applyServerErrors(this.passwordForm, err)) {
          this.toast.error(errorMessage(err));
        }
      }
    });
  }
}
