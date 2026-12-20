import { ChangeDetectionStrategy, Component, ElementRef, OnDestroy, OnInit, inject, signal, viewChild } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import * as L from 'leaflet';
import { ApiService } from '../../core/api.service';
import { TripDetail } from '../../core/models';
import { AppDatePipe } from '../../shared/pipes';
import { PageHeaderComponent } from '../../shared/ui.components';
import { createMap, escapeHtml } from '../../shared/map';
import { duration, km, scoreTone } from './trip-format';

const EVENT_COLOR: Record<string, string> = {
  CRASH: '#dc3545', SPEEDING: '#b7791f', HARSH_BRAKE: '#d9480f', HARSH_ACCEL: '#d9480f',
  IDLING: '#8592a6', FAULT: '#7048e8', TRACKING_GAP: '#8592a6'
};

/** One trip: its route on the map, the driving events on it and the summary the phone sent. */
@Component({
  selector: 'app-trip-detail',
  imports: [DecimalPipe, RouterLink, TranslatePipe, AppDatePipe, PageHeaderComponent],
  changeDetection: ChangeDetectionStrategy.Eager,
  template: `
    <div class="page">
      <app-page-header title="TRIPS.DETAIL" [subtitle]="detail()?.trip?.driverName ?? ''" icon="bi-signpost-split">
        <a class="btn btn-light" routerLink="/trips"><i class="bi bi-arrow-left"></i>{{ 'COMMON.BACK' | translate }}</a>
      </app-page-header>
      @if (detail(); as d) {
        <div class="kpi-grid">
          <div class="kpi"><div class="kpi-icon blue"><i class="bi bi-clock"></i></div>
            <div><div class="kpi-label">{{ d.trip.startedAt | appDate: 'datetime' }}</div><div class="kpi-value ltr">{{ duration(d.trip) }}</div></div></div>
          <div class="kpi"><div class="kpi-icon teal"><i class="bi bi-rulers"></i></div>
            <div><div class="kpi-label">{{ 'TRIPS.KM' | translate }}</div><div class="kpi-value">{{ km(d.trip.meters) }}</div></div></div>
          <div class="kpi"><div class="kpi-icon amber"><i class="bi bi-fuel-pump"></i></div>
            <div><div class="kpi-label">{{ 'TRIPS.LITRES' | translate }}</div><div class="kpi-value">{{ d.trip.litres === null ? '—' : (d.trip.litres | number: '1.1-1') }}</div></div></div>
          <div class="kpi"><div class="kpi-icon green"><i class="bi bi-star"></i></div>
            <div><div class="kpi-label">{{ 'TRIPS.SCORE' | translate }}</div><div class="kpi-value"><span class="badge plain" [class]="scoreTone(d.trip.score)">{{ d.trip.score ?? '—' }}</span></div></div></div>
        </div>
        <div class="trip-layout">
          <div class="card trip-map-card"><div #map class="map" dir="ltr"></div></div>
          <div class="card">
            <div class="card-header"><h3><i class="bi bi-info-circle"></i>{{ 'TRIPS.SUMMARY' | translate }}</h3></div>
            <div class="card-body">
              <dl class="facts">
                <dt>{{ 'TRIPS.VEHICLE' | translate }}</dt><dd>{{ d.trip.plate || '—' }}</dd>
                <dt>{{ 'TRIPS.MAX_KMH' | translate }}</dt><dd class="ltr">{{ d.trip.maxKmh ?? '—' }}</dd>
                <dt>{{ 'TRIPS.HARSH_BRAKES' | translate }}</dt><dd>{{ d.trip.harshBrakes ?? '—' }}</dd>
                <dt>{{ 'TRIPS.HARSH_ACCELS' | translate }}</dt><dd>{{ d.trip.harshAccels ?? '—' }}</dd>
                <dt>{{ 'TRIPS.OVER_SPEED' | translate }}</dt><dd>{{ d.trip.overSpeedCount ?? '—' }} · {{ d.trip.overSpeedSeconds ?? 0 }}s</dd>
                <dt>{{ 'TRIPS.IDLE' | translate }}</dt><dd>{{ d.trip.idleSeconds === null ? '—' : ((d.trip.idleSeconds / 60) | number: '1.0-0') + ' min' }}</dd>
                <dt>{{ 'TRIPS.FUEL_METHOD' | translate }}</dt><dd>{{ d.trip.fuelMethod || '—' }}</dd>
              </dl>
              <h4 class="events-title">{{ 'TRIPS.EVENTS' | translate }} ({{ d.events.length }})</h4>
              @for (e of d.events; track e.id) {
                <div class="event-row"><span class="event-dot" [style.background]="color(e.type)"></span>
                  <span>{{ 'ENUM.ALERT.' + e.type | translate }}</span><span class="muted" style="margin-inline-start: auto">{{ e.t | appDate: 'clock' }}</span></div>
              } @empty { <p class="muted">{{ 'TRIPS.NO_EVENTS' | translate }}</p> }
            </div>
          </div>
        </div>
      }
    </div>
  `,
  styles: [`
    .trip-layout { display: grid; grid-template-columns: 1fr 340px; gap: 16px; }
    @media (max-width: 992px) { .trip-layout { grid-template-columns: 1fr; } }
    .trip-map-card { padding: 0; overflow: hidden; }
    .map { height: 560px; width: 100%; }
    .facts { display: grid; grid-template-columns: auto 1fr; gap: 8px 16px; margin: 0; }
    .facts dt { color: var(--text-muted); font-weight: 500; }
    .facts dd { margin: 0; }
    .events-title { font-size: 15px; margin: 18px 0 8px; }
    .event-row { display: flex; align-items: center; gap: 8px; padding: 4px 0; }
    .event-dot { width: 10px; height: 10px; border-radius: 50%; }
  `]
})
export class TripDetailComponent implements OnInit, OnDestroy {
  private readonly api = inject(ApiService);
  private readonly route = inject(ActivatedRoute);
  private readonly translate = inject(TranslateService);
  private readonly mapElement = viewChild<ElementRef<HTMLElement>>('map');

