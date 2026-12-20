/** Shapes of the Drive Fleet API (see the Spring models in com.drivefleet.api.model). */

export type Lang = 'ar' | 'en';
export type RoleName = 'ADMIN' | 'MANAGER' | 'DRIVER';
export type FuelType = 'PETROL' | 'DIESEL';
export type DriverStatus = 'ACTIVE' | 'DISABLED';

export interface Named {
  arabicName?: string | null;
  englishName?: string | null;
}

export interface ApiError {
  status: number;
  error: string;
  message: string;
  fieldErrors?: Record<string, string>;
}

export interface SessionUser {
  id: number;
  username: string;
  fullName: string;
  roles: RoleName[];
  companyId: number | null;
  companyName: string | null;
  mustChangePassword: boolean;
}

export interface SessionResponse {
  expiresAt: string;
  user: SessionUser;
}

export interface Company {
  id?: number;
  name: string;
  timezone: string;
  speedLimitCityKmh: number;
  speedLimitHighwayKmh: number;
  fuelGapPct: number;
  consentVersion?: string;
}

export interface WorkSchedule {
  /** ISO days: 1 = Monday .. 7 = Sunday. */
  days: number[];
  start: string;
  end: string;
}

export interface Vehicle {
  id: number;
  plate: string;
  make: string | null;
  model: string | null;
  year: number | null;
  fuelType: FuelType;
  engineLitres: number | null;
  tankLitres: number | null;
  odometerKm: number | null;
  adapterAddress: string | null;
  archived: boolean;
  currentDriver: { id: number; name: string } | null;
}

export type VehicleRequest = Omit<Vehicle, 'id' | 'archived' | 'currentDriver'>;

export interface Driver {
  id: number;
  name: string;
  phone: string | null;
  username: string;
  status: DriverStatus;
  vehicle: { id: number; plate: string } | null;
}

export interface DriverAssignment {
  id: number;
  vehicle: { id: number; plate: string };
  fromAt: string;
  toAt: string | null;
}

// ------------------------------------------------------------------ tracking (live map, alerts, trips)

export type LiveStatus = 'DRIVING' | 'ON_SHIFT' | 'OFFLINE' | 'OFF_SHIFT';

export interface LiveDriver {
  driverId: number;
  driverName: string;
  vehicleId: number | null;
  plate: string | null;
  shiftId: string | null;
  tripId: string | null;
  status: LiveStatus;
  positionAt: string | null;
  lat: number | null;
  lon: number | null;
  kmh: number | null;
  hdg: number | null;
  heartbeatAt: string | null;
  bluetooth: string | null;
  gps: string | null;
  batteryPct: number | null;
  charging: boolean | null;
  appVersion: string | null;
  queueSize: number | null;
}

export type AlertType = 'CRASH' | 'SPEEDING' | 'FAULT' | 'HARSH_BRAKE' | 'HARSH_ACCEL' | 'TRACKING_GAP' | 'DTC' | 'OFFLINE' | 'FUEL_GAP';
export type Severity = 'HIGH' | 'MEDIUM' | 'LOW';

export interface FleetAlert {
  id: number;
  type: AlertType;
  severity: Severity;
  at: string;
  driverId: number | null;
  driverName: string | null;
  vehicleId: number | null;
  plate: string | null;
  lat: number | null;
  lon: number | null;
  value: number | null;
  code: string | null;
  acknowledgedAt: string | null;
}

export interface Trip {
  id: string;
  shiftId: string;
  driverId: number;
  driverName: string;
  vehicleId: number | null;
  plate: string | null;
  startedAt: string;
  endedAt: string | null;
  meters: number | null;
  litres: number | null;
  fuelMethod: string | null;
  maxKmh: number | null;
  harshBrakes: number | null;
  harshAccels: number | null;
  overSpeedCount: number | null;
  overSpeedSeconds: number | null;
  idleSeconds: number | null;
  score: number | null;
}

export interface TripDetail {
  trip: Trip;
  route: { t: string; lat: number; lon: number; kmh: number | null }[];
  events: { id: string; type: string; t: string; lat: number | null; lon: number | null; value: number | null; durationSeconds: number | null; code: string | null }[];
}

/** OK: paid about what was measured; GAP: paid more than measured by over the company's fuel gap %; UNKNOWN: nothing to compare. */
export type FuelCheckStatus = 'OK' | 'GAP' | 'UNKNOWN';

export interface FuelCheck {
  status: FuelCheckStatus;
  sinceAt: string | null;
  engineLitres: number | null;
  meters: number | null;
  tripsWithoutFuel: number | null;
  tankRiseLitres: number | null;
  gapLitres: number | null;
}

export interface FuelFillup {
  id: string;
  vehicleId: number;
  plate: string;
  driverId: number | null;
  driverName: string | null;
  filledAt: string;
  litres: number;
  amount: number | null;
  pricePerLitre: number | null;
  odometerKm: number | null;
  fullTank: boolean;
  station: string | null;
  note: string | null;
  lat: number | null;
  lon: number | null;
  source: 'APP' | 'DASHBOARD';
  hasReceipt: boolean;
  receivedAt: string;
  check: FuelCheck;
}

export interface VehicleFuel {
  vehicleId: number;
  plate: string;
  fillups: number;
  litres: number;
  amount: number;
  engineLitres: number;
  km: number;
}

export interface FuelReport {
  gapPct: number;
  fillups: FuelFillup[];
  vehicles: VehicleFuel[];
}
