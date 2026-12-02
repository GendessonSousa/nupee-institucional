package br.edu.nupee.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AdminBootstrapInitializerTest {

	@Mock
	private AdminUserRepository repository;

	private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

	@Test
	void shouldSeedInitialAdminWithBcryptHashAndLowercaseEmailWhenTableIsEmpty() {
		when(repository.count()).thenReturn(0L);
		when(repository.saveAndFlush(any(AdminUser.class))).thenAnswer(inv -> inv.getArgument(0));

		SecurityProperties properties = new SecurityProperties(
				List.of("https://app.nupee.edu.br"),
				true,
				"lax",
				"  Admin@Nupee.Edu.Br ",
				"senhalongaadmin",
				" Coordenação NUPEE ");

		AdminBootstrapInitializer initializer = new AdminBootstrapInitializer(repository, passwordEncoder, properties);
		initializer.seedInitialAdminIfNecessary();

		ArgumentCaptor<AdminUser> captor = ArgumentCaptor.forClass(AdminUser.class);
		verify(repository).saveAndFlush(captor.capture());

		AdminUser saved = captor.getValue();
		assertThat(saved.getName()).isEqualTo("Coordenação NUPEE");
		assertThat(saved.getEmail()).isEqualTo("admin@nupee.edu.br");
		assertThat(saved.isActive()).isTrue();
		assertThat(saved.getPasswordHash()).isNotEqualTo("senhalongaadmin");
		assertThat(passwordEncoder.matches("senhalongaadmin", saved.getPasswordHash())).isTrue();
	}

	@Test
	void shouldAcceptSimpleTwelveCharAndExactSeventyTwoBytePasswordWithoutArtificialComplexityRules() {
		when(repository.count()).thenReturn(0L);
		when(repository.saveAndFlush(any(AdminUser.class))).thenAnswer(inv -> inv.getArgument(0));

		SecurityProperties minProperties = new SecurityProperties(
				List.of(),
				true,
				"lax",
				"admin@nupee.edu.br",
				"abcdefghijkl",
				null);

		new AdminBootstrapInitializer(repository, passwordEncoder, minProperties).seedInitialAdminIfNecessary();

		String exactly72Bytes = "a".repeat(72);
		SecurityProperties maxProperties = new SecurityProperties(
				List.of(),
				true,
				"lax",
				"admin72@nupee.edu.br",
				exactly72Bytes,
				null);

		new AdminBootstrapInitializer(repository, passwordEncoder, maxProperties).seedInitialAdminIfNecessary();

		ArgumentCaptor<AdminUser> captor = ArgumentCaptor.forClass(AdminUser.class);
		verify(repository, times(2)).saveAndFlush(captor.capture());

		List<AdminUser> savedUsers = captor.getAllValues();
		assertThat(savedUsers.get(0).getName()).isEqualTo("Administrador NUPEE");
		assertThat(passwordEncoder.matches("abcdefghijkl", savedUsers.get(0).getPasswordHash())).isTrue();
		assertThat(passwordEncoder.matches(exactly72Bytes, savedUsers.get(1).getPasswordHash())).isTrue();
	}

	@Test
	void shouldSkipSeedingWhenAdminUsersAlreadyExist() {
		when(repository.count()).thenReturn(1L);

		SecurityProperties properties = new SecurityProperties(
				List.of(),
				true,
				"lax",
				"admin@nupee.edu.br",
				"outrasenhalonga",
				"Outro Nome");

		AdminBootstrapInitializer initializer = new AdminBootstrapInitializer(repository, passwordEncoder, properties);
		initializer.seedInitialAdminIfNecessary();

		verify(repository, never()).saveAndFlush(any());
	}

	@Test
	void shouldSkipWithoutThrowingWhenBothCredentialsAreAbsent() {
		when(repository.count()).thenReturn(0L);

		SecurityProperties properties = new SecurityProperties(
				List.of(),
				true,
				"lax",
				null,
				"   ",
				null);

		AdminBootstrapInitializer initializer = new AdminBootstrapInitializer(repository, passwordEncoder, properties);
		initializer.seedInitialAdminIfNecessary();

		verify(repository, never()).saveAndFlush(any());
	}

	@Test
	void shouldFailFastWhenEmailWithoutPasswordOrPasswordBelowMinimumOrEmailInvalid() {
		when(repository.count()).thenReturn(0L);

		AdminBootstrapInitializer emailWithoutPassword = new AdminBootstrapInitializer(
				repository,
				passwordEncoder,
				new SecurityProperties(List.of(), true, "lax", "admin@nupee.edu.br", null, null));
		assertThatThrownBy(emailWithoutPassword::seedInitialAdminIfNecessary)
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("ADMIN_INITIAL_EMAIL");

		AdminBootstrapInitializer shortPassword = new AdminBootstrapInitializer(
				repository,
				passwordEncoder,
				new SecurityProperties(List.of(), true, "lax", "admin@nupee.edu.br", "curta123456", null));
		assertThatThrownBy(shortPassword::seedInitialAdminIfNecessary)
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("12");

		AdminBootstrapInitializer invalidEmail = new AdminBootstrapInitializer(
				repository,
				passwordEncoder,
				new SecurityProperties(List.of(), true, "lax", "email-invalido", "senhavalida12", null));
		assertThatThrownBy(invalidEmail::seedInitialAdminIfNecessary)
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("ADMIN_INITIAL_EMAIL");

		verify(repository, never()).saveAndFlush(any());
	}

	@Test
	void shouldRejectPasswordsExceedingSeventyTwoUtf8BytesIncludingMultibyteCharacters() {
		when(repository.count()).thenReturn(0L);

		String seventyThreeAsciiBytes = "a".repeat(73);
		AdminBootstrapInitializer over72Ascii = new AdminBootstrapInitializer(
				repository,
				passwordEncoder,
				new SecurityProperties(List.of(), true, "lax", "admin@nupee.edu.br", seventyThreeAsciiBytes, null));
		assertThatThrownBy(over72Ascii::seedInitialAdminIfNecessary)
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("72 bytes");

		// 37 caracteres 'á' ocupam 74 bytes em UTF-8, apesar de terem menos de 72 caracteres
		String multibyteTwoBytes = "á".repeat(37);
		AdminBootstrapInitializer over72TwoByteChars = new AdminBootstrapInitializer(
				repository,
				passwordEncoder,
				new SecurityProperties(List.of(), true, "lax", "admin@nupee.edu.br", multibyteTwoBytes, null));
		assertThatThrownBy(over72TwoByteChars::seedInitialAdminIfNecessary)
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("72 bytes");

		// 19 emojis ocupam 76 bytes em UTF-8
		String multibyteFourBytes = "😀".repeat(19);
		AdminBootstrapInitializer over72FourByteChars = new AdminBootstrapInitializer(
				repository,
				passwordEncoder,
				new SecurityProperties(List.of(), true, "lax", "admin@nupee.edu.br", multibyteFourBytes, null));
		assertThatThrownBy(over72FourByteChars::seedInitialAdminIfNecessary)
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("72 bytes");

		verify(repository, never()).saveAndFlush(any());
	}

	@Test
	void shouldPropagatePersistenceFailureWithoutRequeryingAbortedTransaction() {
		when(repository.count()).thenReturn(0L);
		when(repository.saveAndFlush(any(AdminUser.class)))
				.thenThrow(new DataIntegrityViolationException("duplicate key"));

		AdminBootstrapInitializer initializer = new AdminBootstrapInitializer(
				repository,
				passwordEncoder,
				new SecurityProperties(List.of(), true, "lax", "admin@nupee.edu.br", "senhavalida12", null));

		assertThatThrownBy(initializer::seedInitialAdminIfNecessary)
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("persistir")
				.hasCauseInstanceOf(DataIntegrityViolationException.class);

		verify(repository, times(1)).count();
	}
}
