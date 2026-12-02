package br.edu.nupee.auth;

import br.edu.nupee.common.exception.ApiErrorResponse;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import tools.jackson.databind.json.JsonMapper;

final class SecurityHttpUtils {

	static final int MAX_BCRYPT_PASSWORD_BYTES = 72;

	private SecurityHttpUtils() {
	}

	static boolean exceedsBcryptByteLimit(String password) {
		return password != null && password.getBytes(StandardCharsets.UTF_8).length > MAX_BCRYPT_PASSWORD_BYTES;
	}

	static void writeErrorResponse(
			HttpServletResponse response,
			JsonMapper jsonMapper,
			HttpStatus status,
			String message) throws IOException {
		response.setStatus(status.value());
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		response.setCharacterEncoding(StandardCharsets.UTF_8.name());

		ApiErrorResponse body = new ApiErrorResponse(
				Instant.now(),
				status.value(),
				message,
				List.of());
		jsonMapper.writeValue(response.getWriter(), body);
	}

	static void addClearedSessionCookie(HttpServletResponse response, SecurityProperties properties) {
		ResponseCookie clearedCookie = ResponseCookie.from("JSESSIONID", "")
				.path("/")
				.maxAge(0)
				.httpOnly(true)
				.secure(properties.cookieSecure())
				.sameSite(properties.cookieSameSite())
				.build();
		response.addHeader(HttpHeaders.SET_COOKIE, clearedCookie.toString());
	}
}
