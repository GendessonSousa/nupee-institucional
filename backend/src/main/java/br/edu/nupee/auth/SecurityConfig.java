package br.edu.nupee.auth;

import jakarta.servlet.DispatcherType;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configuration.WebSecurityCustomizer;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.RequestCacheConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import tools.jackson.databind.json.JsonMapper;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	@Bean
	AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
		return configuration.getAuthenticationManager();
	}

	@Bean
	SecurityContextRepository securityContextRepository() {
		return new HttpSessionSecurityContextRepository();
	}

	@Bean
	CookieCsrfTokenRepository csrfTokenRepository(SecurityProperties properties) {
		CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
		repository.setCookieCustomizer(cookie -> cookie
				.secure(properties.cookieSecure())
				.sameSite(properties.cookieSameSite()));
		return repository;
	}

	@Bean
	SpaCsrfTokenRequestHandler spaCsrfTokenRequestHandler() {
		return new SpaCsrfTokenRequestHandler();
	}

	@Bean
	SessionAuthenticationStrategy sessionAuthenticationStrategy(
			CookieCsrfTokenRepository csrfTokenRepository,
			SpaCsrfTokenRequestHandler csrfRequestHandler) {
		ChangeSessionIdAuthenticationStrategy sessionFixationStrategy = new ChangeSessionIdAuthenticationStrategy();
		CsrfAuthenticationStrategy csrfAuthenticationStrategy = new CsrfAuthenticationStrategy(csrfTokenRepository);
		csrfAuthenticationStrategy.setRequestHandler(csrfRequestHandler);
		return new CompositeSessionAuthenticationStrategy(List.of(
				sessionFixationStrategy,
				csrfAuthenticationStrategy));
	}

	@Bean
	CorsConfigurationSource corsConfigurationSource(SecurityProperties properties, Environment environment) {
		boolean allowLocalOrigins = environment.acceptsProfiles(Profiles.of("local"));
		List<String> allowedOrigins = properties.corsAllowedOrigins().stream()
				.map(String::trim)
				.filter(origin -> !origin.isBlank())
				.peek(origin -> validateAllowedOrigin(origin, allowLocalOrigins))
				.toList();

		CorsConfiguration configuration = new CorsConfiguration();
		configuration.setAllowedOrigins(allowedOrigins);
		configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
		configuration.setAllowedHeaders(List.of("Content-Type", "X-XSRF-TOKEN", "X-Requested-With", "Accept"));
		configuration.setAllowCredentials(true);
		configuration.setMaxAge(3600L);

		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/**", configuration);
		return source;
	}

	@Bean
	WebSecurityCustomizer webSecurityCustomizer(JsonMapper jsonMapper) {
		return web -> web.requestRejectedHandler((request, response, ex) ->
				SecurityHttpUtils.writeErrorResponse(
						response,
						jsonMapper,
						HttpStatus.BAD_REQUEST,
						"Requisição inválida."));
	}

	@Bean
	SecurityFilterChain securityFilterChain(
			HttpSecurity http,
			SecurityProperties properties,
			SecurityContextRepository securityContextRepository,
			CookieCsrfTokenRepository csrfTokenRepository,
			SpaCsrfTokenRequestHandler csrfRequestHandler,
			AdminUserRepository adminUserRepository,
			JsonMapper jsonMapper) throws Exception {
		ApiAuthenticationEntryPoint authenticationEntryPoint = new ApiAuthenticationEntryPoint(jsonMapper);
		ApiAccessDeniedHandler accessDeniedHandler = new ApiAccessDeniedHandler(jsonMapper);
		// Instanciado diretamente para executar apenas dentro da FilterChainProxy, sem registro duplicado no servlet.
		ActiveAdminVerificationFilter activeAdminVerificationFilter = new ActiveAdminVerificationFilter(
				adminUserRepository,
				authenticationEntryPoint,
				csrfTokenRepository,
				properties);

		return http
				.cors(Customizer.withDefaults())
				.csrf(csrf -> csrf
						.csrfTokenRepository(csrfTokenRepository)
						.csrfTokenRequestHandler(csrfRequestHandler))
				.requestCache(RequestCacheConfigurer::disable)
				.formLogin(AbstractHttpConfigurer::disable)
				.httpBasic(AbstractHttpConfigurer::disable)
				.securityContext(securityContext -> securityContext
						.securityContextRepository(securityContextRepository))
				.sessionManagement(session -> session
						.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
				.exceptionHandling(ex -> ex
						.authenticationEntryPoint(authenticationEntryPoint)
						.accessDeniedHandler(accessDeniedHandler))
				.logout(logout -> logout
						.logoutUrl("/api/auth/logout")
						.addLogoutHandler((request, response, authentication) ->
								SecurityHttpUtils.addClearedSessionCookie(response, properties))
						.logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
				.addFilterAfter(activeAdminVerificationFilter, AnonymousAuthenticationFilter.class)
				.authorizeHttpRequests(auth -> auth
						.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
						.requestMatchers(HttpMethod.GET, "/api/health").permitAll()
						.requestMatchers(HttpMethod.GET, "/api/public/**").permitAll()
						.requestMatchers(HttpMethod.GET, "/api/auth/csrf").permitAll()
						.requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/logout").permitAll()
						.requestMatchers(HttpMethod.GET, "/api/auth/me").authenticated()
						.requestMatchers("/api/admin/**").authenticated()
						.anyRequest().authenticated())
				.build();
	}

	private static void validateAllowedOrigin(String origin, boolean allowLocalOrigins) {
		if (origin.contains("*")) {
			throw new IllegalStateException(
					"CORS_ALLOWED_ORIGINS não permite curingas ('*') quando credenciais estão habilitadas.");
		}
		URI uri;
		try {
			uri = URI.create(origin);
		} catch (IllegalArgumentException ex) {
			throw new IllegalStateException("Origem CORS inválida em CORS_ALLOWED_ORIGINS: " + origin, ex);
		}
		String scheme = uri.getScheme();
		if (scheme == null || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))) {
			throw new IllegalStateException("Origem CORS deve usar http ou https: " + origin);
		}
		String host = uri.getHost();
		if (host == null || host.isBlank()) {
			throw new IllegalStateException("Origem CORS deve informar host válido: " + origin);
		}
		String rawAuthority = uri.getRawAuthority();
		if (rawAuthority != null && rawAuthority.endsWith(":")) {
			throw new IllegalStateException("Origem CORS não deve possuir porta vazia: " + origin);
		}
		int port = uri.getPort();
		if (port != -1 && (port < 1 || port > 65535)) {
			throw new IllegalStateException(
					"Origem CORS possui porta fora do intervalo permitido (1-65535): " + origin);
		}
		if (uri.getRawUserInfo() != null
				|| uri.getRawQuery() != null
				|| uri.getRawFragment() != null
				|| (uri.getRawPath() != null && !uri.getRawPath().isEmpty())) {
			throw new IllegalStateException(
					"Origem CORS não deve conter caminho, barra final ou parâmetros: " + origin);
		}
		if (!allowLocalOrigins && isLocalDevelopmentHost(host)) {
			throw new IllegalStateException(
					"Origens de desenvolvimento local em CORS_ALLOWED_ORIGINS exigem o perfil 'local' ativo: "
							+ origin);
		}
	}

	private static boolean isLocalDevelopmentHost(String host) {
		String normalized = host.toLowerCase(Locale.ROOT);
		return "localhost".equals(normalized)
				|| "127.0.0.1".equals(normalized)
				|| isIpv6LoopbackLiteral(normalized);
	}

	private static boolean isIpv6LoopbackLiteral(String host) {
		String value = (host.startsWith("[") && host.endsWith("]"))
				? host.substring(1, host.length() - 1)
				: host;
		if (!value.contains(":")) {
			return false;
		}
		for (int i = 0; i < value.length(); i++) {
			char c = value.charAt(i);
			boolean hexOrColon = c == ':' || (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f');
			if (!hexOrColon) {
				return false;
			}
		}
		int doubleColonIndex = value.indexOf("::");
		if (doubleColonIndex >= 0) {
			if (value.indexOf("::", doubleColonIndex + 2) >= 0) {
				return false;
			}
			String leftPart = value.substring(0, doubleColonIndex);
			String rightPart = value.substring(doubleColonIndex + 2);
			String[] left = leftPart.isEmpty() ? new String[0] : leftPart.split(":", -1);
			String[] right = rightPart.isEmpty() ? new String[0] : rightPart.split(":", -1);
			int totalExplicit = left.length + right.length;
			if (totalExplicit >= 8) {
				return false;
			}
			for (String group : left) {
				if (!isZeroHextet(group)) {
					return false;
				}
			}
			if (right.length == 0) {
				return false;
			}
			for (int i = 0; i < right.length - 1; i++) {
				if (!isZeroHextet(right[i])) {
					return false;
				}
			}
			return isOneHextet(right[right.length - 1]);
		}

		String[] groups = value.split(":", -1);
		if (groups.length != 8) {
			return false;
		}
		for (int i = 0; i < 7; i++) {
			if (!isZeroHextet(groups[i])) {
				return false;
			}
		}
		return isOneHextet(groups[7]);
	}

	private static boolean isZeroHextet(String group) {
		Integer parsed = parseHextet(group);
		return parsed != null && parsed == 0;
	}

	private static boolean isOneHextet(String group) {
		Integer parsed = parseHextet(group);
		return parsed != null && parsed == 1;
	}

	private static Integer parseHextet(String group) {
		if (group.isEmpty() || group.length() > 4) {
			return null;
		}
		return Integer.parseInt(group, 16);
	}
}
