import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiService } from '../../core/api.service';
import { ToastService } from '../../core/toast.service';
import { errorMessage } from '../../core/errors';
import { Driver, Trip } from '../../core/models';
import { AppDatePipe } from '../../shared/pipes';
import { PageHeaderComponent } from '../../shared/ui.components';
import { duration, isoDay, km, scoreTone } from './trip-format';

/** Trips and driver scores, filtered by days and driver. */
@Component({
  selector: 'app-trips-list',
  imports: [DecimalPipe, FormsModule, TranslatePipe, AppDatePipe, PageHeaderComponent],
  changeDetection: ChangeDetectionStrategy.Eager,
  template: `
    <div class="page">
      <app-page-header title="TRIPS.TITLE" subtitle="TRIPS.SUBTITLE" icon="bi-signpost-split" />
      <div class="kpi-grid">
        <div class="kpi"><div class="kpi-icon blue"><i class="bi bi-signpost-split"></i></div>
          <div><div class="kpi-label">{{ 'TRIPS.COUNT' | translate }}</div><div class="kpi-value">{{ trips().length }}</div></div></div>
        <div class="kpi"><div class="kpi-icon teal"><i class="bi bi-rulers"></i></div>
          <div><div class="kpi-label">{{ 'TRIPS.TOTAL_KM' | translate }}</div><div class="kpi-value">{{ totalKm() | number: '1.0-0' }}</div></div></div>
        <div class="kpi"><div class="kpi-icon amber"><i class="bi bi-fuel-pump"></i></div>
          <div><div class="kpi-label">{{ 'TRIPS.TOTAL_LITRES' | translate }}</div><div class="kpi-value">{{ totalLitres() | number: '1.0-1' }}</div></div></div>
        <div class="kpi"><div class="kpi-icon green"><i class="bi bi-star"></i></div>
          <div><div class="kpi-label">{{ 'TRIPS.AVG_SCORE' | translate }}</div><div class="kpi-value">{{ avgScore() ?? '—' }}</div></div></div>
      </div>
      <div class="card">
        <div class="toolbar">
          <label class="muted">{{ 'COMMON.FROM' | translate }}</label>
          <input class="input filter" type="date" [ngModel]="from()" (ngModelChange)="from.set($event); load()" />
          <label class="muted">{{ 'COMMON.TO' | translate }}</label>
          <input class="input filter" type="date" [ngModel]="to()" (ngModelChange)="to.set($event); load()" />
          <select class="select filter" [ngModel]="driverId()" (ngModelChange)="driverId.set($event); load()">
            <option [ngValue]="null">{{ 'TRIPS.ALL_DRIVERS' | translate }}</option>
            @for (d of drivers(); track d.id) { <option [ngValue]="d.id">{{ d.name }}</option> }
          </select>
        </div>
        @if (trips().length) {
          <div class="grid-wrap">
            <table class="grid">
              <thead><tr>
                <th>{{ 'TRIPS.STARTED' | translate }}</th><th>{{ 'TRIPS.DRIVER' | translate }}</th><th>{{ 'TRIPS.VEHICLE' | translate }}</th>
                <th>{{ 'TRIPS.DURATION' | translate }}</th><th>{{ 'TRIPS.KM' | translate }}</th><th>{{ 'TRIPS.LITRES' | translate }}</th>
                <th>{{ 'TRIPS.EVENTS' | translate }}</th><th>{{ 'TRIPS.SCORE' | translate }}</th>
              </tr></thead>
              <tbody>
                @for (t of trips(); track t.id) {
                  <tr class="clickable" (click)="open(t)">
                    <td class="nowrap">{{ t.startedAt | appDate: 'datetime' }}</td>
                    <td><span class="cell-main">{{ t.driverName }}</span></td>
                    <td>{{ t.plate || '—' }}</td>
                    <td class="ltr">{{ duration(t) }}</td>
                    <td class="ltr">{{ km(t.meters) }}</td>
                    <td class="ltr">{{ t.litres === null ? '—' : (t.litres | number: '1.1-1') }}</td>
                    <td class="nowrap">
                      <span [title]="'TRIPS.HARSH' | translate"><i class="bi bi-exclamation-triangle"></i> {{ (t.harshBrakes ?? 0) + (t.harshAccels ?? 0) }}</span>
                      <span style="margin-inline-start: 8px" [title]="'TRIPS.OVER_SPEED' | translate"><i class="bi bi-speedometer"></i> {{ t.overSpeedCount ?? 0 }}</span>
                    </td>
                    <td><span class="badge plain" [class]="scoreTone(t.score)">{{ t.score ?? '—' }}</span></td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
        } @else if (!loading()) {
          <div class="empty-state"><i class="bi bi-signpost-split"></i><h4>{{ 'TRIPS.EMPTY' | translate }}</h4></div>
        }
      </div>
    </div>
  `
})
export class TripsListComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly router = inject(Router);
  private readonly toast = inject(ToastService);

  readonly km = km;
  readonly duration = duration;
  readonly scoreTone = scoreTone;
  readonly trips = signal<Trip[]>([]);
  readonly drivers = signal<Driver[]>([]);
  readonly loading = signal(true);
  readonly from = signal(isoDay(new Date(Date.now() - 6 * 86_400_000)));
  readonly to = signal(isoDay(new Date()));
  readonly driverId = signal<number | null>(null);

  readonly totalKm = computed(() => this.trips().reduce((sum, t) => sum + (t.meters ?? 0), 0) / 1000);
  readonly totalLitres = computed(() => this.trips().reduce((sum, t) => sum + (t.litres ?? 0), 0));
  readonly avgScore = computed(() => {
    const scored = this.trips().filter(t => t.score !== null);
    return scored.length ? Math.round(scored.reduce((sum, t) => sum + t.score!, 0) / scored.length) : null;
  });

  ngOnInit(): void {
    this.api.get<Driver[]>('/drivers').subscribe(list => this.drivers.set(list));
    this.load();
  }

  load(): void {
    if (!this.from() || !this.to() || this.from() > this.to()) {
      return;
    }
    this.loading.set(true);
    // whole local days: from 00:00 of the first to 00:00 after the last
    const from = new Date(`${this.from()}T00:00:00`).toISOString();
    const to = new Date(new Date(`${this.to()}T00:00:00`).getTime() + 86_400_000).toISOString();
    this.api.get<Trip[]>('/trips', { from, to, driverId: this.driverId() }).subscribe({
      next: list => { this.trips.set(list); this.loading.set(false); },
      error: err => { this.loading.set(false); this.toast.error(errorMessage(err)); }
    });
  }

  open(trip: Trip): void {
    this.router.navigate(['/trips', trip.id]);
  }
}
