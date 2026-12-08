import { HttpErrorResponse } from '@angular/common/http';
import { readApiError } from './problem';

describe('readApiError', () => {
  it('reads code, detail and field errors from an RFC 7807 body', () => {
    const error = new HttpErrorResponse({
      status: 400,
      error: {
        title: 'Validation failed',
        detail: 'One or more fields are invalid.',
        code: 'VALIDATION_FAILED',
        errors: [{ field: 'email', message: 'must be a well-formed email address' }],
      },
    });

    const result = readApiError(error);

    expect(result.code).toBe('VALIDATION_FAILED');
    expect(result.message).toBe('One or more fields are invalid.');
    expect(result.fieldErrors['email']).toBe('must be a well-formed email address');
  });

  it('explains network failures in plain words', () => {
    const result = readApiError(new HttpErrorResponse({ status: 0 }));

    expect(result.code).toBe('NETWORK_ERROR');
    expect(result.message).toContain('Cannot reach the server');
  });

  it('falls back to the status when the body is not a problem document', () => {
    const result = readApiError(new HttpErrorResponse({ status: 502, error: '<html>Bad gateway</html>' }));

    expect(result.message).toBe('Request failed with status 502.');
  });
});
