package br.edu.nupee.media;

import br.edu.nupee.media.R2StorageProperties.ValidatedR2Settings;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;

/**
 * Configura o cliente S3 compatível com Cloudflare R2 quando o provider 'r2' está ativo
 * e falha explicitamente caso um provider desconhecido seja configurado.
 */
@Configuration(proxyBeanMethods = false)
class PhotoStorageConfiguration {

	PhotoStorageConfiguration(@Value("${nupee.storage.photos.provider:local}") String provider) {
		if (!"local".equals(provider) && !"r2".equals(provider)) {
			throw new IllegalStateException(
					"Provider de armazenamento inválido em nupee.storage.photos.provider: '"
							+ provider
							+ "'. Valores permitidos: 'local' ou 'r2'.");
		}
	}

	@Configuration(proxyBeanMethods = false)
	@ConditionalOnProperty(prefix = "nupee.storage.photos", name = "provider", havingValue = "r2")
	static class R2ClientConfiguration {

		@Bean(destroyMethod = "close")
		@ConditionalOnMissingBean
		S3Client r2S3Client(R2StorageProperties properties) {
			ValidatedR2Settings settings = properties.validated();
			return S3Client.builder()
					.endpointOverride(settings.endpointUri())
					.region(Region.of(settings.region()))
					.credentialsProvider(StaticCredentialsProvider.create(
							AwsBasicCredentials.create(settings.accessKeyId(), settings.secretAccessKey())))
					.requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
					.responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
					.serviceConfiguration(S3Configuration.builder()
							.pathStyleAccessEnabled(true)
							.chunkedEncodingEnabled(false)
							.build())
					.httpClientBuilder(UrlConnectionHttpClient.builder()
							.connectionTimeout(Duration.ofSeconds(10))
							.socketTimeout(Duration.ofSeconds(30)))
					.build();
		}
	}
}
