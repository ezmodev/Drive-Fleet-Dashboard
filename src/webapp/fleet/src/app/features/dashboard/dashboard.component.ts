import { Component, OnInit, computed, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { forkJoin } from 'rxjs';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { Driver, Vehicle } from '../../core/models';
import { PageHeaderComponent } from '../../shared/ui.components';

/**
 * Fleet overview: the fleet's setup, what is still missing before the first shift, and the way to the live map.
 */
@Component({
  selector: 'app-dashboard',
  imports: [RouterLink, TranslatePipe, PageHeaderComponent],
  changeDetection: ChangeDetectionStrategy.Eager,
  template: `
    <div class="page">
      <app-page-header title="DASHBOARD.TITLE" subtitle="DASHBOARD.SUBTITLE" icon="bi-speedometer2" />
      @if (isManager) {
        <div class="kpi-grid">
          <div class="kpi"><div class="kpi-icon blue"><i class="bi bi-truck"></i></div>
            <div><div class="kpi-label">{{ 'DASHBOARD.VEHICLES' | translate }}</div><div class="kpi-value">{{ vehicles().length }}</div></div></div>
          <div class="kpi"><div class="kpi-icon green"><i class="bi bi-person-vcard"></i></div>
            <div><div class="kpi-label">{{ 'DASHBOARD.ACTIVE_DRIVERS' | translate }}</div><div class="kpi-value">{{ activeDrivers() }}</div></div></div>
          <div class="kpi"><div class="kpi-icon teal"><i class="bi bi-link-45deg"></i></div>
            <div><div class="kpi-label">{{ 'DASHBOARD.ASSIGNED' | translate }}</div><div class="kpi-value">{{ assigned() }}</div></div></div>
          <div class="kpi"><div class="kpi-icon amber"><i class="bi bi-bluetooth"></i></div>
            <div><div class="kpi-label">{{ 'DASHBOARD.NO_ADAPTER' | translate }}</div><div class="kpi-value">{{ noAdapter() }}</div></div></div>
        </div>

        <div class="card">
          <div class="card-header"><h3><i class="bi bi-list-check"></i>{{ 'DASHBOARD.SETUP' | translate }}</h3></div>
          <div class="card-body">
            <ul class="list-plain">
              <li><i class="bi" [class]="vehicles().length ? 'bi-check-circle-fill text-success' : 'bi-circle'"></i>
                <a routerLink="/vehicles/new">{{ 'DASHBOARD.STEP_VEHICLE' | translate }}</a></li>
              <li><i class="bi" [class]="drivers().length ? 'bi-check-circle-fill text-success' : 'bi-circle'"></i>
                <a routerLink="/drivers/new">{{ 'DASHBOARD.STEP_DRIVER' | translate }}</a></li>
              <li><i class="bi" [class]="assigned() ? 'bi-check-circle-fill text-success' : 'bi-circle'"></i>
                <a routerLink="/drivers">{{ 'DASHBOARD.STEP_ASSIGN' | translate }}</a></li>
              <li><i class="bi bi-circle"></i><span>{{ 'DASHBOARD.STEP_APP' | translate }}</span></li>
            </ul>
          </div>
        </div>

        <div class="card">
          <div class="empty-state">
            <i class="bi bi-map"></i>
            <h4>{{ 'DASHBOARD.LIVE_SOON' | translate }}</h4>
            <p class="muted">{{ 'DASHBOARD.LIVE_SOON_TEXT' | translate }}</p>
            <div class="d-flex gap-2 justify-content-center">
              <a class="btn btn-primary" routerLink="/live"><i class="bi bi-geo-alt"></i>{{ 'DASHBOARD.OPEN_LIVE' | translate }}</a>
              <a class="btn btn-light" routerLink="/alerts"><i class="bi bi-bell"></i>{{ 'DASHBOARD.OPEN_ALERTS' | translate }}</a>
            </div>
          </div>
        </div>
      }
    </div>
  `,
  styles: [`.list-plain li { display: flex; gap: 10px; align-items: center; padding: 6px 0; } .text-success { color: var(--success); }`]
})
export class DashboardComponent implements OnInit {
  private readonly api = inject(ApiService);
  readonly isManager = inject(AuthService).hasAnyRole(['MANAGER']);
  readonly vehicles = signal<Vehicle[]>([]);
  readonly drivers = signal<Driver[]>([]);
  readonly activeDrivers = computed(() => this.drivers().filter(d => d.status === 'ACTIVE').length);
  readonly assigned = computed(() => this.vehicles().filter(v => v.currentDriver).length);
  readonly noAdapter = computed(() => this.vehicles().filter(v => !v.adapterAddress).length);

  ngOnInit(): void {
    if (!this.isManager) {
      return;
    }
    forkJoin([this.api.get<Vehicle[]>('/vehicles'), this.api.get<Driver[]>('/drivers')]).subscribe(([vehicles, drivers]) => {
      this.vehicles.set(vehicles);
      this.drivers.set(drivers);
    });
  }
}
