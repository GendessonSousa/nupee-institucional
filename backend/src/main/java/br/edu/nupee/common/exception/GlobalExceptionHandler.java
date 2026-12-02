package br.edu.nupee.common.exception;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.ElementKind;
import jakarta.validation.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.exc.InvalidFormatException;
import tools.jackson.databind.exc.MismatchedInputException;

@RestControllerAdvice
public class GlobalExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	private static final String INTERNAL_ERROR_MESSAGE =
			"Ocorreu um erro interno inesperado. Tente novamente mais tarde.";

	private static final Comparator<FieldErrorResponse> FIELD_ERROR_ORDER =
			Comparator.comparing(FieldErrorResponse::field, Comparator.nullsLast(String::compareTo))
					.thenComparing(FieldErrorResponse::message, Comparator.nullsLast(String::compareTo));

	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<ApiErrorResponse> handleMethodArgumentNotValid(MethodArgumentNotValidException ex) {
		List<FieldErrorResponse> errors = new ArrayList<>();
		addBindingErrors(
				errors,
				ex.getBindingResult().getFieldErrors(),
				ex.getBindingResult().getGlobalErrors());
		errors.sort(FIELD_ERROR_ORDER);

		return buildResponse(HttpStatus.BAD_REQUEST, "Erro de validação nos dados enviados.", errors);
	}

	@ExceptionHandler(HandlerMethodValidationException.class)
	public ResponseEntity<ApiErrorResponse> handleHandlerMethodValidation(HandlerMethodValidationException ex) {
		if (ex.isForReturnValue()) {
			log.error("Erro de validação no valor de retorno do controller", ex);
			return buildResponse(HttpStatus.INTERNAL_SERVER_ERROR, INTERNAL_ERROR_MESSAGE, List.of());
		}

		List<FieldErrorResponse> errors = new ArrayList<>();
		for (ParameterValidationResult result : ex.getParameterValidationResults()) {
			if (result instanceof ParameterErrors parameterErrors) {
				addBindingErrors(
						errors,
						parameterErrors.getFieldErrors(),
						parameterErrors.getGlobalErrors());
			} else {
				String parameterName = extractParameterName(result);
				for (MessageSourceResolvable error : result.getResolvableErrors()) {
					String field = error instanceof FieldError fieldError ? fieldError.getField() : parameterName;
					errors.add(new FieldErrorResponse(
							field,
							sanitizeMessage(error.getDefaultMessage(), "Valor inválido.")));
				}
			}
		}
		for (MessageSourceResolvable error : ex.getCrossParameterValidationResults()) {
			errors.add(new FieldErrorResponse(
					"request",
					sanitizeMessage(error.getDefaultMessage(), "Parâmetros inválidos.")));
		}
		errors.sort(FIELD_ERROR_ORDER);

		return buildResponse(HttpStatus.BAD_REQUEST, "Erro de validação nos parâmetros enviados.", errors);
	}

	@ExceptionHandler(ConstraintViolationException.class)
	public ResponseEntity<ApiErrorResponse> handleConstraintViolation(ConstraintViolationException ex) {
		List<FieldErrorResponse> errors = ex.getConstraintViolations()
				.stream()
				.map(this::toFieldError)
				.sorted(FIELD_ERROR_ORDER)
				.toList();

		return buildResponse(HttpStatus.BAD_REQUEST, "Erro de validação nos parâmetros enviados.", errors);
	}

	@ExceptionHandler(HttpMessageNotReadableException.class)
	public ResponseEntity<ApiErrorResponse> handleHttpMessageNotReadable(HttpMessageNotReadableException ex) {
		Throwable cause = ex.getCause();
		if (cause instanceof InvalidFormatException invalidFormatException) {
			String field = extractFieldPath(invalidFormatException.getPath());
			if (field != null) {
				String fieldMessage = invalidFormatException.getTargetType() != null
						&& invalidFormatException.getTargetType().isEnum()
						? "Valor inválido para a opção informada."
						: "Formato de valor inválido para o campo informado.";
				return buildResponse(
						HttpStatus.BAD_REQUEST,
						"Erro de validação nos dados enviados.",
						List.of(new FieldErrorResponse(field, fieldMessage)));
			}
		} else if (cause instanceof MismatchedInputException mismatchedInputException) {
			String field = extractFieldPath(mismatchedInputException.getPath());
			if (field != null) {
				return buildResponse(
						HttpStatus.BAD_REQUEST,
						"Erro de validação nos dados enviados.",
						List.of(new FieldErrorResponse(field, "Tipo de dado inválido para o campo informado.")));
			}
		}

		return buildResponse(
				HttpStatus.BAD_REQUEST,
				"Corpo da requisição inválido ou JSON malformado.",
				List.of());
	}

	@ExceptionHandler(MethodArgumentTypeMismatchException.class)
	public ResponseEntity<ApiErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
		String parameterName = sanitizeMessage(ex.getName(), "parâmetro");
		return buildResponse(
				HttpStatus.BAD_REQUEST,
				"Parâmetro de requisição inválido.",
				List.of(new FieldErrorResponse(parameterName, "Valor inválido para o parâmetro informado.")));
	}

	@ExceptionHandler(MissingServletRequestParameterException.class)
	public ResponseEntity<ApiErrorResponse> handleMissingParameter(MissingServletRequestParameterException ex) {
		return buildResponse(
				HttpStatus.BAD_REQUEST,
				"Parâmetro obrigatório ausente.",
				List.of(new FieldErrorResponse(ex.getParameterName(), "Parâmetro obrigatório não informado.")));
	}

	@ExceptionHandler(BusinessValidationException.class)
	public ResponseEntity<ApiErrorResponse> handleBusinessValidation(BusinessValidationException ex) {
		return buildResponse(
				HttpStatus.BAD_REQUEST,
				sanitizeMessage(ex.getMessage(), "Requisição inválida."),
				List.of());
	}

	@ExceptionHandler(ResourceNotFoundException.class)
	public ResponseEntity<ApiErrorResponse> handleResourceNotFound(ResourceNotFoundException ex) {
		return buildResponse(
				HttpStatus.NOT_FOUND,
				sanitizeMessage(ex.getMessage(), "Recurso não encontrado."),
				List.of());
	}

	@ExceptionHandler(NoResourceFoundException.class)
	public ResponseEntity<ApiErrorResponse> handleNoResourceFound(NoResourceFoundException ex) {
		return buildResponse(HttpStatus.NOT_FOUND, "Recurso não encontrado.", List.of());
	}

	@ExceptionHandler(ConflictException.class)
	public ResponseEntity<ApiErrorResponse> handleConflict(ConflictException ex) {
		return buildResponse(
				HttpStatus.CONFLICT,
				sanitizeMessage(ex.getMessage(), "Conflito ao processar a operação."),
				List.of());
	}

	@ExceptionHandler(MaxUploadSizeExceededException.class)
	public ResponseEntity<ApiErrorResponse> handleMaxUploadSizeExceeded(MaxUploadSizeExceededException ex) {
		return buildResponse(
				HttpStatus.CONTENT_TOO_LARGE,
				"O arquivo enviado excede o tamanho máximo permitido.",
				List.of());
	}

	@ExceptionHandler(MissingServletRequestPartException.class)
	public ResponseEntity<ApiErrorResponse> handleMissingServletRequestPart(MissingServletRequestPartException ex) {
		String partName = sanitizeMessage(ex.getRequestPartName(), "file");
		return buildResponse(
				HttpStatus.BAD_REQUEST,
				"Arquivo obrigatório não enviado.",
				List.of(new FieldErrorResponse(partName, "Arquivo obrigatório não informado.")));
	}

	@ExceptionHandler(MultipartException.class)
	public ResponseEntity<ApiErrorResponse> handleMultipartException(MultipartException ex) {
		return buildResponse(
				HttpStatus.BAD_REQUEST,
				"Requisição multipart inválida ou malformada.",
				List.of());
	}

	@ExceptionHandler(HttpRequestMethodNotSupportedException.class)
	public ResponseEntity<ApiErrorResponse> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex) {
		return buildResponse(
				HttpStatus.METHOD_NOT_ALLOWED,
				"Método HTTP não suportado para este endpoint.",
				List.of());
	}

	@ExceptionHandler(HttpMediaTypeNotSupportedException.class)
	public ResponseEntity<ApiErrorResponse> handleMediaTypeNotSupported(HttpMediaTypeNotSupportedException ex) {
		return buildResponse(
				HttpStatus.UNSUPPORTED_MEDIA_TYPE,
				"Tipo de conteúdo não suportado.",
				List.of());
	}

	@ExceptionHandler(AuthenticationException.class)
	public ResponseEntity<ApiErrorResponse> handleAuthenticationException(AuthenticationException ex) {
		return buildResponse(HttpStatus.UNAUTHORIZED, "Credenciais inválidas.", List.of());
	}

	@ExceptionHandler(ResponseStatusException.class)
	public ResponseEntity<ApiErrorResponse> handleResponseStatus(ResponseStatusException ex) {
		HttpStatusCode statusCode = ex.getStatusCode();
		if (statusCode.is5xxServerError()) {
			log.error("Erro interno em ResponseStatusException com status {}", statusCode.value(), ex);
			return buildResponse(statusCode, INTERNAL_ERROR_MESSAGE, List.of());
		}
		String message = sanitizeMessage(ex.getReason(), "Não foi possível processar a requisição.");
		return buildResponse(statusCode, message, List.of());
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<ApiErrorResponse> handleUnexpectedException(Exception ex) {
		log.error("Erro interno inesperado ao processar requisição", ex);
		return buildResponse(HttpStatus.INTERNAL_SERVER_ERROR, INTERNAL_ERROR_MESSAGE, List.of());
	}

	private void addBindingErrors(
			List<FieldErrorResponse> target,
			List<FieldError> fieldErrors,
			List<ObjectError> globalErrors) {
		for (FieldError fieldError : fieldErrors) {
			target.add(new FieldErrorResponse(
					fieldError.getField(),
					sanitizeMessage(fieldError.getDefaultMessage(), "Valor inválido.")));
		}
		for (ObjectError objectError : globalErrors) {
			target.add(new FieldErrorResponse(
					objectError.getObjectName(),
					sanitizeMessage(objectError.getDefaultMessage(), "Requisição inválida.")));
		}
	}

	private String extractParameterName(ParameterValidationResult result) {
		String name = result.getMethodParameter().getParameterName();
		String baseName = (name == null || name.isBlank()) ? "param" : name;
		if (result.getContainerIndex() != null) {
			return baseName + "[" + result.getContainerIndex() + "]";
		}
		return baseName;
	}

	private FieldErrorResponse toFieldError(ConstraintViolation<?> violation) {
		String path = extractViolationPath(violation.getPropertyPath());
		String message = sanitizeMessage(violation.getMessage(), "Valor inválido.");
		return new FieldErrorResponse(path, message);
	}

	private String extractViolationPath(Path propertyPath) {
		if (propertyPath == null) {
			return "param";
		}
		StringBuilder sb = new StringBuilder();
		for (Path.Node node : propertyPath) {
			ElementKind kind = node.getKind();
			if (kind == ElementKind.METHOD
					|| kind == ElementKind.CONSTRUCTOR
					|| kind == ElementKind.RETURN_VALUE
					|| kind == ElementKind.CROSS_PARAMETER
					|| kind == ElementKind.BEAN) {
				continue;
			}
			if (node.isInIterable() && node.getIndex() != null) {
				sb.append('[').append(node.getIndex()).append(']');
			}
			if (kind != ElementKind.CONTAINER_ELEMENT
					&& node.getName() != null
					&& !node.getName().isBlank()) {
				if (!sb.isEmpty()) {
					sb.append('.');
				}
				sb.append(node.getName());
			}
		}
		return sb.isEmpty() ? "param" : sb.toString();
	}

	private String extractFieldPath(List<JacksonException.Reference> path) {
		if (path == null || path.isEmpty()) {
			return null;
		}
		StringBuilder sb = new StringBuilder();
		for (JacksonException.Reference reference : path) {
			if (reference.getPropertyName() != null) {
				if (!sb.isEmpty()) {
					sb.append('.');
				}
				sb.append(reference.getPropertyName());
			} else if (reference.getIndex() >= 0) {
				sb.append('[').append(reference.getIndex()).append(']');
			}
		}
		return sb.isEmpty() ? null : sb.toString();
	}

	private String sanitizeMessage(String message, String fallback) {
		if (message == null || message.isBlank()) {
			return fallback;
		}
		return message;
	}

	private ResponseEntity<ApiErrorResponse> buildResponse(
			HttpStatusCode status,
			String message,
			List<FieldErrorResponse> fieldErrors) {
		ApiErrorResponse body = new ApiErrorResponse(
				Instant.now(),
				status.value(),
				message,
				fieldErrors);
		return ResponseEntity.status(status).body(body);
	}
}
