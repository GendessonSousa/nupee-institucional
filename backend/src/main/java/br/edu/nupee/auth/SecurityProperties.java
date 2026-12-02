package br.edu.nupee.auth;

import java.util.List;
import java.util.Locale;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "nupee.security")
public record SecurityProperties(
		List<String> corsAllowedOrigins,
		boolean cookieSecure,
		String cookieSameSite,
		String adminInitialEmail,
		String adminInitialPassword,
		String adminInitialName) {

	public SecurityProperties {
		corsAllowedOrigins = corsAllowedOrigins == null ? List.of() : List.copyOf(corsAllowedOrigins);
		cookieSameSite = normalizeAndValidateSameSite(cookieSameSite, cookieSecure);
	}

	private static String normalizeAndValidateSameSite(String value, boolean cookieSecure) {
		String normalized;
		if (value == null || value.isBlank()) {
			normalized = "Lax";
		} else {
			normalized = switch (value.trim().toLowerCase(Locale.ROOT)) {
				case "lax" -> "Lax";
				case "strict" -> "Strict";
				case "none" -> "None";
				default -> throw new IllegalStateException(
						"SESSION_COOKIE_SAME_SITE inválido: utilize 'lax', 'strict' ou 'none'.");
			};
		}
		if ("None".equals(normalized) && !cookieSecure) {
			throw new IllegalStateException("SESSION_COOKIE_SAME_SITE=none exige SESSION_COOKIE_SECURE=true.");
		}
		return normalized;
	}
}
