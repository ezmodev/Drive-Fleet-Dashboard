import { Routes } from '@angular/router';
import { authGuard, guestGuard, roleGuard } from './core/guards';
import { ShellComponent } from './layout/shell.component';

const MANAGER = ['MANAGER'];

/** All screens are lazy-loaded. Roles mirror the backend @PreAuthorize rules. */
export const routes: Routes = [
  { path: 'login', canActivate: [guestGuard], loadComponent: () => import('./features/auth/login.component').then(m => m.LoginComponent) },
  { path: 'register', canActivate: [guestGuard], loadComponent: () => import('./features/auth/register.component').then(m => m.RegisterComponent) },
  {
    path: '',
    component: ShellComponent,
    canActivate: [authGuard],
    canActivateChild: [roleGuard],
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'dashboard' },
      { path: 'dashboard', loadComponent: () => import('./features/dashboard/dashboard.component').then(m => m.DashboardComponent) },
      { path: 'live', data: { roles: MANAGER }, loadComponent: () => import('./features/live/live-map.component').then(m => m.LiveMapComponent) },
      { path: 'alerts', data: { roles: MANAGER }, loadComponent: () => import('./features/alerts/alerts.component').then(m => m.AlertsComponent) },
      { path: 'trips', data: { roles: MANAGER }, loadComponent: () => import('./features/trips/trips-list.component').then(m => m.TripsListComponent) },
      { path: 'trips/:id', data: { roles: MANAGER }, loadComponent: () => import('./features/trips/trip-detail.component').then(m => m.TripDetailComponent) },
      { path: 'fuel', data: { roles: MANAGER }, loadComponent: () => import('./features/fuel/fuel.component').then(m => m.FuelComponent) },
      { path: 'profile', loadComponent: () => import('./features/auth/profile.component').then(m => m.ProfileComponent) },
      { path: 'vehicles', data: { roles: MANAGER }, loadComponent: () => import('./features/vehicles/vehicles-list.component').then(m => m.VehiclesListComponent) },
      { path: 'vehicles/new', data: { roles: MANAGER }, loadComponent: () => import('./features/vehicles/vehicle-form.component').then(m => m.VehicleFormComponent) },
      { path: 'vehicles/:id/edit', data: { roles: MANAGER }, loadComponent: () => import('./features/vehicles/vehicle-form.component').then(m => m.VehicleFormComponent) },
      { path: 'drivers', data: { roles: MANAGER }, loadComponent: () => import('./features/drivers/drivers-list.component').then(m => m.DriversListComponent) },
      { path: 'drivers/new', data: { roles: MANAGER }, loadComponent: () => import('./features/drivers/driver-form.component').then(m => m.DriverFormComponent) },
      { path: 'drivers/:id/edit', data: { roles: MANAGER }, loadComponent: () => import('./features/drivers/driver-form.component').then(m => m.DriverFormComponent) },
      { path: 'settings', data: { roles: MANAGER }, loadComponent: () => import('./features/settings/settings.component').then(m => m.SettingsComponent) }
    ]
  },
  { path: '**', redirectTo: '' }
];
