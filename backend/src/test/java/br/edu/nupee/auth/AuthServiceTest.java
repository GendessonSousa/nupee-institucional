package br.edu.nupee.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.edu.nupee.auth.dto.AuthUserResponse;
import br.edu.nupee.auth.dto.LoginRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.session.SessionAuthenticationException;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

	@Mock
	private AuthenticationManager authenticationManager;

	@Mock
	private SessionAuthenticationStrategy sessionAuthenticationStrategy;

	@Mock
	private SecurityContextRepository securityContextRepository;

	@Mock
	private AdminUserRepository adminUserRepository;

	@AfterEach
	void clearSecurityContext() {
		SecurityContextHolder.clearContext();
	}

	@Test
	void shouldAuthenticateApplySessionStrategyBeforeSettingAndPersistingContextAndRefreshCsrfToken() {
		AdminUserPrincipal principal = new AdminUserPrincipal(
				42L,
				"Admin NUPEE",
				"admin@nupee.edu.br",
				"$2a$10$hashed",
				true);
		Authentication authenticated = UsernamePasswordAuthenticationToken.authenticated(
				principal,
				null,
				principal.getAuthorities());

		when(authenticationManager.authenticate(any())).thenReturn(authenticated);

		MockHttpServletRequest request = new MockHttpServletRequest();
		MockHttpServletResponse response = new MockHttpServletResponse();
		CsrfToken csrfToken = mock(CsrfToken.class);
		when(csrfToken.getToken()).thenReturn("rotated-token");
		request.setAttribute(CsrfToken.class.getName(), csrfToken);

		AuthService service = new AuthService(
				authenticationManager,
				sessionAuthenticationStrategy,
				securityContextRepository,
				adminUserRepository);

		AuthUserResponse result = service.login(
				new LoginRequest("  ADMIN@Nupee.Edu.Br ", "senhacorreta12"),
				request,
				response);

		assertThat(result).isEqualTo(new AuthUserResponse("42", "Admin NUPEE", "admin@nupee.edu.br"));
		assertThat(request.getSession(false)).isNotNull();

		ArgumentCaptor<Authentication> authCaptor = ArgumentCaptor.forClass(Authentication.class);
		InOrder orderedCalls = inOrder(authenticationManager, sessionAuthenticationStrategy, securityContextRepository);
		orderedCalls.verify(authenticationManager).authenticate(authCaptor.capture());
		assertThat(authCaptor.getValue().getName()).isEqualTo("admin@nupee.edu.br");
		orderedCalls.verify(sessionAuthenticationStrategy).onAuthentication(authenticated, request, response);

		ArgumentCaptor<SecurityContext> contextCaptor = ArgumentCaptor.forClass(SecurityContext.class);
		orderedCalls.verify(securityContextRepository).saveContext(contextCaptor.capture(), any(), any());
		assertThat(contextCaptor.getValue().getAuthentication()).isSameAs(authenticated);
		verify(csrfToken).getToken();
	}

	@Test
	void shouldNotPublishOrPersistContextWhenSessionStrategyThrows() {
		AdminUserPrincipal principal = new AdminUserPrincipal(
				42L,
				"Admin NUPEE",
				"admin@nupee.edu.br",
				"$2a$10$hashed",
				true);
		Authentication authenticated = UsernamePasswordAuthenticationToken.authenticated(
				principal,
				null,
				principal.getAuthorities());

		when(authenticationManager.authenticate(any())).thenReturn(authenticated);
		doThrow(new SessionAuthenticationException("session rejected"))
				.when(sessionAuthenticationStrategy)
				.onAuthentication(any(), any(), any());

		AuthService service = new AuthService(
				authenticationManager,
				sessionAuthenticationStrategy,
				securityContextRepository,
				adminUserRepository);

		assertThatThrownBy(() -> service.login(
				new LoginRequest("admin@nupee.edu.br", "senhacorreta12"),
				new MockHttpServletRequest(),
				new MockHttpServletResponse()))
				.isInstanceOf(SessionAuthenticationException.class);

		assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
		verify(securityContextRepository, never()).saveContext(any(), any(), any());
	}

	@Test
	void shouldRejectPasswordsExceedingSeventyTwoUtf8BytesBeforeInvokingAuthenticationManager() {
		AuthService service = new AuthService(
				authenticationManager,
				sessionAuthenticationStrategy,
				securityContextRepository,
				adminUserRepository);

		assertThatThrownBy(() -> service.login(
				new LoginRequest("admin@nupee.edu.br", "a".repeat(73)),
				new MockHttpServletRequest(),
				new MockHttpServletResponse()))
				.isInstanceOf(BadCredentialsException.class);

		assertThatThrownBy(() -> service.login(
				new LoginRequest("admin@nupee.edu.br", "á".repeat(37)),
				new MockHttpServletRequest(),
				new MockHttpServletResponse()))
				.isInstanceOf(BadCredentialsException.class);

		assertThatThrownBy(() -> service.login(
				new LoginRequest("admin@nupee.edu.br", "€".repeat(25)),
				new MockHttpServletRequest(),
				new MockHttpServletResponse()))
				.isInstanceOf(BadCredentialsException.class);

		verify(authenticationManager, never()).authenticate(any());
		verify(sessionAuthenticationStrategy, never()).onAuthentication(any(), any(), any());
		verify(securityContextRepository, never()).saveContext(any(), any(), any());
	}

	@Test
	void shouldAcceptExactSeventyTwoBytePasswordAndNotPersistOnAuthFailure() {
		when(authenticationManager.authenticate(any()))
				.thenThrow(new BadCredentialsException("Bad credentials"));

		AuthService service = new AuthService(
				authenticationManager,
				sessionAuthenticationStrategy,
				securityContextRepository,
				adminUserRepository);

		assertThatThrownBy(() -> service.login(
				new LoginRequest("admin@nupee.edu.br", "a".repeat(72)),
				new MockHttpServletRequest(),
				new MockHttpServletResponse()))
				.isInstanceOf(BadCredentialsException.class);

		verify(authenticationManager).authenticate(any());
		verify(sessionAuthenticationStrategy, never()).onAuthentication(any(), any(), any());
		verify(securityContextRepository, never()).saveContext(any(), any(), any());
		assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
	}

	@Test
	void shouldReturnCurrentUserForAuthenticatedPrincipalAndRejectUnauthenticated() {
		AuthService service = new AuthService(
				authenticationManager,
				sessionAuthenticationStrategy,
				securityContextRepository,
				adminUserRepository);

		AdminUserPrincipal principal = new AdminUserPrincipal(
				7L,
				"Coordenadora",
				"coord@nupee.edu.br",
				"$2a$10$hash",
				true);
		Authentication auth = UsernamePasswordAuthenticationToken.authenticated(
				principal,
				null,
				principal.getAuthorities());

		assertThat(service.currentUser(auth))
				.isEqualTo(new AuthUserResponse("7", "Coordenadora", "coord@nupee.edu.br"));

		assertThatThrownBy(() -> service.currentUser(null))
				.isInstanceOf(BadCredentialsException.class);
	}
}
