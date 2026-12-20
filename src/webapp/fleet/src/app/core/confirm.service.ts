import { Injectable, signal } from '@angular/core';

export interface ConfirmRequest {
  title: string;
  message: string;
  params?: Record<string, unknown>;
  confirmLabel?: string;
  tone?: 'danger' | 'primary';
  resolve: (confirmed: boolean) => void;
}

/** Promise-based confirmation dialog (rendered by ConfirmDialogComponent). */
@Injectable({ providedIn: 'root' })
export class ConfirmService {
  readonly current = signal<ConfirmRequest | null>(null);

  ask(options: Omit<ConfirmRequest, 'resolve'>): Promise<boolean> {
    return new Promise(resolve => {
      this.current.set({ ...options, resolve });
    });
  }

  answer(confirmed: boolean): void {
    const request = this.current();
    this.current.set(null);
    request?.resolve(confirmed);
  }
}
