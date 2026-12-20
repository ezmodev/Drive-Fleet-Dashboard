import { Pipe, PipeTransform, inject } from '@angular/core';
import { LanguageService } from '../core/language.service';
import { Named } from '../core/models';

/** Name in the current language: `row | localName`, or `row | localName:'patient'` for patientArabicName/... */
@Pipe({ name: 'localName', standalone: true, pure: false })
export class LocalNamePipe implements PipeTransform {
  private readonly language = inject(LanguageService);

  transform(value: unknown, prefix?: string): string {
    if (!value || typeof value !== 'object') {
      return '';
    }
    if (prefix) {
      const record = value as Record<string, string | null | undefined>;
      return this.language.name({
        arabicName: record[`${prefix}ArabicName`],
        englishName: record[`${prefix}EnglishName`]
      });
    }
    return this.language.name(value as Named);
  }
}

/** Money in Egyptian pounds, formatted for the current language. */
@Pipe({ name: 'money', standalone: true, pure: false })
export class MoneyPipe implements PipeTransform {
  private readonly language = inject(LanguageService);

  transform(value: number | string | null | undefined): string {
    const amount = Number(value ?? 0);
    return new Intl.NumberFormat(this.language.locale, {
      style: 'currency', currency: 'EGP', minimumFractionDigits: 2, maximumFractionDigits: 2
    }).format(Number.isFinite(amount) ? amount : 0);
  }
}

/** Dates/times from the API (ISO strings) in the current language. */
@Pipe({ name: 'appDate', standalone: true, pure: false })
export class AppDatePipe implements PipeTransform {
  private readonly language = inject(LanguageService);

  transform(value: string | null | undefined, mode: 'date' | 'datetime' | 'time' | 'clock' | 'month' = 'date'): string {
    if (!value) {
      return '—';
    }
    if (mode === 'time') {
      const [h, m] = value.split(':').map(Number);
      const date = new Date();
      date.setHours(h, m, 0, 0);
      return new Intl.DateTimeFormat(this.language.locale, { hour: 'numeric', minute: '2-digit' }).format(date);
    }
    const date = new Date(value.length === 10 ? `${value}T00:00:00` : value);
    if (Number.isNaN(date.getTime())) {
      return value;
    }
    if (mode === 'clock') {
      return new Intl.DateTimeFormat(this.language.locale, { hour: 'numeric', minute: '2-digit', second: '2-digit' }).format(date);
    }
    const options: Intl.DateTimeFormatOptions = mode === 'datetime'
      ? { year: 'numeric', month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit' }
      : mode === 'month'
        ? { year: 'numeric', month: 'long' }
        : { year: 'numeric', month: 'short', day: 'numeric' };
    return new Intl.DateTimeFormat(this.language.locale, options).format(date);
  }
}

/** Two-letter avatar initials. */
@Pipe({ name: 'initials', standalone: true })
export class InitialsPipe implements PipeTransform {
  transform(value: string | null | undefined): string {
    if (!value) {
      return '?';
    }
    const parts = value.trim().split(/\s+/);
    return (parts[0][0] + (parts.length > 1 ? parts[parts.length - 1][0] : '')).toUpperCase();
  }
}

export const SHARED_PIPES = [LocalNamePipe, MoneyPipe, AppDatePipe, InitialsPipe] as const;

/** Non-empty values joined with a separator: `[dose, frequency] | joinFilled`. */
@Pipe({ name: 'joinFilled', standalone: true })
export class JoinFilledPipe implements PipeTransform {
  transform(values: readonly (string | number | null | undefined)[], separator = ' · '): string {
    return values.filter(value => value !== null && value !== undefined && String(value).trim() !== '').join(separator);
  }
}
