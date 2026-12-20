import { ChangeDetectionStrategy, Component, HostListener, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { FormBuilder, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Observable, of, switchMap } from 'rxjs';
import { ApiService } from '../../core/api.service';
import { ConfirmService } from '../../core/confirm.service';
import { ToastService } from '../../core/toast.service';
import { applyServerErrors, errorMessage } from '../../core/errors';
import { Driver, FuelFillup, FuelReport, Vehicle, VehicleFuel } from '../../core/models';
import { AppDatePipe, MoneyPipe } from '../../shared/pipes';
import { FieldErrorComponent, PageHeaderComponent } from '../../shared/ui.components';
import { isoDay } from '../trips/trip-format';

const CHECK_TONE: Record<string, string> = { OK: 'tone-success', GAP: 'tone-danger', UNKNOWN: 'tone-neutral' };
/** The server takes receipts up to 5 MB; bigger or unusual photos are shrunk to a JPEG first. */
const MAX_RECEIPT_BYTES = 5 * 1024 * 1024;
const RECEIPT_TYPES = ['image/jpeg', 'image/png', 'image/webp'];

/** Fuel fill-ups with their receipt photo, compared with the fuel the engine measured (catches fuel theft). */
@Component({
  selector: 'app-fuel',
  imports: [DecimalPipe, FormsModule, ReactiveFormsModule, TranslatePipe, AppDatePipe, MoneyPipe, FieldErrorComponent, PageHeaderComponent],
  changeDetection: ChangeDetectionStrategy.Eager,
  template: `
    <div class="page">
      <app-page-header title="FUEL.TITLE" subtitle="FUEL.SUBTITLE" icon="bi-fuel-pump">
        <button class="btn btn-primary" type="button" (click)="toggleForm()">
          <i class="bi" [class.bi-plus-lg]="!showForm()" [class.bi-x-lg]="showForm()"></i>
          {{ (showForm() ? 'COMMON.CANCEL' : 'FUEL.ADD') | translate }}
        </button>
      </app-page-header>

      @if (showForm()) {
        <form class="card" [formGroup]="form" (ngSubmit)="save()" novalidate>
          <div class="card-header"><h3 class="section-title">{{ 'FUEL.ADD' | translate }}</h3></div>
          <div class="card-body">
            <div class="form-grid">
              <div class="field span-4">
                <label for="fVehicle">{{ 'FUEL.VEHICLE' | translate }} *</label>
                <select id="fVehicle" class="select" formControlName="vehicleId">
                  <option [ngValue]="null">—</option>
                  @for (v of vehicles(); track v.id) { <option [ngValue]="v.id">{{ v.plate }}</option> }
                </select>
                <app-field-error [control]="form.controls.vehicleId" />
              </div>
              <div class="field span-4">
                <label for="fDriver">{{ 'FUEL.DRIVER' | translate }}</label>
                <select id="fDriver" class="select" formControlName="driverId">
                  <option [ngValue]="null">—</option>
                  @for (d of drivers(); track d.id) { <option [ngValue]="d.id">{{ d.name }}</option> }
                </select>
              </div>
              <div class="field span-4">
                <label for="fAt">{{ 'FUEL.FILLED_AT' | translate }} *</label>
                <input id="fAt" class="input" type="datetime-local" formControlName="filledAt" />
                <app-field-error [control]="form.controls.filledAt" />
              </div>
              <div class="field span-3">
                <label for="fLitres">{{ 'FUEL.LITRES' | translate }} *</label>
                <input id="fLitres" class="input" type="number" step="0.01" formControlName="litres" />
                <app-field-error [control]="form.controls.litres" />
              </div>
              <div class="field span-3">
                <label for="fAmount">{{ 'FUEL.AMOUNT' | translate }}</label>
                <input id="fAmount" class="input" type="number" step="0.01" formControlName="amount" />
                <app-field-error [control]="form.controls.amount" />
              </div>
              <div class="field span-3">
                <label for="fOdo">{{ 'FUEL.ODOMETER' | translate }}</label>
                <input id="fOdo" class="input" type="number" formControlName="odometerKm" />
                <app-field-error [control]="form.controls.odometerKm" />
              </div>
              <div class="field span-3" style="justify-content: end">
                <label class="check"><input type="checkbox" formControlName="fullTank" /> {{ 'FUEL.FULL_TANK' | translate }}</label>
                <div class="field-hint">{{ 'FUEL.FULL_TANK_HINT' | translate }}</div>
              </div>
              <div class="field span-4">
                <label for="fStation">{{ 'FUEL.STATION' | translate }}</label>
                <input id="fStation" class="input" formControlName="station" />
                <app-field-error [control]="form.controls.station" />
              </div>
              <div class="field span-4">
                <label for="fNote">{{ 'FUEL.NOTE' | translate }}</label>
                <input id="fNote" class="input" formControlName="note" />
                <app-field-error [control]="form.controls.note" />
              </div>
              <div class="field span-4">
                <label for="fReceipt">{{ 'FUEL.RECEIPT' | translate }}</label>
                <input id="fReceipt" class="input" type="file" accept="image/*" (change)="pickReceipt($event)" />
              </div>
            </div>
          </div>
          <div class="form-actions">
            <button type="button" class="btn btn-light" (click)="toggleForm()">{{ 'COMMON.CANCEL' | translate }}</button>
            <button type="submit" class="btn btn-primary" [disabled]="saving()">
              @if (saving()) { <span class="spinner"></span> } {{ 'COMMON.SAVE' | translate }}
            </button>
          </div>
        </form>
      }

      <div class="kpi-grid">
        <div class="kpi"><div class="kpi-icon amber"><i class="bi bi-fuel-pump"></i></div>
          <div><div class="kpi-label">{{ 'FUEL.BOUGHT' | translate }}</div><div class="kpi-value"><span class="ltr">{{ totalLitres() | number: '1.0-1' }} L</span></div></div></div>
        <div class="kpi"><div class="kpi-icon blue"><i class="bi bi-cash-coin"></i></div>
          <div><div class="kpi-label">{{ 'FUEL.SPENT' | translate }}</div><div class="kpi-value">{{ totalAmount() | money }}</div></div></div>
        <div class="kpi"><div class="kpi-icon teal"><i class="bi bi-cpu"></i></div>
          <div><div class="kpi-label">{{ 'FUEL.MEASURED' | translate }}</div><div class="kpi-value"><span class="ltr">{{ totalEngine() | number: '1.0-1' }} L</span></div></div></div>
        <div class="kpi"><div class="kpi-icon red"><i class="bi bi-exclamation-octagon"></i></div>
          <div><div class="kpi-label">{{ 'FUEL.GAPS' | translate }}</div><div class="kpi-value">{{ gaps() }}</div></div></div>
      </div>

      <div class="card">
        <div class="toolbar">
          <label class="muted">{{ 'COMMON.FROM' | translate }}</label>
          <input class="input filter" type="date" [ngModel]="from()" (ngModelChange)="from.set($event); load()" />
          <label class="muted">{{ 'COMMON.TO' | translate }}</label>
          <input class="input filter" type="date" [ngModel]="to()" (ngModelChange)="to.set($event); load()" />
          <select class="select filter" [ngModel]="vehicleId()" (ngModelChange)="vehicleId.set($event); load()">
            <option [ngValue]="null">{{ 'FUEL.ALL_VEHICLES' | translate }}</option>
            @for (v of vehicles(); track v.id) { <option [ngValue]="v.id">{{ v.plate }}</option> }
          </select>
          <select class="select filter" [ngModel]="driverId()" (ngModelChange)="driverId.set($event); load()">
            <option [ngValue]="null">{{ 'TRIPS.ALL_DRIVERS' | translate }}</option>
            @for (d of drivers(); track d.id) { <option [ngValue]="d.id">{{ d.name }}</option> }
          </select>
        </div>
        @if (report()?.vehicles?.length) {
          <div class="grid-wrap">
            <table class="grid">
              <thead><tr>
                <th>{{ 'FUEL.VEHICLE' | translate }}</th><th>{{ 'FUEL.FILLUPS' | translate }}</th>
                <th>{{ 'FUEL.BOUGHT' | translate }}</th><th>{{ 'FUEL.SPENT' | translate }}</th>
                <th>{{ 'FUEL.MEASURED' | translate }}</th><th>{{ 'FUEL.KM' | translate }}</th><th>{{ 'FUEL.PER_100' | translate }}</th>
              </tr></thead>
              <tbody>
                @for (v of report()!.vehicles; track v.vehicleId) {
                  <tr>
                    <td><span class="cell-main">{{ v.plate }}</span></td>
                    <td>{{ v.fillups }}</td>
                    <td class="ltr">{{ v.litres | number: '1.0-1' }} L</td>
                    <td class="ltr">{{ v.amount | money }}</td>
                    <td class="ltr">{{ v.engineLitres | number: '1.0-1' }} L</td>
                    <td class="ltr">{{ v.km | number: '1.0-0' }}</td>
                    <td class="ltr">{{ per100(v) }}</td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
        }
      </div>

      <div class="card">
        <div class="card-header">
          <h3 class="section-title">{{ 'FUEL.FILLUPS_TITLE' | translate }}</h3>
          @if (report()) { <span class="muted">{{ 'FUEL.GAP_RULE' | translate: { pct: report()!.gapPct } }}</span> }
        </div>
        @if (report()?.fillups?.length) {
          <div class="grid-wrap">
            <table class="grid">
              <thead><tr>
                <th>{{ 'FUEL.FILLED_AT' | translate }}</th><th>{{ 'FUEL.VEHICLE' | translate }}</th><th>{{ 'FUEL.DRIVER' | translate }}</th>
                <th>{{ 'FUEL.LITRES' | translate }}</th><th>{{ 'FUEL.AMOUNT' | translate }}</th><th>{{ 'FUEL.PRICE' | translate }}</th>
                <th>{{ 'FUEL.CHECK' | translate }}</th><th>{{ 'COMMON.ACTIONS' | translate }}</th>
              </tr></thead>
              <tbody>
                @for (f of report()!.fillups; track f.id) {
                  <tr>
                    <td class="nowrap">
                      {{ f.filledAt | appDate: 'datetime' }}
                      @if (f.station) { <div class="cell-sub">{{ f.station }}</div> }
                    </td>
                    <td class="nowrap">{{ f.plate }}</td>
                    <td>
                      {{ f.driverName || '—' }}
                      <div class="cell-sub">{{ 'FUEL.SOURCE.' + f.source | translate }}@if (!f.fullTank) { · {{ 'FUEL.PARTIAL' | translate }} }</div>
                    </td>
                    <td class="ltr">{{ f.litres | number: '1.0-2' }}</td>
                    <td class="ltr">{{ f.amount === null ? '—' : (f.amount | money) }}</td>
                    <td class="ltr">{{ f.pricePerLitre === null ? '—' : (f.pricePerLitre | number: '1.2-2') }}</td>
                    <td>
                      <span class="badge" [class]="checkTone[f.check.status]">{{ 'FUEL.STATUS.' + f.check.status | translate }}</span>
                      <div class="cell-sub">{{ checkDetail(f) }}</div>
                    </td>
                    <td class="nowrap">
                      @if (f.hasReceipt) {
                        <button class="btn-icon tone-primary" type="button" [title]="'FUEL.VIEW_RECEIPT' | translate" (click)="showReceipt(f)"><i class="bi bi-receipt"></i></button>
                      } @else {
                        <span class="muted" [title]="'FUEL.NO_RECEIPT' | translate"><i class="bi bi-receipt-cutoff"></i></span>
                      }
                      <button class="btn-icon tone-danger" type="button" [title]="'COMMON.DELETE' | translate" (click)="remove(f)"><i class="bi bi-trash"></i></button>
                    </td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
        } @else if (!loading()) {
          <div class="empty-state"><i class="bi bi-fuel-pump"></i><h4>{{ 'FUEL.EMPTY' | translate }}</h4><p class="muted">{{ 'FUEL.EMPTY_HINT' | translate }}</p></div>
        }
      </div>
    </div>

    @if (receiptUrl()) {
      <div class="modal-backdrop-custom" (click)="closeReceipt()" role="dialog" aria-modal="true">
        <div class="modal-card" style="width: min(720px, 100%)" (click)="$event.stopPropagation()">
          <div class="card-header">
            <h3 class="section-title">{{ 'FUEL.RECEIPT' | translate }}</h3>
            <button class="btn-icon" type="button" (click)="closeReceipt()" [title]="'COMMON.CLOSE' | translate"><i class="bi bi-x-lg"></i></button>
          </div>
          <div style="max-height: 75vh; overflow: auto; text-align: center; background: var(--surface-alt)">
            <img [src]="receiptUrl()" [alt]="'FUEL.RECEIPT' | translate" style="max-width: 100%" />
          </div>
        </div>
      </div>
    }
  `
})
export class FuelComponent implements OnInit, OnDestroy {
  private readonly api = inject(ApiService);
  private readonly http = inject(HttpClient);
  private readonly toast = inject(ToastService);
  private readonly confirm = inject(ConfirmService);
  private readonly translate = inject(TranslateService);

  readonly checkTone = CHECK_TONE;
  readonly report = signal<FuelReport | null>(null);
  readonly vehicles = signal<Vehicle[]>([]);
  readonly drivers = signal<Driver[]>([]);
  readonly loading = signal(true);
  readonly saving = signal(false);
  readonly showForm = signal(false);
  readonly receiptUrl = signal<string | null>(null);
  readonly from = signal(isoDay(new Date(Date.now() - 29 * 86_400_000)));
  readonly to = signal(isoDay(new Date()));
  readonly vehicleId = signal<number | null>(null);
  readonly driverId = signal<number | null>(null);
  private receiptFile: File | null = null;

  readonly form = inject(FormBuilder).group({
    vehicleId: [null as number | null, Validators.required],
    driverId: [null as number | null],
    filledAt: [localNow(), Validators.required],
    litres: [null as number | null, [Validators.required, Validators.min(0.5), Validators.max(2000)]],
    amount: [null as number | null, [Validators.min(0), Validators.max(10_000_000)]],
    odometerKm: [null as number | null, [Validators.min(0), Validators.max(5_000_000)]],
    fullTank: [true],
    station: ['', Validators.maxLength(80)],
    note: ['', Validators.maxLength(300)]
  });

  readonly totalLitres = computed(() => (this.report()?.vehicles ?? []).reduce((sum, v) => sum + v.litres, 0));
  readonly totalAmount = computed(() => (this.report()?.vehicles ?? []).reduce((sum, v) => sum + v.amount, 0));
  readonly totalEngine = computed(() => (this.report()?.vehicles ?? []).reduce((sum, v) => sum + v.engineLitres, 0));
  readonly gaps = computed(() => (this.report()?.fillups ?? []).filter(f => f.check.status === 'GAP').length);

  ngOnInit(): void {
    this.api.get<Vehicle[]>('/vehicles').subscribe(list => this.vehicles.set(list));
    this.api.get<Driver[]>('/drivers').subscribe(list => this.drivers.set(list));
    this.load();
  }

  ngOnDestroy(): void {
    this.closeReceipt();
  }

  @HostListener('document:keydown.escape')
  onEscape(): void {
    this.closeReceipt();
  }

  load(): void {
    if (!this.from() || !this.to() || this.from() > this.to()) {
      return;
    }
    this.loading.set(true);
    const from = new Date(`${this.from()}T00:00:00`).toISOString();
    const to = new Date(new Date(`${this.to()}T00:00:00`).getTime() + 86_400_000).toISOString();
    this.api.get<FuelReport>('/fuel-fillups', { from, to, vehicleId: this.vehicleId(), driverId: this.driverId() }).subscribe({
      next: report => { this.report.set(report); this.loading.set(false); },
      error: err => { this.loading.set(false); this.toast.error(errorMessage(err)); }
    });
  }

  per100(v: VehicleFuel): string {
    return v.km > 0 && v.engineLitres > 0 ? (v.engineLitres / v.km * 100).toFixed(1) : '—';
  }

  /** One line on what the fill-up was compared with. */
  checkDetail(f: FuelFillup): string {
    const c = f.check;
    const parts: string[] = [];
    if (c.engineLitres !== null && c.sinceAt) {
      parts.push(this.translate.instant('FUEL.ENGINE_SINCE', { litres: c.engineLitres.toFixed(1) }));
    }
    if (c.tankRiseLitres !== null) {
      parts.push(this.translate.instant('FUEL.TANK_ROSE', { litres: c.tankRiseLitres.toFixed(1) }));
    }
    if (!parts.length) {
      if (!c.sinceAt) parts.push(this.translate.instant('FUEL.WHY_FIRST'));
      else if (!f.fullTank) parts.push(this.translate.instant('FUEL.WHY_PARTIAL'));
      else if (c.tripsWithoutFuel) parts.push(this.translate.instant('FUEL.WHY_NO_FUEL_DATA', { n: c.tripsWithoutFuel }));
      else parts.push(this.translate.instant('FUEL.WHY_NO_DATA'));
    }
    return parts.join(' · ');
  }

  toggleForm(): void {
    this.showForm.update(open => !open);
    if (this.showForm()) {
      this.receiptFile = null;
      this.form.reset({ vehicleId: this.vehicleId(), driverId: this.driverId(), filledAt: localNow(), fullTank: true, station: '', note: '' });
    }
  }

  pickReceipt(event: Event): void {
    this.receiptFile = (event.target as HTMLInputElement).files?.[0] ?? null;
  }

  save(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.saving.set(true);
    const v = this.form.getRawValue();
    const id = crypto.randomUUID();
    const body = {
      id, vehicleId: v.vehicleId, driverId: v.driverId, filledAt: new Date(v.filledAt!).getTime(),
      litres: v.litres, amount: v.amount, odometerKm: v.odometerKm, fullTank: v.fullTank,
      station: v.station || null, note: v.note || null
    };
    const file = this.receiptFile;
    this.api.post('/fuel-fillups', body).pipe(
      switchMap(() => file ? this.uploadReceipt(id, file) : of(null))
    ).subscribe({
      next: () => {
        this.saving.set(false);
        this.showForm.set(false);
        this.toast.success('COMMON.SAVED');
        this.load();
      },
      error: err => {
        this.saving.set(false);
        if (!applyServerErrors(this.form, err)) {
          this.toast.error(errorMessage(err));
        }
        this.load();
      }
    });
  }

  showReceipt(f: FuelFillup): void {
    this.http.get(this.api.url(`/fuel-fillups/${f.id}/receipt`), { responseType: 'blob' }).subscribe({
      next: blob => { this.closeReceipt(); this.receiptUrl.set(URL.createObjectURL(blob)); },
      error: err => this.toast.error(errorMessage(err))
    });
  }

  closeReceipt(): void {
    const url = this.receiptUrl();
    if (url) {
      URL.revokeObjectURL(url);
      this.receiptUrl.set(null);
    }
  }

  async remove(f: FuelFillup): Promise<void> {
    if (!(await this.confirm.ask({ title: 'FUEL.DELETE', message: 'FUEL.DELETE_CONFIRM', params: { plate: f.plate, litres: f.litres } }))) {
      return;
    }
    this.api.delete(`/fuel-fillups/${f.id}`).subscribe({
      next: () => { this.toast.success('COMMON.SAVED'); this.load(); },
      error: err => this.toast.error(errorMessage(err))
    });
  }

  private uploadReceipt(id: string, file: File): Observable<unknown> {
    return new Observable<Blob>(subscriber => {
      prepareReceipt(file).then(blob => { subscriber.next(blob); subscriber.complete(); }, e => subscriber.error(e));
    }).pipe(switchMap(blob => this.http.put(this.api.url(`/fuel-fillups/${id}/receipt`), blob,
      { headers: { 'Content-Type': blob.type } })));
  }
}

/** Now as a datetime-local value (local time, minutes). */
function localNow(): string {
  const d = new Date();
  return new Date(d.getTime() - d.getTimezoneOffset() * 60_000).toISOString().slice(0, 16);
}

/** Small JPEG/PNG/WebP photos go as they are; anything else is redrawn as a JPEG at most 1600 px wide. */
async function prepareReceipt(file: File): Promise<Blob> {
  if (RECEIPT_TYPES.includes(file.type) && file.size <= MAX_RECEIPT_BYTES / 3) {
    return file;
  }
  const bitmap = await createImageBitmap(file);
  const scale = Math.min(1, 1600 / Math.max(bitmap.width, bitmap.height));
  const canvas = document.createElement('canvas');
  canvas.width = Math.round(bitmap.width * scale);
  canvas.height = Math.round(bitmap.height * scale);
  canvas.getContext('2d')!.drawImage(bitmap, 0, 0, canvas.width, canvas.height);
  bitmap.close();
  return new Promise((resolve, reject) =>
    canvas.toBlob(blob => blob ? resolve(blob) : reject(new Error('receipt')), 'image/jpeg', 0.8));
}
