package br.edu.nupee.common.exception;

public record FieldErrorResponse(
		String field,
		String message) {
}
