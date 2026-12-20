import * as L from 'leaflet';
import { LiveStatus } from '../core/models';

/** OpenStreetMap tiles; the system design keeps the tile source open (self-hosted tiles later). */
const TILES = 'https://tile.openstreetmap.org/{z}/{x}/{y}.png';
const ATTRIBUTION = '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>';
/** Cairo, until there is something to show. */
export const DEFAULT_CENTER: L.LatLngTuple = [30.0444, 31.2357];

export function createMap(element: HTMLElement): L.Map {
  const map = L.map(element, { zoomControl: true, attributionControl: true }).setView(DEFAULT_CENTER, 11);
  L.tileLayer(TILES, { maxZoom: 19, attribution: ATTRIBUTION }).addTo(map);
  return map;
}

export const STATUS_COLOR: Record<LiveStatus, string> = {
  DRIVING: '#0f9f6e',
  ON_SHIFT: '#1f6feb',
  OFFLINE: '#b7791f',
  OFF_SHIFT: '#8592a6'
};

export const STATUS_TONE: Record<LiveStatus, string> = {
  DRIVING: 'tone-success',
  ON_SHIFT: 'tone-primary',
  OFFLINE: 'tone-warning',
  OFF_SHIFT: 'tone-neutral'
};

export const SEVERITY_TONE: Record<string, string> = { HIGH: 'tone-danger', MEDIUM: 'tone-warning', LOW: 'tone-info' };

/** A vehicle marker: a colored dot with an arrow for the heading, drawn in CSS (no image files). */
export function vehicleIcon(status: LiveStatus, heading: number | null): L.DivIcon {
  const arrow = heading === null || status !== 'DRIVING'
    ? ''
    : `<span class="vm-arrow" style="transform: rotate(${Math.round(heading)}deg)"></span>`;
  return L.divIcon({
    className: 'vehicle-marker',
    html: `<span class="vm-dot" style="background:${STATUS_COLOR[status]}"></span>${arrow}`,
    iconSize: [22, 22],
    iconAnchor: [11, 11]
  });
}

export function escapeHtml(text: string | null | undefined): string {
  return (text ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]!);
}
