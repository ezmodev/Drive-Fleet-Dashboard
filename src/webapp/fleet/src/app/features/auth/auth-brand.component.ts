import { Component, ViewEncapsulation, ChangeDetectionStrategy } from '@angular/core';
import { TranslatePipe } from '@ngx-translate/core';
import { BrandGlyphComponent } from '../../shared/brand-glyph.component';

/** Panel shown beside the sign-in / sign-up forms. */
@Component({
  selector: 'app-auth-brand',
  imports: [TranslatePipe, BrandGlyphComponent],
  template: `
    <div class="logo"><span class="logo-mark"><app-brand-glyph /></span><span>{{ 'BRAND.NAME' | translate }}</span></div>
    <div style="position:relative;z-index:1">
      <h2>{{ 'AUTH.BRAND_TITLE' | translate }}</h2>
      <p class="lead">{{ 'AUTH.BRAND_TEXT' | translate }}</p>
      <ul class="auth-features">
        <li><i class="bi bi-geo-alt"></i>{{ 'AUTH.FEATURE_LIVE' | translate }}</li>
        <li><i class="bi bi-signpost-split"></i>{{ 'AUTH.FEATURE_TRIPS' | translate }}</li>
        <li><i class="bi bi-fuel-pump"></i>{{ 'AUTH.FEATURE_FUEL' | translate }}</li>
        <li><i class="bi bi-bell"></i>{{ 'AUTH.FEATURE_ALERTS' | translate }}</li>
      </ul>
    </div>
    <div class="foot">© {{ 'BRAND.NAME' | translate }}</div>
  `,
  styleUrl: './auth-layout.css',
  // not scoped: the ".auth-brand h2" rules must reach this component's own content
  encapsulation: ViewEncapsulation.None,
  changeDetection: ChangeDetectionStrategy.Eager,
  host: { class: 'auth-brand' }
})
export class AuthBrandComponent {
}
