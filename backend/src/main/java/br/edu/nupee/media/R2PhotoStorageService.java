package br.edu.nupee.media;

import br.edu.nupee.common.exception.BusinessValidationException;
import br.edu.nupee.common.exception.ResourceNotFoundException;
import br.edu.nupee.media.R2StorageProperties.ValidatedR2Settings;
import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;

/**
 * Implementação de armazenamento de fotos da equipe sobre Cloudflare R2 via API S3 compatível.
 * Armazena exclusivamente objetos UUID com extensão canônica .jpg após sanitização.
 */
@Service
@ConditionalOnProperty(prefix = "nupee.storage.photos", name = "provider", havingValue = "r2")
public class R2PhotoStorageService implements PhotoStorageService {

	private static final Pattern SAFE_UUID_JPEG_PATTERN = Pattern.compile(
			"^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.jpg$");

	private final S3Client s3Client;
	private final ValidatedR2Settings settings;
	private final ImageProcessingService imageProcessingService;
	private final long maxFileSizeBytes;

	public R2PhotoStorageService(
			S3Client s3Client,
			R2StorageProperties r2Properties,
			PhotoStorageProperties storageProperties,
			ImageProcessingService imageProcessingService) {
		this.s3Client = s3Client;
		this.settings = r2Properties.validated();
		this.imageProcessingService = imageProcessingService;
		this.maxFileSizeBytes = storageProperties.maxFileSizeBytes();
	}

	@Override
	public String storeTeamPhoto(byte[] content) {
		byte[] canonicalJpeg = imageProcessingService.processToCanonicalJpeg(content);
		String filename = UUID.randomUUID() + ".jpg";
		validateFilenameFormat(filename);

		PutObjectRequest request = PutObjectRequest.builder()
				.bucket(settings.bucket())
				.key(objectKey(filename))
				.contentType(MediaType.IMAGE_JPEG_VALUE)
				.contentLength((long) canonicalJpeg.length)
				.build();

		try {
			s3Client.putObject(request, RequestBody.fromBytes(canonicalJpeg));
			return filename;
		} catch (SdkException ex) {
			throw new IllegalStateException("Falha ao armazenar foto no Cloudflare R2.", ex);
		}
	}

	@Override
	public StoredPhoto loadTeamPhoto(String filename) {
		validateFilenameFormat(filename);

		GetObjectRequest request = GetObjectRequest.builder()
				.bucket(settings.bucket())
				.key(objectKey(filename))
				.build();

		try (ResponseInputStream<GetObjectResponse> responseStream = s3Client.getObject(request)) {
			Long declaredLength = responseStream.response() != null
					? responseStream.response().contentLength()
					: null;
			if (declaredLength != null && declaredLength > maxFileSizeBytes) {
				throw new IllegalStateException("Foto armazenada no R2 excede o tamanho máximo permitido.");
			}

			int maxReadLimit = maxFileSizeBytes >= Integer.MAX_VALUE
					? Integer.MAX_VALUE
					: (int) maxFileSizeBytes + 1;
			byte[] bytes = responseStream.readNBytes(maxReadLimit);
			if (bytes.length > maxFileSizeBytes) {
				throw new IllegalStateException("Foto armazenada no R2 excede o tamanho máximo permitido.");
			}
			return new StoredPhoto(new ByteArrayResource(bytes), MediaType.IMAGE_JPEG, bytes.length, filename);
		} catch (NoSuchKeyException ex) {
			throw new ResourceNotFoundException("Foto não encontrada.");
		} catch (S3Exception ex) {
			if (ex.statusCode() == 404) {
				throw new ResourceNotFoundException("Foto não encontrada.");
			}
			throw new IllegalStateException("Falha ao ler foto no Cloudflare R2.", ex);
		} catch (SdkException | IOException ex) {
			throw new IllegalStateException("Falha ao ler foto no Cloudflare R2.", ex);
		}
	}

	@Override
	public void deleteTeamPhoto(String filename) {
		if (filename == null || filename.isBlank()) {
			return;
		}
		validateFilenameFormat(filename);

		DeleteObjectRequest request = DeleteObjectRequest.builder()
				.bucket(settings.bucket())
				.key(objectKey(filename))
				.build();

		try {
			s3Client.deleteObject(request);
		} catch (NoSuchKeyException ex) {
			// Remoção idempotente caso o objeto já tenha sido excluído no R2.
		} catch (S3Exception ex) {
			if (ex.statusCode() == 404) {
				return;
			}
			throw new IllegalStateException("Falha ao remover foto no Cloudflare R2.", ex);
		} catch (SdkException ex) {
			throw new IllegalStateException("Falha ao remover foto no Cloudflare R2.", ex);
		}
	}

	private void validateFilenameFormat(String filename) {
		if (filename == null || !SAFE_UUID_JPEG_PATTERN.matcher(filename).matches()) {
			throw new BusinessValidationException("Nome de arquivo de foto inválido.");
		}
	}

	private String objectKey(String filename) {
		return settings.keyPrefix() + filename;
	}
}
