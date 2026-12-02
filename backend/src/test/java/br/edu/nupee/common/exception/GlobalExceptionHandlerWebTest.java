package br.edu.nupee.common.exception;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.edu.nupee.auth.SecurityConfig;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.server.ResponseStatusException;

@WebMvcTest(
		controllers = GlobalExceptionHandlerWebTest.TestErrorController.class,
		excludeFilters = @ComponentScan.Filter(
				type = FilterType.ASSIGNABLE_TYPE,
				classes = SecurityConfig.class))
@AutoConfigureMockMvc(addFilters = false)
@Import({
		GlobalExceptionHandler.class,
		GlobalExceptionHandlerWebTest.TestErrorController.class,
		GlobalExceptionHandlerWebTest.ValidatedParamHelper.class
})
class GlobalExceptionHandlerWebTest {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void beanValidationShouldReturn400WithSortedFieldErrorsAndAllContractFields() throws Exception {
		String body = """
				{
				  "title": "   ",
				  "category": "ALPHA",
				  "order": -1
				}
				""";

		mockMvc.perform(post("/api/test-errors/validate")
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.timestamp").isNotEmpty())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message").value("Erro de validação nos dados enviados."))
				.andExpect(jsonPath("$.fieldErrors.length()").value(2))
				.andExpect(jsonPath("$.fieldErrors[0].field").value("order"))
				.andExpect(jsonPath("$.fieldErrors[0].message").value("Ordem mínima é zero."))
				.andExpect(jsonPath("$.fieldErrors[1].field").value("title"))
				.andExpect(jsonPath("$.fieldErrors[1].message").value("Título é obrigatório."));
	}

	@Test
	void malformedJsonShouldReturn400WithEmptyFieldErrorsAndNoJacksonDetails() throws Exception {
		mockMvc.perform(post("/api/test-errors/validate")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{ \"title\": "))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.timestamp").isNotEmpty())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message").value("Corpo da requisição inválido ou JSON malformado."))
				.andExpect(jsonPath("$.fieldErrors").isArray())
				.andExpect(jsonPath("$.fieldErrors.length()").value(0))
				.andExpect(content().string(not(containsString("tools.jackson"))))
				.andExpect(content().string(not(containsString("Unexpected end-of-input"))));
	}

	@Test
	void invalidEnumShouldReturn400WithoutLeakingJavaClassNames() throws Exception {
		String body = """
				{
				  "title": "Válido",
				  "category": "INVALID_ENUM",
				  "order": 1
				}
				""";

		mockMvc.perform(post("/api/test-errors/validate")
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.timestamp").isNotEmpty())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message").value("Erro de validação nos dados enviados."))
				.andExpect(jsonPath("$.fieldErrors.length()").value(1))
				.andExpect(jsonPath("$.fieldErrors[0].field").value("category"))
				.andExpect(jsonPath("$.fieldErrors[0].message").value("Valor inválido para a opção informada."))
				.andExpect(content().string(not(containsString("SampleCategory"))))
				.andExpect(content().string(not(containsString("br.edu.nupee"))));
	}

	@Test
	void invalidPathParameterShouldReturn400WithoutExposingJavaTypes() throws Exception {
		mockMvc.perform(get("/api/test-errors/items/abc"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.timestamp").isNotEmpty())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message").value("Parâmetro de requisição inválido."))
				.andExpect(jsonPath("$.fieldErrors.length()").value(1))
				.andExpect(jsonPath("$.fieldErrors[0].field").value("id"))
				.andExpect(content().string(not(containsString("java.lang.Long"))));
	}

	@Test
	void notFoundAndConflictExceptionsShouldReturn404And409WithEmptyFieldErrors() throws Exception {
		mockMvc.perform(get("/api/test-errors/not-found"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.timestamp").isNotEmpty())
				.andExpect(jsonPath("$.status").value(404))
				.andExpect(jsonPath("$.message").value("Registro não encontrado no teste."))
				.andExpect(jsonPath("$.fieldErrors").isArray())
				.andExpect(jsonPath("$.fieldErrors.length()").value(0));

		mockMvc.perform(get("/api/test-errors/conflict"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.timestamp").isNotEmpty())
				.andExpect(jsonPath("$.status").value(409))
				.andExpect(jsonPath("$.message").value("Conflito de negócio simulado."))
				.andExpect(jsonPath("$.fieldErrors").isArray())
				.andExpect(jsonPath("$.fieldErrors.length()").value(0));
	}

	@Test
	void maxUploadSizeExceededShouldReturn413() throws Exception {
		mockMvc.perform(get("/api/test-errors/payload-too-large"))
				.andExpect(status().isContentTooLarge())
				.andExpect(jsonPath("$.timestamp").isNotEmpty())
				.andExpect(jsonPath("$.status").value(413))
				.andExpect(jsonPath("$.message").value("O arquivo enviado excede o tamanho máximo permitido."))
				.andExpect(jsonPath("$.fieldErrors").isArray())
				.andExpect(jsonPath("$.fieldErrors.length()").value(0));
	}

	@Test
	void unexpectedErrorShouldReturn500WithoutLeakingStackTraceOrInternalDetails() throws Exception {
		mockMvc.perform(get("/api/test-errors/unexpected"))
				.andExpect(status().isInternalServerError())
				.andExpect(jsonPath("$.timestamp").isNotEmpty())
				.andExpect(jsonPath("$.status").value(500))
				.andExpect(jsonPath("$.message")
						.value("Ocorreu um erro interno inesperado. Tente novamente mais tarde."))
				.andExpect(jsonPath("$.fieldErrors").isArray())
				.andExpect(jsonPath("$.fieldErrors.length()").value(0))
				.andExpect(content().string(not(containsString("SELECT"))))
				.andExpect(content().string(not(containsString("admin_users"))))
				.andExpect(content().string(not(containsString("password_hash"))))
				.andExpect(content().string(not(containsString("IllegalStateException"))))
				.andExpect(content().string(not(containsString("br.edu.nupee"))));

		mockMvc.perform(get("/api/test-errors/status-500"))
				.andExpect(status().isInternalServerError())
				.andExpect(jsonPath("$.status").value(500))
				.andExpect(jsonPath("$.message")
						.value("Ocorreu um erro interno inesperado. Tente novamente mais tarde."))
				.andExpect(content().string(not(containsString("JDBC_INTERNAL_SECRET"))));
	}

	@Test
	void methodNotSupportedShouldReturn405WithContract() throws Exception {
		mockMvc.perform(delete("/api/test-errors/validate"))
				.andExpect(status().isMethodNotAllowed())
				.andExpect(jsonPath("$.timestamp").isNotEmpty())
				.andExpect(jsonPath("$.status").value(405))
				.andExpect(jsonPath("$.message").value("Método HTTP não suportado para este endpoint."))
				.andExpect(jsonPath("$.fieldErrors").isArray())
				.andExpect(jsonPath("$.fieldErrors.length()").value(0));
	}

	@Test
	void mediaTypeNotSupportedShouldReturn415WithContract() throws Exception {
		mockMvc.perform(post("/api/test-errors/validate")
						.contentType(MediaType.TEXT_PLAIN)
						.content("conteudo simples"))
				.andExpect(status().isUnsupportedMediaType())
				.andExpect(jsonPath("$.timestamp").isNotEmpty())
				.andExpect(jsonPath("$.status").value(415))
				.andExpect(jsonPath("$.message").value("Tipo de conteúdo não suportado."))
				.andExpect(jsonPath("$.fieldErrors").isArray())
				.andExpect(jsonPath("$.fieldErrors.length()").value(0));
	}

	@Test
	void missingRouteShouldReturn404NoResourceFoundWithContract() throws Exception {
		mockMvc.perform(get("/api/test-errors/rota-inexistente"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.timestamp").isNotEmpty())
				.andExpect(jsonPath("$.status").value(404))
				.andExpect(jsonPath("$.message").value("Recurso não encontrado."))
				.andExpect(jsonPath("$.fieldErrors").isArray())
				.andExpect(jsonPath("$.fieldErrors.length()").value(0));
	}

	@Test
	void missingRequestParameterShouldReturn400WithFieldError() throws Exception {
		mockMvc.perform(get("/api/test-errors/required-param"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.timestamp").isNotEmpty())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message").value("Parâmetro obrigatório ausente."))
				.andExpect(jsonPath("$.fieldErrors").isArray())
				.andExpect(jsonPath("$.fieldErrors.length()").value(1))
				.andExpect(jsonPath("$.fieldErrors[0].field").value("q"))
				.andExpect(jsonPath("$.fieldErrors[0].message").value("Parâmetro obrigatório não informado."));
	}

	@Test
	void mismatchedInputShouldReturn400WithoutTechnicalDetails() throws Exception {
		String body = """
				{
				  "title": { "nested": true },
				  "category": "ALPHA",
				  "order": 1
				}
				""";

		mockMvc.perform(post("/api/test-errors/validate")
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.timestamp").isNotEmpty())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message").value("Erro de validação nos dados enviados."))
				.andExpect(jsonPath("$.fieldErrors").isArray())
				.andExpect(jsonPath("$.fieldErrors.length()").value(1))
				.andExpect(jsonPath("$.fieldErrors[0].field").value("title"))
				.andExpect(jsonPath("$.fieldErrors[0].message").value("Tipo de dado inválido para o campo informado."))
				.andExpect(content().string(not(containsString("tools.jackson"))))
				.andExpect(content().string(not(containsString("MismatchedInputException"))))
				.andExpect(content().string(not(containsString("SamplePayload"))));
	}

	@Test
	void responseStatus4xxShouldPreserveStatusAndSafeMessage() throws Exception {
		mockMvc.perform(get("/api/test-errors/status-403"))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.timestamp").isNotEmpty())
				.andExpect(jsonPath("$.status").value(403))
				.andExpect(jsonPath("$.message").value("Operação não permitida para este estado."))
				.andExpect(jsonPath("$.fieldErrors").isArray())
				.andExpect(jsonPath("$.fieldErrors.length()").value(0));
	}

	@Test
	void handlerMethodValidationShouldReturn400WithSortedParameterErrorsAndNoInternals() throws Exception {
		mockMvc.perform(get("/api/test-errors/method-validation/0").param("q", "   "))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.timestamp").isNotEmpty())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message").value("Erro de validação nos parâmetros enviados."))
				.andExpect(jsonPath("$.fieldErrors").isArray())
				.andExpect(jsonPath("$.fieldErrors.length()").value(2))
				.andExpect(jsonPath("$.fieldErrors[0].field").value("id"))
				.andExpect(jsonPath("$.fieldErrors[0].message").value("ID deve ser positivo."))
				.andExpect(jsonPath("$.fieldErrors[1].field").value("q"))
				.andExpect(jsonPath("$.fieldErrors[1].message").value("Termo é obrigatório."))
				.andExpect(content().string(not(containsString("org.springframework"))))
				.andExpect(content().string(not(containsString("TestErrorController"))));
	}

	@Test
	void constraintViolationShouldReturn400WithFieldNameWithoutMethodPrefix() throws Exception {
		mockMvc.perform(get("/api/test-errors/constraint-violation").param("code", "0"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.timestamp").isNotEmpty())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message").value("Erro de validação nos parâmetros enviados."))
				.andExpect(jsonPath("$.fieldErrors").isArray())
				.andExpect(jsonPath("$.fieldErrors.length()").value(1))
				.andExpect(jsonPath("$.fieldErrors[0].field").value("code"))
				.andExpect(jsonPath("$.fieldErrors[0].message").value("Código deve ser positivo."))
				.andExpect(content().string(not(containsString("verifyPositive"))))
				.andExpect(content().string(not(containsString("ValidatedParamHelper"))));
	}

	@TestComponent
	@RestController
	@RequestMapping("/api/test-errors")
	static class TestErrorController {

		private final ValidatedParamHelper validatedParamHelper;

		TestErrorController(ValidatedParamHelper validatedParamHelper) {
			this.validatedParamHelper = validatedParamHelper;
		}

		@PostMapping("/validate")
		public void validate(@Valid @RequestBody SamplePayload payload) {
		}

		@GetMapping("/items/{id}")
		public void item(@PathVariable Long id) {
		}

		@GetMapping("/not-found")
		public void notFound() {
			throw new ResourceNotFoundException("Registro não encontrado no teste.");
		}

		@GetMapping("/conflict")
		public void conflict() {
			throw new ConflictException("Conflito de negócio simulado.");
		}

		@GetMapping("/payload-too-large")
		public void payloadTooLarge() {
			throw new MaxUploadSizeExceededException(2_097_152L);
		}

		@GetMapping("/unexpected")
		public void unexpected() {
			throw new IllegalStateException("SELECT password_hash FROM admin_users WHERE id = 1");
		}

		@GetMapping("/status-500")
		public void status500() {
			throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "JDBC_INTERNAL_SECRET");
		}

		@GetMapping("/status-403")
		public void status403() {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Operação não permitida para este estado.");
		}

		@GetMapping("/required-param")
		public void requiredParam(@RequestParam String q) {
		}

		@GetMapping("/method-validation/{id}")
		public void methodValidation(
				@PathVariable @Min(value = 1, message = "ID deve ser positivo.") Long id,
				@RequestParam @NotBlank(message = "Termo é obrigatório.") String q) {
		}

		@GetMapping("/constraint-violation")
		public void constraintViolation(@RequestParam Long code) {
			validatedParamHelper.verifyPositive(code);
		}
	}

	@TestComponent
	@Validated
	static class ValidatedParamHelper {

		void verifyPositive(@Min(value = 1, message = "Código deve ser positivo.") Long code) {
		}
	}

	enum SampleCategory {
		ALPHA,
		BETA
	}

	record SamplePayload(
			@NotBlank(message = "Título é obrigatório.")
			String title,

			@NotNull(message = "Categoria é obrigatória.")
			SampleCategory category,

			@Min(value = 0, message = "Ordem mínima é zero.")
			int order) {
	}
}
