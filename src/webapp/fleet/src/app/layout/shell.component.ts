import { Component, OnDestroy, OnInit, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { AuthService } from '../core/auth.service';
import { ApiService } from '../core/api.service';
import { LiveService } from '../core/live.service';
import { SessionUser } from '../core/models';
import { HeaderComponent } from './header.component';
import { SidebarComponent } from './sidebar.component';

const COLLAPSED_KEY = 'fleet.sidebar.collapsed';

/** Signed-in layout: sidebar + header + routed page. */
@Component({
  selector: 'app-shell',
  imports: [RouterOutlet, HeaderComponent, SidebarComponent],
  template: `
    <div class="shell">
      <app-sidebar [collapsed]="collapsed()" [mobileOpen]="mobileOpen()"
                   (toggleCollapse)="toggleCollapse()" (navigate)="mobileOpen.set(false)" />
      @if (mobileOpen()) { <div class="mobile-backdrop d-lg-none" (click)="mobileOpen.set(false)"></div> }
      <div class="shell-main">
        <app-header (menu)="mobileOpen.set(!mobileOpen())" />
        <main class="shell-content"><router-outlet /></main>
      </div>
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.Eager,
  styles: [`.mobile-backdrop { position: fixed; inset: 0; background: rgba(15,23,42,.45); z-index: 1050; }`]
})
export class ShellComponent implements OnInit, OnDestroy {
  readonly collapsed = signal(this.restoreCollapsed());
  readonly mobileOpen = signal(false);
  private readonly auth = inject(AuthService);
  private readonly api = inject(ApiService);
  private readonly live = inject(LiveService);

  ngOnInit(): void {
    // refresh the cached profile (name or roles may have changed since sign-in)
    this.api.get<SessionUser>('/auth/me').subscribe(user => this.auth.updateUser(user));
    if (this.auth.hasAnyRole(['MANAGER'])) {
      this.live.start();
    }
  }

  ngOnDestroy(): void {
    this.live.stop();
  }

  toggleCollapse(): void {
    this.collapsed.set(!this.collapsed());
    try {
      localStorage.setItem(COLLAPSED_KEY, String(this.collapsed()));
    } catch {
      /* storage unavailable */
    }
  }

  private restoreCollapsed(): boolean {
    try {
      return localStorage.getItem(COLLAPSED_KEY) === 'true';
    } catch {
      return false;
    }
  }
}
