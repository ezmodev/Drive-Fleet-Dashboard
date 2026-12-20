import { Trip } from '../../core/models';

export function km(meters: number | null | undefined): string {
  return meters === null || meters === undefined ? '—' : (meters / 1000).toFixed(1);
}

/** Duration as h:mm (or "—" while the trip runs). */
export function duration(trip: Trip): string {
  if (!trip.endedAt) {
    return '—';
  }
  const minutes = Math.max(0, Math.round((Date.parse(trip.endedAt) - Date.parse(trip.startedAt)) / 60_000));
  return `${Math.floor(minutes / 60)}:${String(minutes % 60).padStart(2, '0')}`;
}

export function scoreTone(score: number | null): string {
  if (score === null) return 'tone-neutral';
  if (score >= 80) return 'tone-success';
  if (score >= 60) return 'tone-warning';
  return 'tone-danger';
}

/** yyyy-mm-dd in local time, for date inputs. */
export function isoDay(date: Date): string {
  const local = new Date(date.getTime() - date.getTimezoneOffset() * 60_000);
  return local.toISOString().slice(0, 10);
}
