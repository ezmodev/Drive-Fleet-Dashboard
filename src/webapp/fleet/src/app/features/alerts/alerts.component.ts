import { ChangeDetectionStrategy, Component, OnInit, computed, effect, inject, signal, untracked } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiService } from '../../core/api.service';
import { LiveService } from '../../core/live.service';
import { ToastService } from '../../core/toast.service';
import { errorMessage } from '../../core/errors';
import { FleetAlert } from '../../core/models';
import { AppDatePipe } from '../../shared/pipes';
import { PageHeaderComponent } from '../../shared/ui.components';
import { SEVERITY_TONE } from '../../shared/map';

/** Alerts from driving events, fault codes and phones gone quiet; new ones arrive live. */
@Component({
  selector: 'app-alerts',
  imports: [DecimalPipe, FormsModule, RouterLink, TranslatePipe, AppDatePipe, PageHeaderComponent],
  changeDetection: ChangeDetectionStrategy.Eager,
  template: `
    <div class="page">
      <app-page-header title="ALERTS.TITLE" subtitle="ALERTS.SUBTITLE" icon="bi-bell" />
      <div class="card">
        <div class="toolbar">
          <select class="select filter" [ngModel]="view()" (ngModelChange)="view.set($event); load()">
            <option value="open">{{ 'ALERTS.OPEN' | translate }}</option>
            <option value="all">{{ 'ALERTS.ALL' | translate }}</option>
          </select>
          <select class="select filter" [ngModel]="type()" (ngModelChange)="type.set($event)">
            <option value="">{{ 'ALERTS.ANY_TYPE' | translate }}</option>
            @for (t of types; track t) { <option [value]="t">{{ 'ENUM.ALERT.' + t | translate }}</option> }
          </select>
        </div>
        @if (shown().length) {
          <div class="grid-wrap">
            <table class="grid">
              <thead><tr>
                <th>{{ 'ALERTS.TYPE' | translate }}</th><th>{{ 'ALERTS.AT' | translate }}</th>
                <th>{{ 'ALERTS.DRIVER' | translate }}</th><th>{{ 'ALERTS.VEHICLE' | translate }}</th>
                <th>{{ 'ALERTS.DETAIL' | translate }}</th><th>{{ 'COMMON.ACTIONS' | translate }}</th>
              </tr></thead>
              <tbody>
                @for (a of shown(); track a.id) {
                  <tr>
                    <td><span class="badge" [class]="severityTone[a.severity]">{{ 'ENUM.ALERT.' + a.type | translate }}</span></td>
                    <td class="nowrap">{{ a.at | appDate: 'datetime' }}</td>
                    <td>{{ a.driverName || '—' }}</td>
                    <td>{{ a.plate || '—' }}</td>
                    <td>
                      @if (a.code) { <span class="mono ltr">{{ a.code }}</span> }
                      @else if (a.type === 'SPEEDING' && a.value !== null) { <span class="ltr">{{ a.value | number: '1.0-0' }} km/h</span> }
                      @else if (a.type === 'FUEL_GAP' && a.value !== null) { <a routerLink="/fuel">{{ 'FUEL.GAP_DETAIL' | translate: { litres: (a.value | number: '1.0-1') } }}</a> }
                      @else { — }
                      @if (a.lat !== null && a.lon !== null) {
                        <a style="margin-inline-start: 8px" target="_blank" rel="noopener" [href]="'https://www.openstreetmap.org/?mlat=' + a.lat + '&mlon=' + a.lon + '#map=17/' + a.lat + '/' + a.lon">
                          <i class="bi bi-geo-alt"></i>{{ 'ALERTS.MAP' | translate }}</a>
                      }
                    </td>
                    <td class="nowrap">
                      @if (a.acknowledgedAt) { <span class="muted"><i class="bi bi-check2"></i> {{ a.acknowledgedAt | appDate: 'datetime' }}</span> }
                      @else { <button type="button" class="btn btn-sm btn-light" (click)="ack(a)"><i class="bi bi-check2"></i>{{ 'ALERTS.ACK' | translate }}</button> }
                    </td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
        } @else if (!loading()) {
          <div class="empty-state"><i class="bi bi-bell-slash"></i><h4>{{ 'ALERTS.EMPTY' | translate }}</h4></div>
        }
      </div>
    </div>
  `
})
export class AlertsComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly live = inject(LiveService);
  private readonly toast = inject(ToastService);

  readonly types = ['CRASH', 'SPEEDING', 'HARSH_BRAKE', 'HARSH_ACCEL', 'FAULT', 'DTC', 'TRACKING_GAP', 'OFFLINE', 'FUEL_GAP'];
  readonly severityTone = SEVERITY_TONE;
  readonly view = signal<'open' | 'all'>('open');
  readonly type = signal('');
  readonly loading = signal(true);
  private readonly history = signal<FleetAlert[]>([]);

  /** Open alerts come from the live service, so new ones appear without reloading. */
  readonly shown = computed(() => {
    const list = this.view() === 'open' ? this.live.openAlerts() : this.history();
    return list.filter(a => !this.type() || a.type === this.type());
  });

  constructor() {
    effect(() => {
      const alert = this.live.incoming();
      if (alert) {
        untracked(() => this.history.update(list => [alert, ...list.filter(a => a.id !== alert.id)]));
      }
    });
  }

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    if (this.view() === 'open') {
      this.live.reload();
      this.loading.set(false);
      return;
    }
    this.loading.set(true);
    this.api.get<FleetAlert[]>('/alerts', { limit: 500 }).subscribe({
      next: list => { this.history.set(list); this.loading.set(false); },
      error: () => this.loading.set(false)
    });
  }

  ack(alert: FleetAlert): void {
    this.api.post<FleetAlert>(`/alerts/${alert.id}/ack`).subscribe({
      next: done => {
        this.live.acknowledged(done);
        this.history.update(list => list.map(a => (a.id === done.id ? done : a)));
      },
      error: err => this.toast.error(errorMessage(err))
    });
  }
}
