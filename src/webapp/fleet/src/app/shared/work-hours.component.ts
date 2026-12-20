import { Component, Input, ChangeDetectionStrategy } from '@angular/core';
import { FormArray, FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { TranslatePipe } from '@ngx-translate/core';
import { WorkSchedule } from '../core/models';

/** ISO days in the Egyptian week order: Saturday first. */
export const WEEK_DAYS = [6, 7, 1, 2, 3, 4, 5];

export type WorkHoursForm = FormGroup<{ days: FormArray<FormControl<boolean>>; start: FormControl<string>; end: FormControl<string> }>;

export function workHoursForm(value?: WorkSchedule | null): WorkHoursForm {
  const days = value?.days ?? [6, 7, 1, 2, 3, 4];
  return new FormGroup({
    days: new FormArray(WEEK_DAYS.map(d => new FormControl(days.includes(d), { nonNullable: true }))),
    start: new FormControl(value?.start ?? '08:00', { nonNullable: true }),
    end: new FormControl(value?.end ?? '17:00', { nonNullable: true })
  });
}

export function workHoursValue(form: WorkHoursForm): WorkSchedule {
  const v = form.getRawValue();
  return { days: WEEK_DAYS.filter((_, i) => v.days[i]), start: v.start, end: v.end };
}

/** Work days and hours (company default, or one driver's own). */
@Component({
  selector: 'app-work-hours',
  imports: [ReactiveFormsModule, TranslatePipe],
  changeDetection: ChangeDetectionStrategy.Eager,
  template: `
    <div [formGroup]="form" class="form-grid">
      <div class="field span-12">
        <label>{{ 'WORK_HOURS.DAYS' | translate }}</label>
        <div class="chip-group" formArrayName="days">
          @for (day of days; track day; let i = $index) {
            <label class="chip-check"><input type="checkbox" [formControlName]="i" /><span>{{ 'ENUM.DAY.' + day | translate }}</span></label>
          }
        </div>
      </div>
      <div class="field span-6">
        <label>{{ 'WORK_HOURS.START' | translate }}</label>
        <input class="input" type="time" formControlName="start" />
      </div>
      <div class="field span-6">
        <label>{{ 'WORK_HOURS.END' | translate }}</label>
        <input class="input" type="time" formControlName="end" />
        <div class="field-hint">{{ 'WORK_HOURS.OVERNIGHT_HINT' | translate }}</div>
      </div>
    </div>
  `
})
export class WorkHoursComponent {
  @Input({ required: true }) form!: WorkHoursForm;
  readonly days = WEEK_DAYS;
}
