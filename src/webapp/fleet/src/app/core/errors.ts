import { HttpErrorResponse } from '@angular/common/http';
import { AbstractControl, FormGroup } from '@angular/forms';
import { ApiError } from './models';
import { serverFieldMessageKey, serverMessageKey } from './server-messages';

/** Readable message from an API error: a translation key (known server messages are mapped) or the text. */
export function errorMessage(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    const body = error.error as Partial<ApiError> | null;
    if (body && typeof body === 'object' && body.message && body.message !== 'Validation failed') {
      return serverMessageKey(body.message);
    }
    if (error.status === 0) {
      return 'ERRORS.NETWORK';
    }
    if (error.status === 400) {
      return 'ERRORS.VALIDATION';
    }
  }
  return 'ERRORS.UNEXPECTED';
}

/** Finds a control by name in the form or any nested group (e.g. "nationalId" inside "person"). */
function findControl(group: FormGroup, name: string): AbstractControl | null {
  const direct = group.get(name);
  if (direct) {
    return direct;
  }
  for (const child of Object.values(group.controls)) {
    if (child instanceof FormGroup) {
      const found = findControl(child, name);
      if (found) {
        return found;
      }
    }
  }
  return null;
}

/**
 * Copies server-side field errors onto the matching form controls (shown by app-field-error), also
 * inside nested groups. Returns true when at least one field error was applied.
 */
export function applyServerErrors(form: FormGroup, error: unknown): boolean {
  if (!(error instanceof HttpErrorResponse)) {
    return false;
  }
  const fieldErrors = (error.error as Partial<ApiError> | null)?.fieldErrors;
  if (!fieldErrors) {
    return false;
  }
  let applied = false;
  Object.entries(fieldErrors).forEach(([field, message]) => {
    const control = findControl(form, field);
    if (control) {
      control.setErrors({ ...(control.errors ?? {}), server: serverFieldMessageKey(String(message)) });
      control.markAsTouched();
      applied = true;
    }
  });
  return applied;
}
