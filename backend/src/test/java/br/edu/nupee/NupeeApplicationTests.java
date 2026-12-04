package br.edu.nupee;

import static org.assertj.core.api.Assertions.assertThat;

import br.edu.nupee.auth.SecurityProperties;
import com.zaxxer.hikari.HikariDataSource;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class NupeeApplicationTests {

	@Autowired
	private SecurityProperties securityProperties;

	@Autowired
	private DataSource dataSource;

	@Test
	void contextLoadsWithSafeProductionDefaults() {
		assertThat(securityProperties.cookieSecure()).isTrue();
		assertThat(securityProperties.cookieSameSite()).isEqualTo("Lax");
		assertThat(securityProperties.corsAllowedOrigins()).isEmpty();

		assertThat(dataSource).isInstanceOf(HikariDataSource.class);
		HikariDataSource hikari = (HikariDataSource) dataSource;
		assertThat(hikari.getMinimumIdle()).isZero();
		assertThat(hikari.getMaximumPoolSize()).isEqualTo(5);
		assertThat(hikari.getIdleTimeout()).isEqualTo(120_000L);
		assertThat(hikari.getMaxLifetime()).isEqualTo(240_000L);
		assertThat(hikari.getConnectionTimeout()).isEqualTo(15_000L);
		assertThat(hikari.getKeepaliveTime()).isZero();
	}
}
