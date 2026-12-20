import { Injectable, computed, inject, signal } from '@angular/core';
import { ApiService } from './api.service';
import { FleetAlert, LiveDriver } from './models';

/**
 * The company's live state for the open dashboard: drivers on the map and open alerts. Reads /live and /alerts once,
 * then applies the server-sent events of /live/stream. Started by the shell for managers.
 */
@Injectable({ providedIn: 'root' })
export class LiveService {
  private readonly api = inject(ApiService);

  readonly drivers = signal<LiveDriver[]>([]);
  readonly openAlerts = signal<FleetAlert[]>([]);
  readonly connected = signal(false);
  /** Newest alert that arrived while the page was open (for toasts / the alerts page). */
  readonly incoming = signal<FleetAlert | null>(null);
  readonly openAlertCount = computed(() => this.openAlerts().length);

  private source: EventSource | null = null;
  private refreshTimer: ReturnType<typeof setInterval> | null = null;

  start(): void {
    if (this.source) {
      return;
    }
    this.reload();
    this.source = new EventSource(this.api.url('/live/stream'), { withCredentials: true });
    // after a dropped connection the browser reconnects by itself; read everything again then
    this.source.addEventListener('hello', () => { if (!this.connected()) { this.connected.set(true); this.reload(); } });
    this.source.addEventListener('driver', e => this.upsertDriver(JSON.parse((e as MessageEvent).data)));
    this.source.addEventListener('alert', e => this.upsertAlert(JSON.parse((e as MessageEvent).data)));
    this.source.onerror = () => this.connected.set(false);
    // statuses also change with time (a quiet phone becomes OFFLINE), so read the snapshot again now and then
    this.refreshTimer = setInterval(() => this.loadDrivers(), 60_000);
  }

  stop(): void {
    this.source?.close();
    this.source = null;
    if (this.refreshTimer) {
      clearInterval(this.refreshTimer);
      this.refreshTimer = null;
    }
    this.connected.set(false);
    this.drivers.set([]);
    this.openAlerts.set([]);
  }

  reload(): void {
    this.loadDrivers();
    this.api.get<FleetAlert[]>('/alerts', { open: true, limit: 200 }).subscribe(list => this.openAlerts.set(list));
  }

  acknowledged(alert: FleetAlert): void {
    this.openAlerts.update(list => list.filter(a => a.id !== alert.id));
  }

  private loadDrivers(): void {
    this.api.get<LiveDriver[]>('/live').subscribe(list => this.drivers.set(list));
  }

  private upsertDriver(driver: LiveDriver): void {
    this.drivers.update(list => {
      const i = list.findIndex(d => d.driverId === driver.driverId);
      return i < 0 ? [...list, driver] : list.map((d, j) => (j === i ? driver : d));
    });
  }

  private upsertAlert(alert: FleetAlert): void {
    if (alert.acknowledgedAt) {
      this.acknowledged(alert);
      return;
    }
    this.openAlerts.update(list => [alert, ...list.filter(a => a.id !== alert.id)]);
    this.incoming.set(alert);
  }
}
