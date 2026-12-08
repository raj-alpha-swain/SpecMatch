import { HttpErrorResponse } from '@angular/common/http';

interface FieldViolation {
  field: string;
  message: string;
}

/** RFC 7807 body produced by the Spring services. */
interface ProblemBody {
  title?: string;
  detail?: string;
  code?: string;
  errors?: FieldViolation[];
  properties?: { code?: string; errors?: FieldViolation[] };
}

export interface ApiError {
  status: number;
  code: string | null;
  message: string;
  fieldErrors: Record<string, string>;
}

/** Normalizes any HTTP failure into one shape the UI can render. */
export function readApiError(error: unknown): ApiError {
  if (!(error instanceof HttpErrorResponse)) {
    return { status: -1, code: null, message: 'Something unexpected happened.', fieldErrors: {} };
  }
  if (error.status === 0) {
    return {
      status: 0,
      code: 'NETWORK_ERROR',
      message: 'Cannot reach the server. Check your connection or that the backend is running.',
      fieldErrors: {},
    };
  }
  const body: ProblemBody = typeof error.error === 'object' && error.error !== null ? error.error : {};
  const violations = body.errors ?? body.properties?.errors ?? [];
  const fieldErrors: Record<string, string> = {};
  for (const violation of violations) {
    fieldErrors[violation.field] = violation.message;
  }
  return {
    status: error.status,
    code: body.code ?? body.properties?.code ?? null,
    message: body.detail ?? body.title ?? `Request failed with status ${error.status}.`,
    fieldErrors,
  };
}
