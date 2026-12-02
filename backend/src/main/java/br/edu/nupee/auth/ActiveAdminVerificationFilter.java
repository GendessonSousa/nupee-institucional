package br.edu.nupee.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Garante que administradores desativados (active = false) ou removidos percam acesso
 * imediatamente mesmo quando já possuírem sessão HTTP previamente autenticada.
 */
public class ActiveAdminVerificationFilter extends OncePerRequestFilter {

	private final AdminUserRepository repository;
	private final ApiAuthenticationEntryPoint authenticationEntryPoint;
	private final CsrfTokenRepository csrfTokenRepository;
	private final SecurityProperties securityProperties;

	public ActiveAdminVerificationFilter(
			AdminUserRepository repository,
			ApiAuthenticationEntryPoint authenticationEntryPoint,
			CsrfTokenRepository csrfTokenRepository,
			SecurityProperties securityProperties) {
		this.repository = repository;
		this.authenticationEntryPoint = authenticationEntryPoint;
		this.csrfTokenRepository = csrfTokenRepository;
		this.securityProperties = securityProperties;
	}

	@Override
	protected void doFilterInternal(
			HttpServletRequest request,
			HttpServletResponse response,
			FilterChain filterChain) throws ServletException, IOException {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication == null
				|| !authentication.isAuthenticated()
				|| authentication instanceof AnonymousAuthenticationToken) {
			filterChain.doFilter(request, response);
			return;
		}

		if (!isAdminStillActive(authentication)) {
			new SecurityContextLogoutHandler().logout(request, response, authentication);
			SecurityHttpUtils.addClearedSessionCookie(response, securityProperties);
			csrfTokenRepository.saveToken(null, request, response);
			authenticationEntryPoint.commence(
					request,
					response,
					new DisabledException("Conta administrativa inativa."));
			return;
		}

		filterChain.doFilter(request, response);
	}

	private boolean isAdminStillActive(Authentication authentication) {
		Object principal = authentication.getPrincipal();
		if (principal instanceof AdminUserPrincipal adminPrincipal) {
			return repository.findById(adminPrincipal.getId())
					.map(AdminUser::isActive)
					.orElse(false);
		}
		String email = authentication.getName();
		if (email == null || email.isBlank()) {
			return false;
		}
		return repository.findByEmailIgnoreCase(email)
				.map(AdminUser::isActive)
				.orElse(false);
	}
}
