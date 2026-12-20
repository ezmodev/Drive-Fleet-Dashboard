
import { Injectable, inject, signal, DOCUMENT } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { Lang, Named } from './models';

const STORAGE_KEY = 'fleet.lang';

/** Current UI language; switches text direction (RTL for Arabic) for the whole document. */
@Injectable({ providedIn: 'root' })
export class LanguageService {
  private readonly translate = inject(TranslateService);
  private readonly document = inject(DOCUMENT);

  readonly lang = signal<Lang>('ar');

  init(): void {
    this.translate.addLangs(['ar', 'en']);
    this.translate.setDefaultLang('ar');
    let saved: string | null = null;
    try {
      saved = localStorage.getItem(STORAGE_KEY);
    } catch {
      /* storage unavailable */
    }
    this.use(saved === 'en' ? 'en' : 'ar');
  }

  use(lang: Lang): void {
    this.lang.set(lang);
    this.translate.use(lang);
    const html = this.document.documentElement;
    html.lang = lang;
    html.dir = lang === 'ar' ? 'rtl' : 'ltr';
    try {
      localStorage.setItem(STORAGE_KEY, lang);
    } catch {
      /* storage unavailable */
    }
  }

  toggle(): void {
    this.use(this.lang() === 'ar' ? 'en' : 'ar');
  }

  /** Picks the name in the current language, falling back to the other one. */
  name(value: Named | null | undefined): string {
    if (!value) {
      return '';
    }
    const primary = this.lang() === 'ar' ? value.arabicName : value.englishName;
    const fallback = this.lang() === 'ar' ? value.englishName : value.arabicName;
    return primary || fallback || '';
  }

  get locale(): string {
    // Arabic text with Latin digits, so numbers look the same everywhere (IDs, phones, money)
    return this.lang() === 'ar' ? 'ar-EG-u-nu-latn' : 'en-US';
  }
}
