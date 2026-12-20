import { Component, EventEmitter, Input, Output, computed, inject, ChangeDetectionStrategy } from '@angular/core';
import { NgClass } from '@angular/common';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { AuthService } from '../core/auth.service';
import { NAVIGATION } from './navigation';
import { BrandGlyphComponent } from '../shared/brand-glyph.component';

@Component({
    selector: 'app-sidebar',
    imports: [NgClass, RouterLink, RouterLinkActive, TranslatePipe, BrandGlyphComponent],
    template: `
    <aside class="sidebar" [class.collapsed]="collapsed" [class.open]="mobileOpen">
      <div class="brand">
        <div class="brand-mark"><app-brand-glyph /></div>
        @if (!collapsed) { <span class="brand-name">{{ 'BRAND.NAME' | translate }}</span> }
      </div>
      <nav class="nav-scroll">
        @for (group of groups(); track group.label) {
          @if (!collapsed) { <div class="nav-group">{{ group.label | translate }}</div> } @else { <div class="nav-sep"></div> }
          @for (item of group.items; track item.route) {
            <a class="nav-link-item" [routerLink]="item.route" routerLinkActive="active"
               [title]="collapsed ? (item.label | translate) : ''" (click)="navigate.emit()">
              <i class="bi" [ngClass]="item.icon"></i>
              @if (!collapsed) { <span>{{ item.label | translate }}</span> }
            </a>
          }
        }
      </nav>
      <button type="button" class="collapse-btn d-none d-lg-flex" (click)="toggleCollapse.emit()"
              [attr.aria-label]="'NAV.TOGGLE' | translate">
        <i class="bi" [ngClass]="collapsed ? 'bi-chevron-double-right' : 'bi-chevron-double-left'"></i>
        @if (!collapsed) { <span>{{ 'NAV.COLLAPSE' | translate }}</span> }
      </button>
    </aside>
  `,
    changeDetection: ChangeDetectionStrategy.Eager,
    styles: [`
    :host { display: contents; }
    .sidebar {
      width: var(--sidebar-width); flex-shrink: 0; background: var(--sidebar-bg); color: var(--sidebar-text);
      height: 100vh; position: sticky; top: 0; display: flex; flex-direction: column; transition: width .2s; z-index: 1100;
    }
    .sidebar.collapsed { width: var(--sidebar-collapsed); }
    .brand { height: var(--header-height); display: flex; align-items: center; gap: 12px; padding: 0 20px; border-bottom: 1px solid rgba(255,255,255,.06); }
    .brand-mark { width: 36px; height: 36px; border-radius: 10px; display: grid; place-items: center; background: linear-gradient(135deg, var(--primary), var(--accent)); color: #fff; flex-shrink: 0; }
    .brand-name { font-size: 19px; color: #fff; font-weight: 700; white-space: nowrap; }
    .nav-scroll { flex: 1; overflow-y: auto; padding: 12px; }
    .nav-group { font-size: 11px; font-weight: 700; text-transform: uppercase; letter-spacing: .06em; color: #6f7f9e; padding: 16px 12px 6px; }
    .nav-sep { height: 1px; background: rgba(255,255,255,.06); margin: 10px 6px; }
    .nav-link-item { display: flex; align-items: center; gap: 12px; padding: 10px 12px; border-radius: 10px; color: var(--sidebar-text); font-weight: 600; margin-bottom: 2px; transition: background .15s, color .15s; }
    .nav-link-item i { font-size: 18px; width: 22px; text-align: center; }
    .nav-link-item:hover { background: rgba(255,255,255,.06); color: #fff; }
    .nav-link-item.active { background: var(--primary); color: var(--sidebar-active); box-shadow: 0 6px 16px rgba(31,111,235,.35); }
    .collapsed .nav-link-item { justify-content: center; padding: 10px 0; }
    .collapse-btn { margin: 12px; padding: 10px 12px; border: 1px solid rgba(255,255,255,.08); border-radius: 10px; background: transparent; color: var(--sidebar-text); font: inherit; font-weight: 600; cursor: pointer; align-items: center; gap: 10px; justify-content: center; }
    .collapse-btn:hover { background: rgba(255,255,255,.06); color: #fff; }
    :host-context(html[dir='rtl']) .collapse-btn i { transform: scaleX(-1); }
    @media (max-width: 991.98px) {
      .sidebar, .sidebar.collapsed { position: fixed; inset-block: 0; inset-inline-start: 0; width: var(--sidebar-width); transform: translateX(-105%); transition: transform .2s; }
      :host-context(html[dir='rtl']) .sidebar { transform: translateX(105%); }
      .sidebar.open, :host-context(html[dir='rtl']) .sidebar.open { transform: none; }
      .collapsed .nav-link-item { justify-content: flex-start; padding: 10px 12px; }
    }
  `]
})
export class SidebarComponent {
  @Input() collapsed = false;
  @Input() mobileOpen = false;
  @Output() toggleCollapse = new EventEmitter<void>();
  @Output() navigate = new EventEmitter<void>();

  private readonly auth = inject(AuthService);

  readonly groups = computed(() => NAVIGATION
    .map(group => ({
      ...group,
      items: group.items.filter(item => this.auth.hasAnyRole(item.roles))
    }))
    .filter(group => group.items.length > 0));
}
