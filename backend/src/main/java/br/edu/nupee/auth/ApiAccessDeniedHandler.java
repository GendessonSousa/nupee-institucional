package br.edu.nupee.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import tools.jackson.databind.json.JsonMapper;

public class ApiAccessDeniedHandler implements AccessDeniedHandler {

	private final JsonMapper jsonMapper;

	public ApiAccessDeniedHandler(JsonMapper jsonMapper) {
		this.jsonMapper = jsonMapper;
	}

	@Override
	public void handle(
			HttpServletRequest request,
			HttpServletResponse response,
			AccessDeniedException accessDeniedException) throws IOException {
		SecurityHttpUtils.writeErrorResponse(
				response,
				jsonMapper,
				HttpStatus.FORBIDDEN,
				"Acesso negado ou token CSRF inválido.");
	}
}
