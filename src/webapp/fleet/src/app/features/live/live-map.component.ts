import { AfterViewInit, ChangeDetectionStrategy, Component, ElementRef, OnDestroy, computed, effect, inject, signal, viewChild } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import * as L from 'leaflet';
import { LiveService } from '../../core/live.service';
import { LiveDriver, LiveStatus } from '../../core/models';
import { AppDatePipe } from '../../shared/pipes';
import { PageHeaderComponent } from '../../shared/ui.components';
import { STATUS_TONE, createMap, escapeHtml, vehicleIcon } from '../../shared/map';

/** Live map: every tracked driver of the company, moved by server-sent events (LiveService). */
@Component({
  selector: 'app-live-map',
  imports: [DecimalPipe, FormsModule, TranslatePipe, AppDatePipe, PageHeaderComponent],
  changeDetection: ChangeDetectionStrategy.Eager,
  template: `
    <div class="page">
      <app-page-header title="LIVE.TITLE" subtitle="LIVE.SUBTITLE" icon="bi-geo-alt" />
      <div class="kpi-grid">
        @for (s of statuses; track s) {
          <button type="button" class="kpi kpi-button" [class.active]="filter() === s" (click)="filter.set(filter() === s ? null : s)">
            <div class="kpi-icon" [class]="kpiColor[s]"><i class="bi" [class]="kpiIcon[s]"></i></div>
            <div><div class="kpi-label">{{ 'ENUM.LIVE_STATUS.' + s | translate }}</div><div class="kpi-value">{{ counts()[s] }}</div></div>
          </button>
        }
      </div>
      <div class="live-layout">
        <div class="card live-list">
          <div class="toolbar">
            <input class="input search" type="search" [ngModel]="query()" (ngModelChange)="query.set($event)" [placeholder]="'LIVE.SEARCH' | translate" />
          </div>
          @for (d of shown(); track d.driverId) {
            <button type="button" class="live-row" [class.selected]="selected() === d.driverId" (click)="focus(d)">
              <span class="live-row-main">
                <b>{{ d.driverName }}</b>
                <small class="muted">{{ d.plate || ('LIVE.NO_VEHICLE' | translate) }}</small>
              </span>
              <span class="live-row-side">
                <span class="badge" [class]="tone[d.status]">{{ 'ENUM.LIVE_STATUS.' + d.status | translate }}</span>
                @if (d.status === 'DRIVING' && d.kmh !== null) { <small class="ltr">{{ d.kmh | number: '1.0-0' }} km/h</small> }
                @else { <small class="muted">{{ lastSeen(d) | appDate: 'datetime' }}</small> }
              </span>
            </button>
          } @empty {
            <div class="empty-state"><i class="bi bi-phone"></i><h4>{{ 'LIVE.EMPTY' | translate }}</h4>
              <p class="muted">{{ 'LIVE.EMPTY_TEXT' | translate }}</p></div>
          }
        </div>
        <div class="card live-map-card"><div #map class="map" dir="ltr"></div></div>
      </div>
    </div>
  `,
  styles: [`
    .live-layout { display: grid; grid-template-columns: 340px 1fr; gap: 16px; }
    @media (max-width: 992px) { .live-layout { grid-template-columns: 1fr; } }
    .live-list { max-height: 640px; overflow: auto; }
    .live-map-card { padding: 0; overflow: hidden; }
    .map { height: 640px; width: 100%; }
    .live-row { display: flex; justify-content: space-between; gap: 10px; width: 100%; padding: 12px 16px; border: 0; border-bottom: 1px solid var(--border); background: transparent; text-align: start; font: inherit; color: inherit; cursor: pointer; }
    .live-row:hover, .live-row.selected { background: var(--primary-50); }
    .live-row-main, .live-row-side { display: flex; flex-direction: column; gap: 4px; }
    .live-row-side { align-items: flex-end; }
    .kpi-button { background: var(--surface); border: 1px solid transparent; font: inherit; color: inherit; text-align: start; cursor: pointer; }
    .kpi-button.active { border-color: var(--primary); }
  `]
})
export class LiveMapComponent implements AfterViewInit, OnDestroy {
  private readonly live = inject(LiveService);
  private readonly translate = inject(TranslateService);
  private readonly mapElement = viewChild.required<ElementRef<HTMLElement>>('map');

