package br.edu.nupee.auth;

import java.util.Collection;
import java.util.List;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

public class AdminUserPrincipal implements UserDetails {

	private static final List<GrantedAuthority> ADMIN_AUTHORITIES =
			List.of(new SimpleGrantedAuthority("ROLE_ADMIN"));

	private final Long id;
	private final String name;
	private final String email;
	private final String passwordHash;
	private final boolean active;

	public AdminUserPrincipal(Long id, String name, String email, String passwordHash, boolean active) {
		this.id = id;
		this.name = name;
		this.email = email;
		this.passwordHash = passwordHash;
		this.active = active;
	}

	public static AdminUserPrincipal from(AdminUser user) {
		return new AdminUserPrincipal(
				user.getId(),
				user.getName(),
				user.getEmail(),
				user.getPasswordHash(),
				user.isActive());
	}

	public Long getId() {
		return id;
	}

	public String getName() {
		return name;
	}

	public String getEmail() {
		return email;
	}

	@Override
	public Collection<? extends GrantedAuthority> getAuthorities() {
		return ADMIN_AUTHORITIES;
	}

	@Override
	public String getPassword() {
		return passwordHash;
	}

	@Override
	public String getUsername() {
		return email;
	}

	@Override
	public boolean isAccountNonExpired() {
		return true;
	}

	@Override
	public boolean isAccountNonLocked() {
		return true;
	}

	@Override
	public boolean isCredentialsNonExpired() {
		return true;
	}

	@Override
	public boolean isEnabled() {
		return active;
	}
}
