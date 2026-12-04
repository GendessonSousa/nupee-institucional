package br.edu.nupee.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.edu.nupee.common.exception.BusinessValidationException;
import br.edu.nupee.common.exception.ResourceNotFoundException;
import br.edu.nupee.media.PhotoStorageService.StoredPhoto;
import java.awt.Color;
import java.io.ByteArrayInputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import software.amazon.awssdk.awscore.exception.AwsServiceException;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.AbortableInputStream;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectResponse;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;

class R2PhotoStorageServiceTest {

	private S3Client s3Client;
	private R2PhotoStorageService storageService;

	@BeforeEach
	void setUp() {
		s3Client = mock(S3Client.class);
		PhotoStorageProperties storageProperties = new PhotoStorageProperties(
				"",
				5_242_880L,
				6000,
				6000,
				25_000_000L,
				512,
				0.85f);
		R2StorageProperties r2Properties = new R2StorageProperties(
				"https://example-account.r2.cloudflarestorage.com",
				"nupee-bucket",
				"test-access-key",
				"test-secret-key",
				"team",
				null);
		storageService = new R2PhotoStorageService(
				s3Client,
				r2Properties,
				storageProperties,
				new ImageProcessingService(storageProperties));
	}

	@Test
	void shouldStoreLoadAndDeletePhotoWithUuidJpgKeyPrefix() throws Exception {
		byte[] pngBytes = TestImageFixtures.createSolidPng(180, 180, new Color(10, 120, 220, 180), true);
		when(s3Client.putObject(any(PutObjectRequest.class), any(RequestBody.class)))
				.thenReturn(PutObjectResponse.builder().build());

		String storedFilename = storageService.storeTeamPhoto(pngBytes);

		assertThat(storedFilename).matches(
				"^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.jpg$");

		ArgumentCaptor<PutObjectRequest> putCaptor = ArgumentCaptor.forClass(PutObjectRequest.class);
		ArgumentCaptor<RequestBody> bodyCaptor = ArgumentCaptor.forClass(RequestBody.class);
		verify(s3Client).putObject(putCaptor.capture(), bodyCaptor.capture());
		assertThat(putCaptor.getValue().bucket()).isEqualTo("nupee-bucket");
		assertThat(putCaptor.getValue().key()).isEqualTo("team/" + storedFilename);
		assertThat(putCaptor.getValue().contentType()).isEqualTo(MediaType.IMAGE_JPEG_VALUE);

		byte[] uploadedJpeg = bodyCaptor.getValue().contentStreamProvider().newStream().readAllBytes();
		assertThat(uploadedJpeg[0] & 0xFF).isEqualTo(0xFF);
		assertThat(uploadedJpeg[1] & 0xFF).isEqualTo(0xD8);
		assertThat(putCaptor.getValue().contentLength()).isEqualTo((long) uploadedJpeg.length);

		ResponseInputStream<GetObjectResponse> getStream = new ResponseInputStream<>(
				GetObjectResponse.builder()
						.contentType(MediaType.IMAGE_JPEG_VALUE)
						.contentLength((long) uploadedJpeg.length)
						.build(),
				AbortableInputStream.create(new ByteArrayInputStream(uploadedJpeg)));
		when(s3Client.getObject(any(GetObjectRequest.class))).thenReturn(getStream);

		StoredPhoto loaded = storageService.loadTeamPhoto(storedFilename);
		assertThat(loaded.filename()).isEqualTo(storedFilename);
		assertThat(loaded.mediaType()).isEqualTo(MediaType.IMAGE_JPEG);
		assertThat(loaded.contentLength()).isEqualTo(uploadedJpeg.length);
		assertThat(loaded.resource().getInputStream().readAllBytes()).isEqualTo(uploadedJpeg);

		ArgumentCaptor<GetObjectRequest> getCaptor = ArgumentCaptor.forClass(GetObjectRequest.class);
		verify(s3Client).getObject(getCaptor.capture());
		assertThat(getCaptor.getValue().bucket()).isEqualTo("nupee-bucket");
		assertThat(getCaptor.getValue().key()).isEqualTo("team/" + storedFilename);

		when(s3Client.deleteObject(any(DeleteObjectRequest.class)))
				.thenReturn(DeleteObjectResponse.builder().build());
		storageService.deleteTeamPhoto(storedFilename);

		ArgumentCaptor<DeleteObjectRequest> deleteCaptor = ArgumentCaptor.forClass(DeleteObjectRequest.class);
		verify(s3Client).deleteObject(deleteCaptor.capture());
		assertThat(deleteCaptor.getValue().bucket()).isEqualTo("nupee-bucket");
		assertThat(deleteCaptor.getValue().key()).isEqualTo("team/" + storedFilename);
	}

