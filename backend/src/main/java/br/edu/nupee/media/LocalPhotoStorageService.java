package br.edu.nupee.media;

import br.edu.nupee.common.exception.BusinessValidationException;
import br.edu.nupee.common.exception.ResourceNotFoundException;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;

/**
 * Implementação de armazenamento em volume local para desenvolvimento.
 * Armazena exclusivamente arquivos UUID com extensão canônica .jpg.
 */
@Service
@ConditionalOnProperty(prefix = "nupee.storage.photos", name = "provider", havingValue = "local", matchIfMissing = true)
public class LocalPhotoStorageService implements PhotoStorageService {

	private static final Pattern SAFE_UUID_JPEG_PATTERN = Pattern.compile(
			"^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.jpg$");

	private final Path configuredTeamDir;
	private final ImageProcessingService imageProcessingService;

	public LocalPhotoStorageService(
			PhotoStorageProperties properties,
			ImageProcessingService imageProcessingService) {
		if (properties.teamDir() == null || properties.teamDir().isBlank()) {
			throw new IllegalStateException(
					"NUPEE_STORAGE_TEAM_DIR é obrigatório quando o provider de armazenamento é 'local'.");
		}
		this.configuredTeamDir = Path.of(properties.teamDir()).toAbsolutePath().normalize();
		this.imageProcessingService = imageProcessingService;
	}

	@Override
	public String storeTeamPhoto(byte[] content) {
		byte[] canonicalJpeg = imageProcessingService.processToCanonicalJpeg(content);
		String filename = UUID.randomUUID() + ".jpg";

		Path tempFile = null;
		try {
			Path realBaseDir = resolveAuthorizedBaseDir(true);
			Path target = resolveValidatedFilenamePath(realBaseDir, filename);
			tempFile = Files.createTempFile(realBaseDir, "team-photo-", ".tmp");
			Files.write(tempFile, canonicalJpeg);
			moveIntoPlace(tempFile, target);
			tempFile = null;
			return filename;
		} catch (IOException ex) {
			throw new IllegalStateException("Falha ao armazenar foto no diretório local.", ex);
		} finally {
			if (tempFile != null) {
				try {
					Files.deleteIfExists(tempFile);
				} catch (IOException ignored) {
				}
			}
		}
	}

	@Override
	public StoredPhoto loadTeamPhoto(String filename) {
		validateFilenameFormat(filename);
		try {
			Path realBaseDir = resolveAuthorizedBaseDir(false);
			if (realBaseDir == null) {
				throw new ResourceNotFoundException("Foto não encontrada.");
			}
			Path candidate = resolveValidatedFilenamePath(realBaseDir, filename);
			if (Files.isSymbolicLink(candidate)) {
				throw new BusinessValidationException("Links simbólicos não são permitidos no armazenamento de fotos.");
			}
			if (!Files.exists(candidate, LinkOption.NOFOLLOW_LINKS)
					|| !Files.isRegularFile(candidate, LinkOption.NOFOLLOW_LINKS)) {
				throw new ResourceNotFoundException("Foto não encontrada.");
			}
			Path realTarget = candidate.toRealPath();
			ensureInsideBaseDir(realBaseDir, realTarget);
			long contentLength = Files.size(realTarget);
			return new StoredPhoto(new FileSystemResource(realTarget), MediaType.IMAGE_JPEG, contentLength, filename);
		} catch (IOException ex) {
			throw new IllegalStateException("Falha ao ler foto no armazenamento local.", ex);
		}
	}

	@Override
	public void deleteTeamPhoto(String filename) {
		if (filename == null || filename.isBlank()) {
			return;
		}
		validateFilenameFormat(filename);
		try {
			Path realBaseDir = resolveAuthorizedBaseDir(false);
			if (realBaseDir == null) {
				return;
			}
			Path candidate = resolveValidatedFilenamePath(realBaseDir, filename);
			if (Files.isSymbolicLink(candidate)) {
				throw new BusinessValidationException("Links simbólicos não são permitidos no armazenamento de fotos.");
			}
			if (!Files.exists(candidate, LinkOption.NOFOLLOW_LINKS)) {
				return;
			}
			if (!Files.isRegularFile(candidate, LinkOption.NOFOLLOW_LINKS)) {
				throw new BusinessValidationException("Caminho de arquivo de foto inválido.");
			}
			Path realTarget = candidate.toRealPath();
			ensureInsideBaseDir(realBaseDir, realTarget);
			Files.deleteIfExists(realTarget);
		} catch (IOException ex) {
			throw new IllegalStateException("Falha ao remover foto no armazenamento local.", ex);
		}
	}

	private Path resolveAuthorizedBaseDir(boolean createIfMissing) throws IOException {
		if (createIfMissing) {
			if (Files.exists(configuredTeamDir, LinkOption.NOFOLLOW_LINKS)
					&& !Files.isDirectory(configuredTeamDir)) {
				throw new IllegalStateException("Diretório configurado de armazenamento não é um diretório válido.");
			}
			Files.createDirectories(configuredTeamDir);
		} else if (!Files.exists(configuredTeamDir) || !Files.isDirectory(configuredTeamDir)) {
			return null;
		}

		Path realBaseDir = configuredTeamDir.toRealPath();
		if (!Files.isDirectory(realBaseDir, LinkOption.NOFOLLOW_LINKS)) {
			throw new IllegalStateException("Diretório-base real de armazenamento é inválido.");
		}
		return realBaseDir;
	}

	private void validateFilenameFormat(String filename) {
		if (filename == null || !SAFE_UUID_JPEG_PATTERN.matcher(filename).matches()) {
			throw new BusinessValidationException("Nome de arquivo de foto inválido.");
		}
	}

	private Path resolveValidatedFilenamePath(Path realBaseDir, String filename) {
		Path candidate = realBaseDir.resolve(filename).normalize();
		ensureInsideBaseDir(realBaseDir, candidate);
		return candidate;
	}

	private void ensureInsideBaseDir(Path realBaseDir, Path path) {
		if (!path.startsWith(realBaseDir) || !realBaseDir.equals(path.getParent())) {
			throw new BusinessValidationException("Caminho de arquivo de foto fora do diretório autorizado.");
		}
	}

	private void moveIntoPlace(Path source, Path target) throws IOException {
		try {
			Files.move(source, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (AtomicMoveNotSupportedException ex) {
			Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
		}
	}
}
