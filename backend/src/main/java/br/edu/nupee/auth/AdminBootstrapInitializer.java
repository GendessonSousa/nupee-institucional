package br.edu.nupee.auth;

import java.util.Locale;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.dao.DataAccessException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cria o administrador inicial via variáveis de ambiente somente quando a tabela admin_users está vazia.
 * Pressupõe inicialização de instância única durante o bootstrap.
 */
@Component
public class AdminBootstrapInitializer implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(AdminBootstrapInitializer.class);
	private static final int MIN_PASSWORD_LENGTH = 12;
	private static final Pattern SIMPLE_EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

	private final AdminUserRepository repository;
	private final PasswordEncoder passwordEncoder;
	private final SecurityProperties properties;

	public AdminBootstrapInitializer(
			AdminUserRepository repository,
			PasswordEncoder passwordEncoder,
			SecurityProperties properties) {
		this.repository = repository;
		this.passwordEncoder = passwordEncoder;
		this.properties = properties;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		seedInitialAdminIfNecessary();
	}

	void seedInitialAdminIfNecessary() {
		if (repository.count() > 0) {
			return;
		}

		String email = trimToNull(properties.adminInitialEmail());
		String password = properties.adminInitialPassword();
		boolean hasPassword = password != null && !password.isBlank();

		if (email == null && !hasPassword) {
			log.warn("Nenhum administrador cadastrado e ADMIN_INITIAL_EMAIL / ADMIN_INITIAL_PASSWORD não definidos. "
					+ "O acesso administrativo permanecerá indisponível até a configuração de um administrador inicial.");
			return;
		}

		if (email == null || !hasPassword) {
			throw new IllegalStateException(
					"Configuração incompleta de seed administrativo: defina ADMIN_INITIAL_EMAIL e ADMIN_INITIAL_PASSWORD.");
		}

		String normalizedEmail = email.toLowerCase(Locale.ROOT);
		if (!SIMPLE_EMAIL_PATTERN.matcher(normalizedEmail).matches() || normalizedEmail.length() > 255) {
			throw new IllegalStateException("ADMIN_INITIAL_EMAIL inválido para criação do administrador inicial.");
		}

		if (password.length() < MIN_PASSWORD_LENGTH) {
			throw new IllegalStateException(
					"ADMIN_INITIAL_PASSWORD deve possuir pelo menos " + MIN_PASSWORD_LENGTH + " caracteres.");
		}

		if (SecurityHttpUtils.exceedsBcryptByteLimit(password)) {
			throw new IllegalStateException(
					"ADMIN_INITIAL_PASSWORD deve possuir no máximo "
							+ SecurityHttpUtils.MAX_BCRYPT_PASSWORD_BYTES
							+ " bytes em UTF-8.");
		}

		String name = trimToNull(properties.adminInitialName());
		String adminName = name == null ? "Administrador NUPEE" : name;

		try {
			AdminUser initialAdmin = new AdminUser(
					adminName,
					normalizedEmail,
					passwordEncoder.encode(password),
					true);
			repository.saveAndFlush(initialAdmin);
			log.info("Administrador inicial criado com sucesso para o e-mail {}", normalizedEmail);
		} catch (DataAccessException ex) {
			throw new IllegalStateException("Falha ao persistir o administrador inicial durante o bootstrap.", ex);
		}
	}

	private String trimToNull(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		return value.trim();
	}
}
