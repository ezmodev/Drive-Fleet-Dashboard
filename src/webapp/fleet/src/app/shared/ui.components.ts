import { Component, DestroyRef, EventEmitter, Input, OnInit, Output, inject, ChangeDetectionStrategy } from '@angular/core';
import { NgClass } from '@angular/common';
import { AbstractControl, FormControl, ReactiveFormsModule } from '@angular/forms';
import { TranslatePipe } from '@ngx-translate/core';
import { debounceTime, distinctUntilChanged } from 'rxjs';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ToastService } from '../core/toast.service';
import { ConfirmService } from '../core/confirm.service';

/** Page title with icon, subtitle and projected action buttons. */
@Component({
    selector: 'app-page-header',
    imports: [NgClass, TranslatePipe],
    changeDetection: ChangeDetectionStrategy.Eager,
    template: `
    <div class="page-header">
      <div class="title-wrap">
        <div class="title-icon"><i class="bi" [ngClass]="icon"></i></div>
        <div>
          <h1>{{ title | translate }}</h1>
          @if (subtitle) { <p class="subtitle">{{ subtitle | translate }}</p> }
        </div>
      </div>
      <div class="actions no-print"><ng-content></ng-content></div>
    </div>
  `
})
export class PageHeaderComponent {
  @Input({ required: true }) title = '';
  @Input() subtitle = '';
  @Input() icon = 'bi-grid';
}

/** Shows the first validation message of a touched control (client or server side). */
@Component({
    selector: 'app-field-error',
    imports: [TranslatePipe],
    changeDetection: ChangeDetectionStrategy.Eager,
    template: `
    @if (message; as m) {
      <div class="field-error">{{ m.key | translate: m.params }}</div>
    }
  `
})
export class FieldErrorComponent {
  @Input({ required: true }) control: AbstractControl | null = null;

  get message(): { key: string; params?: Record<string, unknown> } | null {
    const control = this.control;
    if (!control || !control.errors || !(control.touched || control.dirty)) {
      return null;
    }
    const errors = control.errors;
    if (errors['server']) { return { key: String(errors['server']) }; }
    if (errors['required']) { return { key: 'VALIDATION.REQUIRED' }; }
    if (errors['email']) { return { key: 'VALIDATION.EMAIL' }; }
    if (errors['minlength']) { return { key: 'VALIDATION.MIN_LENGTH', params: { n: errors['minlength'].requiredLength } }; }
    if (errors['maxlength']) { return { key: 'VALIDATION.MAX_LENGTH', params: { n: errors['maxlength'].requiredLength } }; }
    if (errors['min']) { return { key: 'VALIDATION.MIN', params: { n: errors['min'].min } }; }
    if (errors['max']) { return { key: 'VALIDATION.MAX', params: { n: errors['max'].max } }; }
    if (errors['nationalId']) { return { key: 'VALIDATION.NATIONAL_ID' }; }
    if (errors['phone']) { return { key: 'VALIDATION.PHONE' }; }
    if (errors['pattern']) { return { key: 'VALIDATION.PATTERN' }; }
    if (errors['pastDate']) { return { key: 'VALIDATION.PAST_DATE' }; }
    if (errors['mismatch']) { return { key: 'VALIDATION.MISMATCH' }; }
    return { key: 'VALIDATION.INVALID' };
  }
}

/** Search input that emits after the user stops typing. */
@Component({
    selector: 'app-search-box',
    imports: [ReactiveFormsModule, TranslatePipe],
    changeDetection: ChangeDetectionStrategy.Eager,
    template: `
    <div class="input-icon search">
      <i class="bi bi-search"></i>
      <input class="input" type="search" [formControl]="control" [placeholder]="placeholder | translate" />
    </div>
  `
})
export class SearchBoxComponent implements OnInit {
  @Input() placeholder = 'COMMON.SEARCH';
  @Input() set value(v: string | null | undefined) { this.control.setValue(v ?? '', { emitEvent: false }); }
  @Output() search = new EventEmitter<string>();

  readonly control = new FormControl('', { nonNullable: true });
  private readonly destroyRef = inject(DestroyRef);

  ngOnInit(): void {
    this.control.valueChanges
      .pipe(debounceTime(350), distinctUntilChanged(), takeUntilDestroyed(this.destroyRef))
      .subscribe(value => this.search.emit(value.trim()));
  }
}

/** Renders queued toasts (top corner). */
@Component({
    selector: 'app-toast-container',
    imports: [NgClass, TranslatePipe],
    changeDetection: ChangeDetectionStrategy.Eager,
    template: `
    <div class="toast-stack" aria-live="polite">
      @for (toast of toasts.toasts(); track toast.id) {
        <div class="toast-item" [ngClass]="toast.type" role="status">
          <i class="bi" [ngClass]="toast.type === 'success' ? 'bi-check-circle-fill' : toast.type === 'error' ? 'bi-exclamation-octagon-fill' : 'bi-info-circle-fill'"></i>
          <span class="msg">{{ toast.message | translate: toast.params }}</span>
          <button type="button" class="btn-icon" style="width:24px;height:24px" (click)="toasts.dismiss(toast.id)"
                  [attr.aria-label]="'COMMON.CLOSE' | translate"><i class="bi bi-x"></i></button>
        </div>
      }
    </div>
  `
})
export class ToastContainerComponent {
  readonly toasts = inject(ToastService);
}

/** Modal used by ConfirmService.ask(). */
@Component({
    selector: 'app-confirm-dialog',
    imports: [NgClass, TranslatePipe],
    changeDetection: ChangeDetectionStrategy.Eager,
    template: `
    @if (confirm.current(); as request) {
      <div class="modal-backdrop-custom" (click)="confirm.answer(false)">
        <div class="modal-card" role="dialog" aria-modal="true" (click)="$event.stopPropagation()">
          <div class="modal-body">
            <div class="modal-icon" [style.background]="request.tone === 'primary' ? 'var(--primary-50)' : null"
                 [style.color]="request.tone === 'primary' ? 'var(--primary)' : null">
              <i class="bi" [ngClass]="request.tone === 'primary' ? 'bi-question-circle' : 'bi-exclamation-triangle'"></i>
            </div>
            <div>
              <h4>{{ request.title | translate }}</h4>
              <p class="muted">{{ request.message | translate: request.params }}</p>
            </div>
          </div>
          <div class="modal-actions">
            <button type="button" class="btn btn-light" (click)="confirm.answer(false)">{{ 'COMMON.CANCEL' | translate }}</button>
            <button type="button" class="btn" [ngClass]="request.tone === 'primary' ? 'btn-primary' : 'btn-danger'"
                    (click)="confirm.answer(true)">{{ (request.confirmLabel ?? 'COMMON.CONFIRM') | translate }}</button>
          </div>
        </div>
      </div>
    }
  `
})
export class ConfirmDialogComponent {
  readonly confirm = inject(ConfirmService);
}
