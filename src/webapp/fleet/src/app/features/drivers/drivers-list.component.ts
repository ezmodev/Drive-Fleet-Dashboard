import { Component, OnInit, computed, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { ApiService } from '../../core/api.service';
import { Driver } from '../../core/models';
import { PageHeaderComponent } from '../../shared/ui.components';

@Component({
  selector: 'app-drivers-list',
  imports: [FormsModule, RouterLink, TranslatePipe, PageHeaderComponent],
  changeDetection: ChangeDetectionStrategy.Eager,
  template: `
    <div class="page">
      <app-page-header title="DRIVERS.TITLE" subtitle="DRIVERS.SUBTITLE" icon="bi-person-vcard">
        <a class="btn btn-primary" routerLink="/drivers/new"><i class="bi bi-plus-lg"></i>{{ 'DRIVERS.ADD' | translate }}</a>
      </app-page-header>
      <div class="card">
        <div class="toolbar">
          <input class="input search" type="search" [ngModel]="query()" (ngModelChange)="query.set($event)" [placeholder]="'DRIVERS.SEARCH' | translate" />
        </div>
        @if (filtered().length) {
          <div class="grid-wrap">
            <table class="grid">
              <thead><tr>
                <th>{{ 'COMMON.NAME' | translate }}</th><th>{{ 'AUTH.USERNAME' | translate }}</th>
                <th>{{ 'COMMON.PHONE' | translate }}</th><th>{{ 'DRIVERS.VEHICLE' | translate }}</th><th>{{ 'COMMON.STATUS' | translate }}</th>
              </tr></thead>
              <tbody>
                @for (d of filtered(); track d.id) {
                  <tr class="clickable" (click)="edit(d)">
                    <td class="cell-main">{{ d.name }}</td>
                    <td class="ltr">{{ d.username }}</td>
                    <td class="ltr">{{ d.phone || '—' }}</td>
                    <td>{{ d.vehicle?.plate || ('DRIVERS.NO_VEHICLE' | translate) }}</td>
                    <td><span class="badge" [class]="d.status === 'ACTIVE' ? 'tone-success' : 'tone-neutral'">{{ 'ENUM.DRIVER_STATUS.' + d.status | translate }}</span></td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
        } @else if (!loading()) {
          <div class="empty-state"><i class="bi bi-person-vcard"></i><h4>{{ 'DRIVERS.EMPTY' | translate }}</h4>
            <a class="btn btn-primary" routerLink="/drivers/new"><i class="bi bi-plus-lg"></i>{{ 'DRIVERS.ADD' | translate }}</a></div>
        }
      </div>
    </div>
  `
})
export class DriversListComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly router = inject(Router);
  readonly drivers = signal<Driver[]>([]);
  readonly loading = signal(true);
  readonly query = signal('');
  readonly filtered = computed(() => {
    const q = this.query().trim().toLowerCase();
    return this.drivers().filter(d => !q || [d.name, d.username, d.phone, d.vehicle?.plate].some(x => x?.toLowerCase().includes(q)));
  });

  ngOnInit(): void {
    this.api.get<Driver[]>('/drivers').subscribe({
      next: list => { this.drivers.set(list); this.loading.set(false); },
      error: () => this.loading.set(false)
    });
  }

  edit(driver: Driver): void {
    this.router.navigate(['/drivers', driver.id, 'edit']);
  }
}
