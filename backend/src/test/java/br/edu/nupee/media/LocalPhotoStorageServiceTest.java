package br.edu.nupee.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.edu.nupee.common.exception.BusinessValidationException;
import br.edu.nupee.common.exception.ResourceNotFoundException;
import br.edu.nupee.media.PhotoStorageService.StoredPhoto;
import java.awt.Color;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

class LocalPhotoStorageServiceTest {

	@TempDir
	Path tempDir;

	@TempDir
	Path externalDir;

	private LocalPhotoStorageService storageService;

	@BeforeEach
	void setUp() {
		storageService = createStorageService(tempDir, 5_242_880L);
	}

	@Test
	void shouldStoreLoadAndDeletePhotoWithUuidJpgFilename() throws Exception {
		byte[] pngBytes = TestImageFixtures.createSolidPng(120, 120, Color.GREEN, false);

		String storedFilename = storageService.storeTeamPhoto(pngBytes);

		assertThat(storedFilename).matches(
				"^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.jpg$");
		assertThat(Files.exists(tempDir.resolve(storedFilename))).isTrue();

		StoredPhoto loaded = storageService.loadTeamPhoto(storedFilename);
		assertThat(loaded.filename()).isEqualTo(storedFilename);
		assertThat(loaded.mediaType()).isEqualTo(MediaType.IMAGE_JPEG);
		assertThat(loaded.contentLength()).isPositive();
		assertThat(loaded.resource().exists()).isTrue();

		storageService.deleteTeamPhoto(storedFilename);
		assertThat(Files.exists(tempDir.resolve(storedFilename))).isFalse();
	}

	@Test
	void shouldRejectPathTraversalAndNonUuidFilenamesOnLoadAndDelete() {
		for (String malicious : new String[] {
				"../application.yml",
				"..\\application.yml",
				"sub/550e8400-e29b-41d4-a716-446655440000.jpg",
				"550e8400-e29b-41d4-a716-446655440000.png",
				"arquivo-qualquer.jpg",
				"550e8400-e29b-41d4-a716-446655440000.jpg\0.png"
		}) {
			assertThatThrownBy(() -> storageService.loadTeamPhoto(malicious))
					.isInstanceOf(BusinessValidationException.class);
			assertThatThrownBy(() -> storageService.deleteTeamPhoto(malicious))
					.isInstanceOf(BusinessValidationException.class);
		}
	}

	@Test
	void shouldThrowResourceNotFoundWhenValidUuidPhotoDoesNotExist() {
		assertThatThrownBy(() -> storageService.loadTeamPhoto("550e8400-e29b-41d4-a716-446655440000.jpg"))
				.isInstanceOf(ResourceNotFoundException.class);
	}

	@Test
	void shouldNotWriteAnyFileWhenReencodedOutputExceedsLimit() throws Exception {
		byte[] smallPngInput = TestImageFixtures.createSolidPng(400, 400, Color.BLUE, false);
		LocalPhotoStorageService tightService = createStorageService(tempDir, smallPngInput.length + 100L);

		assertThatThrownBy(() -> tightService.storeTeamPhoto(smallPngInput))
				.isInstanceOf(MaxUploadSizeExceededException.class);

		try (var files = Files.list(tempDir)) {
			assertThat(files.toList()).isEmpty();
		}
	}

	@Test
	void shouldRejectSymbolicLinkFileInsideStorageOnLoadAndDelete() throws Exception {
		Path externalSecret = externalDir.resolve("secret.txt");
		Files.writeString(externalSecret, "TOP_SECRET");

		String symlinkFilename = UUID.randomUUID() + ".jpg";
		Path symlinkTarget = tempDir.resolve(symlinkFilename);
		createSymbolicLinkOrAbort(symlinkTarget, externalSecret);

		assertThatThrownBy(() -> storageService.loadTeamPhoto(symlinkFilename))
				.isInstanceOf(BusinessValidationException.class);
		assertThatThrownBy(() -> storageService.deleteTeamPhoto(symlinkFilename))
				.isInstanceOf(BusinessValidationException.class);

		assertThat(Files.isSymbolicLink(symlinkTarget)).isTrue();
		assertThat(Files.readString(externalSecret)).isEqualTo("TOP_SECRET");
	}

	@Test
	void shouldOperateNormallyWhenBaseDirIsSymlinkWhileBlockingFileSymlinks() throws Exception {
		Path realStorageDir = Files.createDirectory(externalDir.resolve("real-team"));
		Path symlinkBaseDir = tempDir.resolve("team-dir-link");
		createSymbolicLinkOrAbort(symlinkBaseDir, realStorageDir);

		LocalPhotoStorageService symlinkedBaseService = createStorageService(symlinkBaseDir, 5_242_880L);
		byte[] pngBytes = TestImageFixtures.createSolidPng(100, 100, Color.ORANGE, false);

		String storedFilename = symlinkedBaseService.storeTeamPhoto(pngBytes);
		assertThat(Files.exists(realStorageDir.resolve(storedFilename))).isTrue();
		assertThat(symlinkedBaseService.loadTeamPhoto(storedFilename).contentLength()).isPositive();

		Path externalSecret = externalDir.resolve("secret-outside.txt");
		Files.writeString(externalSecret, "DO_NOT_READ");
		String evilFilename = UUID.randomUUID() + ".jpg";
		createSymbolicLinkOrAbort(realStorageDir.resolve(evilFilename), externalSecret);

		assertThatThrownBy(() -> symlinkedBaseService.loadTeamPhoto(evilFilename))
				.isInstanceOf(BusinessValidationException.class);
		assertThatThrownBy(() -> symlinkedBaseService.deleteTeamPhoto(evilFilename))
				.isInstanceOf(BusinessValidationException.class);

		symlinkedBaseService.deleteTeamPhoto(storedFilename);
		assertThat(Files.exists(realStorageDir.resolve(storedFilename))).isFalse();
	}

	private LocalPhotoStorageService createStorageService(Path dir, long maxFileSizeBytes) {
		PhotoStorageProperties properties = new PhotoStorageProperties(
				dir.toString(),
				maxFileSizeBytes,
				6000,
				6000,
				25_000_000L,
				512,
				0.95f);
		return new LocalPhotoStorageService(properties, new ImageProcessingService(properties));
	}

	private void createSymbolicLinkOrAbort(Path link, Path target) {
		try {
			Files.createSymbolicLink(link, target);
		} catch (IOException | UnsupportedOperationException | SecurityException ex) {
			Assumptions.abort("Sistema operacional/permissão atual não permite criar links simbólicos: "
					+ ex.getMessage());
		}
	}
}
