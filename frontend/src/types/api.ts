export interface FieldErrorResponse {
  field: string;
  message: string;
}

export interface ApiErrorResponse {
  timestamp: string;
  status: number;
  message: string;
  fieldErrors: FieldErrorResponse[];
}

export class ApiError extends Error {
  readonly status: number;
  readonly fieldErrors: FieldErrorResponse[];

  constructor(status: number, message: string, fieldErrors: FieldErrorResponse[] = []) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.fieldErrors = fieldErrors;
  }
}