  readonly km = km;
  readonly duration = duration;
  readonly scoreTone = scoreTone;
  readonly detail = signal<TripDetail | null>(null);
  private map?: L.Map;

  ngOnInit(): void {
    this.api.get<TripDetail>(`/trips/${this.route.snapshot.paramMap.get('id')}`).subscribe(detail => {
      this.detail.set(detail);
      // the map element exists once the view has rendered the detail
      setTimeout(() => this.drawMap(detail));
    });
  }

  ngOnDestroy(): void {
    this.map?.remove();
  }

  color(type: string): string {
    return EVENT_COLOR[type] ?? '#8592a6';
  }

  private drawMap(detail: TripDetail): void {
    const element = this.mapElement()?.nativeElement;
    if (!element) {
      return;
    }
    this.map = createMap(element);
    const line = detail.route.map(p => [p.lat, p.lon] as L.LatLngTuple);
    if (line.length) {
      const route = L.polyline(line, { color: '#1f6feb', weight: 4, opacity: 0.85 }).addTo(this.map);
      L.circleMarker(line[0], { radius: 7, color: '#0f9f6e', fillOpacity: 1 }).addTo(this.map)
        .bindTooltip(escapeHtml(this.translate.instant('TRIPS.START')));
      L.circleMarker(line[line.length - 1], { radius: 7, color: '#dc3545', fillOpacity: 1 }).addTo(this.map)
        .bindTooltip(escapeHtml(this.translate.instant('TRIPS.END')));
      this.map.fitBounds(route.getBounds().pad(0.1));
    }
    for (const e of detail.events) {
      if (e.lat === null || e.lon === null) continue;
      L.circleMarker([e.lat, e.lon], { radius: 6, color: this.color(e.type), fillOpacity: 0.9 }).addTo(this.map)
        .bindTooltip(escapeHtml(this.translate.instant('ENUM.ALERT.' + e.type)));
    }
  }
}
