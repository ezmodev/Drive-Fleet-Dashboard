import { Component, OnInit, computed, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiService } from '../../core/api.service';
import { ConfirmService } from '../../core/confirm.service';
import { ToastService } from '../../core/toast.service';
import { errorMessage } from '../../core/errors';
import { Vehicle } from '../../core/models';
import { PageHeaderComponent } from '../../shared/ui.components';

@Component({
  selector: 'app-vehicles-list',
  imports: [FormsModule, RouterLink, TranslatePipe, PageHeaderComponent],
  changeDetection: ChangeDetectionStrategy.Eager,
  template: `
    <div class="page">
      <app-page-header title="VEHICLES.TITLE" subtitle="VEHICLES.SUBTITLE" icon="bi-truck">
        <a class="btn btn-primary" routerLink="/vehicles/new"><i class="bi bi-plus-lg"></i>{{ 'VEHICLES.ADD' | translate }}</a>
      </app-page-header>
      <div class="card">
        <div class="toolbar">
          <input class="input search" type="search" [ngModel]="query()" (ngModelChange)="query.set($event)" [placeholder]="'VEHICLES.SEARCH' | translate" />
          <label class="switch"><input type="checkbox" [ngModel]="showArchived()" (ngModelChange)="showArchived.set($event); load()" />
            <span>{{ 'VEHICLES.SHOW_ARCHIVED' | translate }}</span></label>
        </div>
        @if (filtered().length) {
          <div class="grid-wrap">
            <table class="grid">
              <thead><tr>
                <th>{{ 'VEHICLES.PLATE' | translate }}</th><th>{{ 'VEHICLES.CAR' | translate }}</th>
                <th>{{ 'VEHICLES.FUEL' | translate }}</th><th>{{ 'VEHICLES.ADAPTER' | translate }}</th>
                <th>{{ 'VEHICLES.DRIVER' | translate }}</th><th>{{ 'COMMON.ACTIONS' | translate }}</th>
              </tr></thead>
              <tbody>
                @for (v of filtered(); track v.id) {
                  <tr class="clickable" (click)="edit(v)">
                    <td><span class="cell-main">{{ v.plate }}</span>
                      @if (v.archived) { <span class="badge tone-neutral">{{ 'VEHICLES.ARCHIVED' | translate }}</span> }</td>
                    <td>{{ carName(v) }}</td>
                    <td><span class="badge" [class]="v.fuelType === 'DIESEL' ? 'tone-warning' : 'tone-info'">{{ 'ENUM.FUEL.' + v.fuelType | translate }}</span></td>
                    <td class="ltr mono">{{ v.adapterAddress || '—' }}</td>
                    <td>{{ v.currentDriver?.name || ('VEHICLES.NO_DRIVER' | translate) }}</td>
                    <td class="nowrap" (click)="$event.stopPropagation()">
                      <a class="btn btn-sm btn-light" [routerLink]="['/vehicles', v.id, 'edit']"><i class="bi bi-pencil"></i>{{ 'COMMON.EDIT' | translate }}</a>
                      <button type="button" class="btn btn-sm btn-ghost" (click)="toggleArchive(v)">
                        <i class="bi" [class]="v.archived ? 'bi-arrow-counterclockwise' : 'bi-archive'"></i>{{ (v.archived ? 'VEHICLES.UNARCHIVE' : 'VEHICLES.ARCHIVE') | translate }}
                      </button>
                    </td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
        } @else if (!loading()) {
          <div class="empty-state"><i class="bi bi-truck"></i><h4>{{ 'VEHICLES.EMPTY' | translate }}</h4>
            <a class="btn btn-primary" routerLink="/vehicles/new"><i class="bi bi-plus-lg"></i>{{ 'VEHICLES.ADD' | translate }}</a></div>
        }
      </div>
    </div>
  `
})
export class VehiclesListComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly router = inject(Router);
  private readonly confirm = inject(ConfirmService);
  private readonly toast = inject(ToastService);

  readonly vehicles = signal<Vehicle[]>([]);
  readonly loading = signal(true);
  readonly query = signal('');
  readonly showArchived = signal(false);
  readonly filtered = computed(() => {
    const q = this.query().trim().toLowerCase();
    return this.vehicles().filter(v => !q || [v.plate, v.make, v.model, v.adapterAddress, v.currentDriver?.name]
      .some(x => x?.toLowerCase().includes(q)));
  });

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.api.get<Vehicle[]>('/vehicles', { includeArchived: this.showArchived() }).subscribe({
      next: list => { this.vehicles.set(list); this.loading.set(false); },
      error: () => this.loading.set(false)
    });
  }

  carName(v: Vehicle): string {
    return [v.make, v.model, v.year].filter(x => !!x).join(' ') || '—';
  }

  edit(vehicle: Vehicle): void {
    this.router.navigate(['/vehicles', vehicle.id, 'edit']);
  }

  async toggleArchive(vehicle: Vehicle): Promise<void> {
    if (!vehicle.archived && !(await this.confirm.ask({ title: 'VEHICLES.ARCHIVE', message: 'VEHICLES.ARCHIVE_CONFIRM', params: { plate: vehicle.plate } }))) {
      return;
    }
    this.api.post<Vehicle>(`/vehicles/${vehicle.id}/${vehicle.archived ? 'unarchive' : 'archive'}`).subscribe({
      next: () => { this.toast.success('COMMON.SAVED'); this.load(); },
      error: err => this.toast.error(errorMessage(err))
    });
  }
}
