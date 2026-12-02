package br.edu.nupee.auth;

import java.util.Locale;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminUserDetailsService implements UserDetailsService {

	private final AdminUserRepository repository;

	public AdminUserDetailsService(AdminUserRepository repository) {
		this.repository = repository;
	}

	@Override
	@Transactional(readOnly = true)
	public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
		if (username == null || username.isBlank()) {
			throw new UsernameNotFoundException("Credenciais inválidas.");
		}
		String normalizedEmail = username.trim().toLowerCase(Locale.ROOT);
		AdminUser adminUser = repository.findByEmailIgnoreCase(normalizedEmail)
				.orElseThrow(() -> new UsernameNotFoundException("Credenciais inválidas."));
		return AdminUserPrincipal.from(adminUser);
	}
}
