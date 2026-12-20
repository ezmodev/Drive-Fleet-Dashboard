import { Component, ChangeDetectionStrategy } from '@angular/core';

/** The Drive Fleet glyph (a route with a location pin) in the current text colour, for logo tiles. */
@Component({
  selector: 'app-brand-glyph',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <svg viewBox="0 0 32 32" aria-hidden="true">
      <path d="M6 26c4-1 6-4 9-8s5-6 11-6" fill="none" stroke="currentColor" stroke-width="2.6" stroke-linecap="round" stroke-dasharray="0.1 4.6"/>
      <circle cx="6" cy="26" r="2.4" fill="currentColor"/>
      <path d="M24 3.5a5.5 5.5 0 0 0-5.5 5.5c0 4 5.5 9.5 5.5 9.5s5.5-5.5 5.5-9.5A5.5 5.5 0 0 0 24 3.5z" fill="currentColor"/>
      <circle cx="24" cy="9" r="2" fill="#0f172a"/>
    </svg>
  `,
  styles: [`:host { display: inline-grid; place-items: center; width: 62%; height: 62%; } svg { width: 100%; height: 100%; }`]
})
export class BrandGlyphComponent {
}