  readonly statuses: LiveStatus[] = ['DRIVING', 'ON_SHIFT', 'OFFLINE', 'OFF_SHIFT'];
  readonly tone = STATUS_TONE;
  readonly kpiColor: Record<LiveStatus, string> = { DRIVING: 'green', ON_SHIFT: 'blue', OFFLINE: 'amber', OFF_SHIFT: 'teal' };
  readonly kpiIcon: Record<LiveStatus, string> = { DRIVING: 'bi-truck', ON_SHIFT: 'bi-person-check', OFFLINE: 'bi-wifi-off', OFF_SHIFT: 'bi-moon' };
  readonly filter = signal<LiveStatus | null>(null);
  readonly query = signal('');
  readonly selected = signal<number | null>(null);

  readonly counts = computed(() => {
    const counts: Record<LiveStatus, number> = { DRIVING: 0, ON_SHIFT: 0, OFFLINE: 0, OFF_SHIFT: 0 };
    this.live.drivers().forEach(d => counts[d.status]++);
    return counts;
  });
  readonly shown = computed(() => {
    const q = this.query().trim().toLowerCase();
    const order = this.statuses;
    return this.live.drivers()
      .filter(d => !this.filter() || d.status === this.filter())
      .filter(d => !q || [d.driverName, d.plate].some(x => x?.toLowerCase().includes(q)))
      .sort((a, b) => order.indexOf(a.status) - order.indexOf(b.status) || a.driverName.localeCompare(b.driverName));
  });

  private map?: L.Map;
  private readonly markers = new Map<number, L.Marker>();
  private fitted = false;

  constructor() {
    effect(() => this.draw(this.shown()));
  }

  ngAfterViewInit(): void {
    this.map = createMap(this.mapElement().nativeElement);
    this.draw(this.shown());
  }

  ngOnDestroy(): void {
    this.map?.remove();
  }

  focus(driver: LiveDriver): void {
    this.selected.set(driver.driverId);
    const marker = this.markers.get(driver.driverId);
    if (marker && this.map) {
      this.map.flyTo(marker.getLatLng(), Math.max(this.map.getZoom(), 15));
      marker.openPopup();
    }
  }

  lastSeen(d: LiveDriver): string | null {
    if (!d.positionAt) return d.heartbeatAt;
    if (!d.heartbeatAt) return d.positionAt;
    return d.positionAt > d.heartbeatAt ? d.positionAt : d.heartbeatAt;
  }

  private draw(drivers: LiveDriver[]): void {
    if (!this.map) {
      return;
    }
    const seen = new Set<number>();
    for (const d of drivers) {
      if (d.lat === null || d.lon === null) {
        continue;
      }
      seen.add(d.driverId);
      const position: L.LatLngTuple = [d.lat, d.lon];
      let marker = this.markers.get(d.driverId);
      if (!marker) {
        marker = L.marker(position).addTo(this.map);
        this.markers.set(d.driverId, marker);
      } else {
        marker.setLatLng(position);
      }
      marker.setIcon(vehicleIcon(d.status, d.hdg));
      marker.bindPopup(this.popup(d));
    }
    for (const [id, marker] of this.markers) {
      if (!seen.has(id)) {
        marker.remove();
        this.markers.delete(id);
      }
    }
    if (!this.fitted && this.markers.size) {
      this.fitted = true;
      const bounds = L.latLngBounds([...this.markers.values()].map(m => m.getLatLng()));
      this.map.fitBounds(bounds.pad(0.2), { maxZoom: 15 });
    }
  }

  private popup(d: LiveDriver): string {
    const t = (key: string) => escapeHtml(this.translate.instant(key));
    const rows = [
      `<b>${escapeHtml(d.driverName)}</b>${d.plate ? ' · ' + escapeHtml(d.plate) : ''}`,
      t('ENUM.LIVE_STATUS.' + d.status) + (d.kmh !== null && d.status === 'DRIVING' ? ` · ${Math.round(d.kmh)} km/h` : ''),
      d.batteryPct !== null ? `${t('LIVE.BATTERY')}: ${d.batteryPct}%${d.charging ? ' ⚡' : ''}` : '',
      d.bluetooth ? `${t('LIVE.ADAPTER')}: ${escapeHtml(d.bluetooth)}` : '',
      d.gps ? `GPS: ${escapeHtml(d.gps)}` : ''
    ];
    return `<div dir="auto">${rows.filter(Boolean).join('<br>')}</div>`;
  }
}
