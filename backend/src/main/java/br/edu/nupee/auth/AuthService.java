package br.edu.nupee.auth;

import br.edu.nupee.auth.dto.AuthUserResponse;
import br.edu.nupee.auth.dto.LoginRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Locale;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

	private final AuthenticationManager authenticationManager;
	private final SessionAuthenticationStrategy sessionAuthenticationStrategy;
	private final SecurityContextRepository securityContextRepository;
	private final AdminUserRepository adminUserRepository;

	public AuthService(
			AuthenticationManager authenticationManager,
			SessionAuthenticationStrategy sessionAuthenticationStrategy,
			SecurityContextRepository securityContextRepository,
			AdminUserRepository adminUserRepository) {
		this.authenticationManager = authenticationManager;
		this.sessionAuthenticationStrategy = sessionAuthenticationStrategy;
		this.securityContextRepository = securityContextRepository;
		this.adminUserRepository = adminUserRepository;
	}

	public AuthUserResponse login(
			LoginRequest request,
			HttpServletRequest httpRequest,
			HttpServletResponse httpResponse) {
		if (SecurityHttpUtils.exceedsBcryptByteLimit(request.password())) {
			throw new BadCredentialsException("Credenciais inválidas.");
		}

		String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
		Authentication authentication = authenticationManager.authenticate(
				UsernamePasswordAuthenticationToken.unauthenticated(normalizedEmail, request.password()));

		// Garante sessão, aplica proteção contra session fixation + rotação CSRF antes de publicar e persistir o contexto.
		httpRequest.getSession(true);
		sessionAuthenticationStrategy.onAuthentication(authentication, httpRequest, httpResponse);

		SecurityContext context = SecurityContextHolder.createEmptyContext();
		context.setAuthentication(authentication);
		SecurityContextHolder.setContext(context);
		securityContextRepository.saveContext(context, httpRequest, httpResponse);

		CsrfToken refreshedToken = (CsrfToken) httpRequest.getAttribute(CsrfToken.class.getName());
		if (refreshedToken != null) {
			refreshedToken.getToken();
		}

		return toResponse(authentication);
	}

	public AuthUserResponse currentUser(Authentication authentication) {
		if (authentication == null || !authentication.isAuthenticated()) {
			throw new BadCredentialsException("Autenticação necessária.");
		}
		return toResponse(authentication);
	}

	private AuthUserResponse toResponse(Authentication authentication) {
		if (authentication.getPrincipal() instanceof AdminUserPrincipal principal) {
			return new AuthUserResponse(
					String.valueOf(principal.getId()),
					principal.getName(),
					principal.getEmail());
		}

		AdminUser adminUser = adminUserRepository.findByEmailIgnoreCase(authentication.getName())
				.orElseThrow(() -> new BadCredentialsException("Credenciais inválidas."));
		return new AuthUserResponse(
				String.valueOf(adminUser.getId()),
				adminUser.getName(),
				adminUser.getEmail());
	}
}
