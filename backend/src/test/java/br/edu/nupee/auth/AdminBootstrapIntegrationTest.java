package br.edu.nupee.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.edu.nupee.TestcontainersConfiguration;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(properties = {
		"nupee.security.admin-initial-email=Seed.Admin@nupee.edu.br",
		"nupee.security.admin-initial-password=senhaseedvalida",
		"nupee.security.admin-initial-name=Admin Inicial Seed"
})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AdminBootstrapIntegrationTest {

	@Autowired
	private AdminUserRepository adminUserRepository;

	@Autowired
	private AdminBootstrapInitializer initializer;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private MockMvc mockMvc;

	@Test
	void shouldSeedInitialAdminOnStartupIdempotentlyAndAllowRealLogin() throws Exception {
		assertThat(adminUserRepository.count()).isEqualTo(1L);

		AdminUser seeded = adminUserRepository.findByEmailIgnoreCase("seed.admin@nupee.edu.br")
				.orElseThrow();
		assertThat(seeded.getName()).isEqualTo("Admin Inicial Seed");
		assertThat(seeded.isActive()).isTrue();
		assertThat(seeded.getPasswordHash()).isNotEqualTo("senhaseedvalida");
		assertThat(passwordEncoder.matches("senhaseedvalida", seeded.getPasswordHash())).isTrue();

		// Execução repetida deve ser idempotente sem duplicar registros ou sobrescrever hash
		String originalHash = seeded.getPasswordHash();
		initializer.seedInitialAdminIfNecessary();
		assertThat(adminUserRepository.count()).isEqualTo(1L);
		assertThat(adminUserRepository.findById(seeded.getId()).orElseThrow().getPasswordHash())
				.isEqualTo(originalHash);

		MvcResult csrfResult = mockMvc.perform(get("/api/auth/csrf"))
				.andExpect(status().isNoContent())
				.andReturn();
		String xsrfCookie = csrfResult.getResponse().getHeaders(HttpHeaders.SET_COOKIE).stream()
				.filter(header -> header.startsWith("XSRF-TOKEN="))
				.reduce((first, second) -> second)
				.orElseThrow();
		int end = xsrfCookie.indexOf(';');
		String xsrfToken = end >= 0
				? xsrfCookie.substring("XSRF-TOKEN=".length(), end)
				: xsrfCookie.substring("XSRF-TOKEN=".length());

		mockMvc.perform(post("/api/auth/login")
						.cookie(new Cookie("XSRF-TOKEN", xsrfToken))
						.header("X-XSRF-TOKEN", xsrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email": "seed.admin@nupee.edu.br", "password": "senhaseedvalida"}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Admin Inicial Seed"))
				.andExpect(jsonPath("$.email").value("seed.admin@nupee.edu.br"));
	}
}