	@Test
	void shouldRejectInvalidFilenamesBeforeInvokingS3ClientAndIgnoreBlankOnDelete() {
		for (String malicious : new String[] {
				"../application.yml",
				"..\\application.yml",
				"team/550e8400-e29b-41d4-a716-446655440000.jpg",
				"550e8400-e29b-41d4-a716-446655440000.png",
				"arquivo.jpg",
				"550e8400-e29b-41d4-a716-446655440000.jpg\0.png"
		}) {
			assertThatThrownBy(() -> storageService.loadTeamPhoto(malicious))
					.isInstanceOf(BusinessValidationException.class);
			assertThatThrownBy(() -> storageService.deleteTeamPhoto(malicious))
					.isInstanceOf(BusinessValidationException.class);
		}
		storageService.deleteTeamPhoto(null);
		storageService.deleteTeamPhoto("   ");
		verifyNoInteractions(s3Client);
	}

	@Test
	void shouldMapMissingObjectToResourceNotFoundOnLoadAndIgnoreMissingOnDelete() {
		String validFilename = "550e8400-e29b-41d4-a716-446655440000.jpg";

		when(s3Client.getObject(any(GetObjectRequest.class)))
				.thenThrow(NoSuchKeyException.builder().message("missing").build())
				.thenThrow(S3Exception.builder().statusCode(404).message("not found").build());

		assertThatThrownBy(() -> storageService.loadTeamPhoto(validFilename))
				.isInstanceOf(ResourceNotFoundException.class);
		assertThatThrownBy(() -> storageService.loadTeamPhoto(validFilename))
				.isInstanceOf(ResourceNotFoundException.class);

		doThrow(NoSuchKeyException.builder().message("missing").build())
				.doThrow(S3Exception.builder().statusCode(404).message("not found").build())
				.when(s3Client)
				.deleteObject(any(DeleteObjectRequest.class));

		storageService.deleteTeamPhoto(validFilename);
		storageService.deleteTeamPhoto(validFilename);
	}

	@Test
	void shouldWrapConnectionAndServerFailuresWithoutExposingCredentials() throws Exception {
		byte[] validPng = TestImageFixtures.createSolidPng(100, 100, Color.GRAY, false);
		String validFilename = "550e8400-e29b-41d4-a716-446655440000.jpg";

		when(s3Client.putObject(any(PutObjectRequest.class), any(RequestBody.class)))
				.thenThrow(SdkClientException.create("Unable to execute HTTP request: connection refused"))
				.thenThrow((AwsServiceException) S3Exception.builder().statusCode(500).message("Internal Error").build());

		assertThatThrownBy(() -> storageService.storeTeamPhoto(validPng))
				.isInstanceOf(IllegalStateException.class)
				.hasMessage("Falha ao armazenar foto no Cloudflare R2.");
		assertThatThrownBy(() -> storageService.storeTeamPhoto(validPng))
				.isInstanceOf(IllegalStateException.class)
				.hasMessage("Falha ao armazenar foto no Cloudflare R2.");

		when(s3Client.getObject(any(GetObjectRequest.class)))
				.thenThrow(SdkClientException.create("Read timed out"));
		assertThatThrownBy(() -> storageService.loadTeamPhoto(validFilename))
				.isInstanceOf(IllegalStateException.class)
				.hasMessage("Falha ao ler foto no Cloudflare R2.");

		doThrow(S3Exception.builder().statusCode(503).message("Slow down").build())
				.when(s3Client)
				.deleteObject(any(DeleteObjectRequest.class));
		assertThatThrownBy(() -> storageService.deleteTeamPhoto(validFilename))
				.isInstanceOf(IllegalStateException.class)
				.hasMessage("Falha ao remover foto no Cloudflare R2.");
	}
}
