/** Server messages (codes or English text) mapped to translation keys. */
const SERVER_MESSAGES: [RegExp, string][] = [
  [/^ACCOUNT_LOCKED$/, 'AUTH.ACCOUNT_LOCKED'],
  [/^TOO_MANY_ATTEMPTS$/, 'AUTH.TOO_MANY_ATTEMPTS'],
  [/^USE_DRIVER_APP$/, 'AUTH.USE_DRIVER_APP'],
  [/^SIGNUP_CLOSED$/, 'AUTH.SIGNUP_CLOSED'],
  [/^RECEIPT_TOO_LARGE$/, 'FUEL.RECEIPT_TOO_LARGE'],
  [/^RECEIPT_NOT_IMAGE$/, 'FUEL.RECEIPT_NOT_IMAGE'],
  [/^VEHICLE_ARCHIVED$/, 'DRIVERS.VEHICLE_ARCHIVED'],
  [/^DRIVER_DISABLED$/, 'DRIVERS.DISABLED_CANNOT_ASSIGN'],
  [/^The current password is incorrect/, 'PROFILE.WRONG_CURRENT'],
  [/^The new password must be different/, 'PROFILE.SAME_PASSWORD'],
  [/^You do not have permission to perform this action/, 'ERRORS.FORBIDDEN'],
  [/^The operation conflicts with existing data/, 'SERVER.CONFLICT'],
  [/^An unexpected error occurred/, 'ERRORS.UNEXPECTED'],
  [/not found( with ID: \d+)?$/i, 'SERVER.NOT_FOUND']
];

/** Translation key for a known server message, or the message itself. */
export function serverMessageKey(message: string): string {
  const match = SERVER_MESSAGES.find(([pattern]) => pattern.test(message));
  return match ? match[1] : message;
}

/** Same, for messages shown under a form field (the server sends VALIDATION.* keys for its own checks). */
export function serverFieldMessageKey(message: string): string {
  if (/^VALIDATION\./.test(message)) {
    return message;
  }
  const key = serverMessageKey(message);
  if (key !== message) {
    return key;
  }
  return /must not be blank|must not be null|is required$/i.test(message) ? 'VALIDATION.REQUIRED' : 'VALIDATION.INVALID';
}
