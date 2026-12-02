package br.edu.nupee.common.exception;

import java.time.Instant;
import java.util.List;

/**
 * Contrato único de respostas de erro HTTP da API.
 */
public record ApiErrorResponse(
		Instant timestamp,
		int status,
		String message,
		List<FieldErrorResponse> fieldErrors) {

	public ApiErrorResponse {
		fieldErrors = fieldErrors == null ? List.of() : List.copyOf(fieldErrors);
	}
}
