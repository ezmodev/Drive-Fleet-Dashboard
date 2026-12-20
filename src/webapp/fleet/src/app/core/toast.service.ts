import { Injectable, signal } from '@angular/core';

export type ToastType = 'success' | 'error' | 'info';

export interface Toast {
  id: number;
  type: ToastType;
  /** Translation key or plain text. */
  message: string;
  params?: Record<string, unknown>;
}

/** Non-blocking notifications (replaces the old alert() calls). */
@Injectable({ providedIn: 'root' })
export class ToastService {
  readonly toasts = signal<Toast[]>([]);
  private nextId = 1;

  success(message: string, params?: Record<string, unknown>): void {
    this.show('success', message, params);
  }

  error(message: string, params?: Record<string, unknown>): void {
    this.show('error', message, params, 6000);
  }

  info(message: string, params?: Record<string, unknown>, timeout?: number): void {
    this.show('info', message, params, timeout);
  }

  dismiss(id: number): void {
    this.toasts.update(list => list.filter(t => t.id !== id));
  }

  private show(type: ToastType, message: string, params?: Record<string, unknown>, timeout = 3500): void {
    const id = this.nextId++;
    // avoid stacking the same message several times (e.g. several failed calls at once)
    if (this.toasts().some(t => t.message === message && t.type === type)) {
      return;
    }
    this.toasts.update(list => [...list.slice(-3), { id, type, message, params }]);
    setTimeout(() => this.dismiss(id), timeout);
  }
}
