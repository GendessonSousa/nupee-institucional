package br.edu.nupee.media;

import java.net.URI;
import java.util.Locale;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "nupee.storage.photos.r2")
public record R2StorageProperties(
		String endpoint,
		String bucket,
		String accessKeyId,
		String secretAccessKey,
		String keyPrefix,
		String region) {

	public ValidatedR2Settings validated() {
		URI endpointUri = validateEndpoint(endpoint);
		String normalizedBucket = validateBucket(bucket);
		String normalizedAccessKeyId = requireText(accessKeyId, "R2_ACCESS_KEY_ID é obrigatório quando o provider de armazenamento é 'r2'.");
		String normalizedSecretAccessKey = requireText(secretAccessKey, "R2_SECRET_ACCESS_KEY é obrigatório quando o provider de armazenamento é 'r2'.");
		String normalizedRegion = (region == null || region.isBlank()) ? "auto" : region.trim();
		String normalizedPrefix = normalizeKeyPrefix(keyPrefix);

		return new ValidatedR2Settings(
				endpointUri,
				normalizedBucket,
				normalizedAccessKeyId,
				normalizedSecretAccessKey,
				normalizedPrefix,
				normalizedRegion);
	}

	private static URI validateEndpoint(String rawEndpoint) {
		String trimmed = requireText(rawEndpoint, "R2_ENDPOINT é obrigatório quando o provider de armazenamento é 'r2'.");
		URI uri;
		try {
			uri = URI.create(trimmed);
		} catch (IllegalArgumentException ex) {
			throw new IllegalStateException("R2_ENDPOINT inválido: informe uma URL HTTP/HTTPS válida.", ex);
		}
		String scheme = uri.getScheme();
		if (scheme == null || (!"https".equalsIgnoreCase(scheme) && !"http".equalsIgnoreCase(scheme))) {
			throw new IllegalStateException("R2_ENDPOINT deve utilizar o esquema https (ou http em testes controlados).");
		}
		String host = uri.getHost();
		if (host == null || host.isBlank()) {
			throw new IllegalStateException("R2_ENDPOINT deve informar um host válido.");
		}
		if (uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null) {
			throw new IllegalStateException("R2_ENDPOINT não deve conter credenciais embutidas, query string ou fragmento.");
		}
		return uri;
	}

	private static String validateBucket(String rawBucket) {
		String trimmed = requireText(rawBucket, "R2_BUCKET é obrigatório quando o provider de armazenamento é 'r2'.");
		if (trimmed.contains("/") || trimmed.contains("\\") || trimmed.contains("..") || !trimmed.equals(trimmed.toLowerCase(Locale.ROOT))) {
			throw new IllegalStateException("R2_BUCKET inválido: informe apenas o nome do bucket em letras minúsculas.");
		}
		for (int i = 0; i < trimmed.length(); i++) {
			if (Character.isWhitespace(trimmed.charAt(i))) {
				throw new IllegalStateException("R2_BUCKET inválido: não pode conter espaços em branco.");
			}
		}
		return trimmed;
	}

	private static String normalizeKeyPrefix(String rawPrefix) {
		if (rawPrefix == null || rawPrefix.isBlank()) {
			return "team/";
		}
		String trimmed = rawPrefix.trim();
		if (trimmed.contains("\\") || trimmed.contains("..")) {
			throw new IllegalStateException("R2_KEY_PREFIX inválido: caminho relativo não permitido.");
		}
		while (trimmed.startsWith("/")) {
			trimmed = trimmed.substring(1);
		}
		if (trimmed.isEmpty()) {
			return "";
		}
		return trimmed.endsWith("/") ? trimmed : trimmed + "/";
	}

	private static String requireText(String value, String message) {
		if (value == null || value.isBlank()) {
			throw new IllegalStateException(message);
		}
		return value.trim();
	}

	public record ValidatedR2Settings(
			URI endpointUri,
			String bucket,
			String accessKeyId,
			String secretAccessKey,
			String keyPrefix,
			String region) {
	}
}
