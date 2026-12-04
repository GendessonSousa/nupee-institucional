package br.edu.nupee.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import software.amazon.awssdk.services.s3.S3Client;

class PhotoStorageConfigurationTest {

	private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
			.withUserConfiguration(TestStorageConfig.class)
			.withPropertyValues(
					"nupee.storage.photos.max-file-size-bytes=5242880",
					"nupee.storage.photos.max-source-width=6000",
					"nupee.storage.photos.max-source-height=6000",
					"nupee.storage.photos.max-source-pixels=25000000",
					"nupee.storage.photos.max-output-dimension=512",
					"nupee.storage.photos.jpeg-quality=0.85");

	@Test
	void shouldSelectLocalProviderByDefaultWithoutRequiringR2Variables() {
		contextRunner
				.withPropertyValues("nupee.storage.photos.team-dir=../uploads/team")
				.run(context -> {
					assertThat(context).hasNotFailed();
					assertThat(context).hasSingleBean(PhotoStorageService.class);
					assertThat(context).hasSingleBean(LocalPhotoStorageService.class);
					assertThat(context).doesNotHaveBean(R2PhotoStorageService.class);
					assertThat(context).doesNotHaveBean(S3Client.class);
				});
	}

	@Test
	void shouldSelectLocalProviderExplicitlyWithoutRequiringR2Variables() {
		contextRunner
				.withPropertyValues(
						"nupee.storage.photos.provider=local",
						"nupee.storage.photos.team-dir=build-temp/team")
				.run(context -> {
					assertThat(context).hasNotFailed();
					assertThat(context).hasSingleBean(PhotoStorageService.class);
					assertThat(context).hasSingleBean(LocalPhotoStorageService.class);
					assertThat(context).doesNotHaveBean(R2PhotoStorageService.class);
					assertThat(context).doesNotHaveBean(S3Client.class);
				});
	}

	@Test
	void shouldFailWhenLocalProviderHasBlankTeamDir() {
		contextRunner
				.withPropertyValues(
						"nupee.storage.photos.provider=local",
						"nupee.storage.photos.team-dir=   ")
				.run(context -> assertThat(context).hasFailed());
	}

	@Test
	void shouldSelectR2ProviderAndRejectLocalBeanWhenConfiguredCorrectly() {
		contextRunner
				.withPropertyValues(
						"nupee.storage.photos.provider=r2",
						"nupee.storage.photos.r2.endpoint=https://example-account.r2.cloudflarestorage.com",
						"nupee.storage.photos.r2.bucket=nupee-media-prod",
						"nupee.storage.photos.r2.access-key-id=r2-access-key",
						"nupee.storage.photos.r2.secret-access-key=r2-secret-key",
						"nupee.storage.photos.r2.region=auto")
				.run(context -> {
					assertThat(context).hasNotFailed();
					assertThat(context).hasSingleBean(PhotoStorageService.class);
					assertThat(context).hasSingleBean(R2PhotoStorageService.class);
					assertThat(context).hasSingleBean(S3Client.class);
					assertThat(context).doesNotHaveBean(LocalPhotoStorageService.class);
				});
	}

	@Test
	void shouldFailStartupWhenR2ConfigurationIsMissingOrInvalid() {
		contextRunner
				.withPropertyValues("nupee.storage.photos.provider=r2")
				.run(context -> assertThat(context).hasFailed());

		contextRunner
				.withPropertyValues(
						"nupee.storage.photos.provider=r2",
						"nupee.storage.photos.r2.endpoint=ftp://invalid-endpoint",
						"nupee.storage.photos.r2.bucket=nupee-media-prod",
						"nupee.storage.photos.r2.access-key-id=key",
						"nupee.storage.photos.r2.secret-access-key=secret")
				.run(context -> assertThat(context).hasFailed());

		assertThatThrownBy(() -> new R2StorageProperties(
				"https://user:pass@example.r2.cloudflarestorage.com",
				"bucket",
				"key",
				"secret",
				"team/",
				"auto").validated())
				.isInstanceOf(IllegalStateException.class);

		assertThatThrownBy(() -> new R2StorageProperties(
				"https://example.r2.cloudflarestorage.com",
				"Invalid_Bucket/Name",
				"key",
				"secret",
				"team/",
				"auto").validated())
				.isInstanceOf(IllegalStateException.class);

		assertThatThrownBy(() -> new R2StorageProperties(
				"https://example.r2.cloudflarestorage.com",
				"nupee-bucket",
				"key",
				"secret",
				"../escape",
				"auto").validated())
				.isInstanceOf(IllegalStateException.class);
	}

	@Test
	void shouldFailStartupWhenProviderValueIsUnknown() {
		contextRunner
				.withPropertyValues("nupee.storage.photos.provider=desconhecido")
				.run(context -> assertThat(context).hasFailed());
	}

	@Configuration(proxyBeanMethods = false)
	@EnableConfigurationProperties({ PhotoStorageProperties.class, R2StorageProperties.class })
	@Import({
		PhotoStorageConfiguration.class,
		ImageProcessingService.class,
		LocalPhotoStorageService.class,
		R2PhotoStorageService.class
	})
	static class TestStorageConfig {
	}
}
