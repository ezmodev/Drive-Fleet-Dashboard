import { Component, ElementRef, EventEmitter, HostListener, Output, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { AuthService } from '../core/auth.service';
import { LanguageService } from '../core/language.service';
import { LiveService } from '../core/live.service';
import { InitialsPipe } from '../shared/pipes';

@Component({
  selector: 'app-header',
  imports: [RouterLink, TranslatePipe, InitialsPipe],
  template: `
    <header class="topbar">
      <button type="button" class="btn-icon d-lg-none" (click)="menu.emit()" [attr.aria-label]="'NAV.MENU' | translate">
        <i class="bi bi-list" style="font-size:22px"></i>
      </button>

      @if (auth.user()?.companyName; as company) {
        <div class="pill" style="cursor:default">
          <i class="bi bi-building text-primary"></i>
          <span class="pill-text"><small>{{ 'HEADER.COMPANY' | translate }}</small><b>{{ company }}</b></span>
        </div>
      }

      <div class="grow"></div>

      @if (isManager) {
        <span class="pill live-pill" [class.off]="!live.connected()" [title]="(live.connected() ? 'HEADER.LIVE_ON' : 'HEADER.LIVE_OFF') | translate">
          <span class="live-dot"></span><b>{{ (live.connected() ? 'HEADER.LIVE' : 'HEADER.LIVE_OFF') | translate }}</b>
        </span>
        <a class="btn-icon bell" routerLink="/alerts" [title]="'NAV.ALERTS' | translate" [attr.aria-label]="'NAV.ALERTS' | translate">
          <i class="bi bi-bell"></i>
          @if (live.openAlertCount()) { <span class="bell-badge">{{ live.openAlertCount() > 99 ? '99+' : live.openAlertCount() }}</span> }
        </a>
      }

      <button type="button" class="pill lang" (click)="language.toggle()" [title]="'HEADER.LANGUAGE' | translate">
        <i class="bi bi-translate"></i>
        <b>{{ language.lang() === 'ar' ? 'English' : 'العربية' }}</b>
      </button>

      <div class="dropdown">
        <button type="button" class="user-btn" (click)="open.set(!open())" [attr.aria-expanded]="open()">
          <span class="avatar">{{ auth.user()?.fullName | initials }}</span>
          <span class="user-text d-none d-md-flex">
            <b>{{ auth.user()?.fullName }}</b>
            <small>{{ roleLabel() | translate }}</small>
          </span>
          <i class="bi bi-chevron-down small d-none d-md-inline"></i>
        </button>
        @if (open()) {
          <div class="dropdown-menu-custom">
            <div class="dropdown-header-custom">
              <div class="cell-main" style="color:var(--text)">{{ auth.user()?.fullName }}</div>
              <div class="ltr text-start">{{ auth.user()?.username }}</div>
            </div>
            <div class="dropdown-divider-custom"></div>
            <a class="dropdown-item-custom" routerLink="/profile" (click)="open.set(false)">
              <i class="bi bi-shield-lock"></i>{{ 'HEADER.CHANGE_PASSWORD' | translate }}
            </a>
            <button type="button" class="dropdown-item-custom danger" (click)="logout()">
              <i class="bi bi-box-arrow-right"></i>{{ 'HEADER.LOGOUT' | translate }}
            </button>
          </div>
        }
      </div>
    </header>
  `,
  changeDetection: ChangeDetectionStrategy.Eager,
  styles: [`
    .topbar { height: var(--header-height); background: var(--surface); border-bottom: 1px solid var(--border); display: flex; align-items: center; gap: 12px; padding: 0 20px; position: sticky; top: 0; z-index: 1000; }
    .pill { display: inline-flex; align-items: center; gap: 10px; height: 44px; padding: 0 14px; border-radius: 12px; border: 1px solid var(--border); background: var(--surface-alt); font: inherit; color: var(--text); cursor: pointer; }
    .pill:hover { border-color: var(--border-strong); background: var(--surface); }
    .live-pill { cursor: default; color: var(--success); background: var(--success-bg); border-color: transparent; height: 36px; }
    .live-pill.off { color: var(--text-muted); background: var(--surface-alt); }
    .live-dot { width: 8px; height: 8px; border-radius: 50%; background: currentColor; }
    .live-pill:not(.off) .live-dot { animation: live-pulse 1.6s ease-in-out infinite; }
    @keyframes live-pulse { 50% { opacity: .35; } }
    .bell { position: relative; font-size: 19px; }
    .bell-badge { position: absolute; top: 2px; inset-inline-end: 0; min-width: 18px; height: 18px; padding: 0 5px; border-radius: 9px; background: var(--danger); color: #fff; font-size: 11px; font-weight: 700; display: grid; place-items: center; }
    .pill-text { display: flex; flex-direction: column; line-height: 1.15; text-align: start; }
    .pill-text small { color: var(--text-muted); font-size: 11px; }
    .pill-text b { font-size: 13.5px; max-width: 220px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .text-primary { color: var(--primary) !important; }
    .lang { height: 40px; }
    .user-btn { display: flex; align-items: center; gap: 10px; border: none; background: none; font: inherit; color: var(--text); cursor: pointer; padding: 4px 6px; border-radius: 12px; }
    .user-btn:hover { background: var(--neutral-bg); }
    .user-text { flex-direction: column; line-height: 1.2; text-align: start; }
    .user-text small { color: var(--text-muted); font-size: 12px; }
    @media (max-width: 576px) { .topbar { padding: 0 12px; gap: 8px; } .pill-text small { display: none; } .pill-text b { max-width: 110px; } .lang b { display: none; } }
  `]
})
export class HeaderComponent {
  @Output() menu = new EventEmitter<void>();

  readonly auth = inject(AuthService);
  readonly language = inject(LanguageService);
  readonly live = inject(LiveService);
  readonly isManager = this.auth.hasAnyRole(['MANAGER']);
  readonly open = signal(false);
  private readonly host = inject(ElementRef);

  roleLabel(): string {
    const roles = this.auth.roles();
    const main = (['ADMIN', 'MANAGER'] as const).find(r => roles.includes(r));
    return main ? `ENUM.ROLE.${main}` : 'ENUM.ROLE.USER';
  }

  logout(): void {
    this.open.set(false);
    this.auth.logout();
  }

  @HostListener('document:click', ['$event'])
  onDocumentClick(event: MouseEvent): void {
    if (!this.host.nativeElement.contains(event.target)) {
      this.open.set(false);
    }
  }
}
