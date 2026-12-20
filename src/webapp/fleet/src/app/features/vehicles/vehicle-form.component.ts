import { Component, OnInit, inject, input, signal, ChangeDetectionStrategy } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiService } from '../../core/api.service';
import { ToastService } from '../../core/toast.service';
import { applyServerErrors, errorMessage } from '../../core/errors';
import { FuelType, Vehicle } from '../../core/models';
import { FieldErrorComponent, PageHeaderComponent } from '../../shared/ui.components';

/** Bluetooth address of the OBD adapter, e.g. 00:1D:A5:68:98:8B (dashes allowed, any case). */
const ADAPTER_PATTERN = /^([0-9A-Fa-f]{2}[:-]){5}[0-9A-Fa-f]{2}$/;

@Component({
  selector: 'app-vehicle-form',
  imports: [ReactiveFormsModule, RouterLink, TranslatePipe, FieldErrorComponent, PageHeaderComponent],
  changeDetection: ChangeDetectionStrategy.Eager,
  template: `
    <div class="page" style="max-width:900px">
      <app-page-header [title]="id() ? 'VEHICLES.EDIT' : 'VEHICLES.ADD'" icon="bi-truck" />
      <form class="card" [formGroup]="form" (ngSubmit)="save()" novalidate>
        <div class="card-body">
          <div class="form-grid">
            <div class="field span-4">
              <label for="plate">{{ 'VEHICLES.PLATE' | translate }} *</label>
              <input id="plate" class="input" formControlName="plate" />
              <app-field-error [control]="form.controls.plate" />
            </div>
            <div class="field span-4">
              <label for="make">{{ 'VEHICLES.MAKE' | translate }}</label>
              <input id="make" class="input" formControlName="make" />
            </div>
            <div class="field span-4">
              <label for="model">{{ 'VEHICLES.MODEL' | translate }}</label>
              <input id="model" class="input" formControlName="model" />
            </div>
            <div class="field span-4">
              <label for="year">{{ 'VEHICLES.YEAR' | translate }}</label>
              <input id="year" class="input" type="number" formControlName="year" />
              <app-field-error [control]="form.controls.year" />
            </div>
            <div class="field span-4">
              <label for="fuelType">{{ 'VEHICLES.FUEL' | translate }} *</label>
              <select id="fuelType" class="select" formControlName="fuelType">
                <option value="PETROL">{{ 'ENUM.FUEL.PETROL' | translate }}</option>
                <option value="DIESEL">{{ 'ENUM.FUEL.DIESEL' | translate }}</option>
              </select>
            </div>
            <div class="field span-4">
              <label for="engineLitres">{{ 'VEHICLES.ENGINE' | translate }}</label>
              <input id="engineLitres" class="input" type="number" step="0.1" formControlName="engineLitres" />
              <app-field-error [control]="form.controls.engineLitres" />
            </div>
            <div class="field span-4">
              <label for="tankLitres">{{ 'VEHICLES.TANK' | translate }}</label>
              <input id="tankLitres" class="input" type="number" step="1" formControlName="tankLitres" />
              <div class="field-hint">{{ 'VEHICLES.TANK_HINT' | translate }}</div>
              <app-field-error [control]="form.controls.tankLitres" />
            </div>
            <div class="field span-4">
              <label for="odometerKm">{{ 'VEHICLES.ODOMETER' | translate }}</label>
              <input id="odometerKm" class="input" type="number" formControlName="odometerKm" />
              <app-field-error [control]="form.controls.odometerKm" />
            </div>
            <div class="field span-4">
              <label for="adapterAddress">{{ 'VEHICLES.ADAPTER' | translate }}</label>
              <input id="adapterAddress" class="input ltr mono" formControlName="adapterAddress" placeholder="00:1D:A5:68:98:8B" />
              <div class="field-hint">{{ 'VEHICLES.ADAPTER_HINT' | translate }}</div>
              <app-field-error [control]="form.controls.adapterAddress" />
            </div>
          </div>
        </div>
        <div class="form-actions">
          <a class="btn btn-light" routerLink="/vehicles">{{ 'COMMON.CANCEL' | translate }}</a>
          <button type="submit" class="btn btn-primary" [disabled]="saving()">
            @if (saving()) { <span class="spinner"></span> } {{ 'COMMON.SAVE' | translate }}
          </button>
        </div>
      </form>
    </div>
  `
})
export class VehicleFormComponent implements OnInit {
  readonly id = input<string>();
  private readonly api = inject(ApiService);
  private readonly router = inject(Router);
  private readonly toast = inject(ToastService);

  readonly form = inject(FormBuilder).group({
    plate: ['', [Validators.required, Validators.maxLength(30)]],
    make: ['', Validators.maxLength(60)],
    model: ['', Validators.maxLength(60)],
    year: [null as number | null, [Validators.min(1980), Validators.max(2100)]],
    fuelType: ['PETROL' as FuelType, Validators.required],
    engineLitres: [null as number | null, [Validators.min(0.5), Validators.max(20)]],
    tankLitres: [null as number | null, [Validators.min(10), Validators.max(2000)]],
    odometerKm: [null as number | null, [Validators.min(0), Validators.max(5_000_000)]],
    adapterAddress: ['', Validators.pattern(ADAPTER_PATTERN)]
  });
  readonly saving = signal(false);

  ngOnInit(): void {
    const id = this.id();
    if (id) {
      this.api.get<Vehicle>(`/vehicles/${id}`).subscribe(v => this.form.patchValue(v));
    }
  }

  save(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.saving.set(true);
    const v = this.form.getRawValue();
    const body = { ...v, make: v.make || null, model: v.model || null, adapterAddress: v.adapterAddress || null };
    const id = this.id();
    const call = id ? this.api.put<Vehicle>(`/vehicles/${id}`, body) : this.api.post<Vehicle>('/vehicles', body);
    call.subscribe({
      next: () => {
        this.toast.success('COMMON.SAVED');
        this.router.navigate(['/vehicles']);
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
