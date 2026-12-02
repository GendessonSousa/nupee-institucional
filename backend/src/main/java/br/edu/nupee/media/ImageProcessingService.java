package br.edu.nupee.media;

import br.edu.nupee.common.exception.BusinessValidationException;
import com.drew.imaging.ImageMetadataReader;
import com.drew.metadata.Metadata;
import com.drew.metadata.exif.ExifDirectoryBase;
import com.drew.metadata.exif.ExifIFD0Directory;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.AffineTransformOp;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * Valida assinatura binária, limites de dimensões/pixels e converte imagens JPEG, PNG e WEBP
 * para JPEG canônico sem metadados, aplicando orientação EXIF e fundo branco para transparência.
 */
@Component
public class ImageProcessingService {

	private final PhotoStorageProperties properties;

	public ImageProcessingService(PhotoStorageProperties properties) {
		this.properties = properties;
	}

	public byte[] processToCanonicalJpeg(byte[] content) {
		if (content == null || content.length == 0) {
			throw new BusinessValidationException("Arquivo de imagem vazio ou não enviado.");
		}
		if (content.length > properties.maxFileSizeBytes()) {
			throw new MaxUploadSizeExceededException(properties.maxFileSizeBytes());
		}

		ImageFormat format = detectFormat(content);
		int exifOrientation = readExifOrientation(content);
		BufferedImage decoded = decodeSafely(content, format);
		BufferedImage oriented = applyExifOrientation(decoded, exifOrientation);
		BufferedImage canonical = resizeOnWhiteCanvas(oriented);
		byte[] processed = encodeJpegWithoutMetadata(canonical);
		if (processed.length > properties.maxFileSizeBytes()) {
			throw new MaxUploadSizeExceededException(properties.maxFileSizeBytes());
		}
		return processed;
	}

	private ImageFormat detectFormat(byte[] content) {
		if (isJpeg(content)) {
			return ImageFormat.JPEG;
		}
		if (isPng(content)) {
			return ImageFormat.PNG;
		}
		if (isWebp(content)) {
			return ImageFormat.WEBP;
		}
		throw new BusinessValidationException(
				"Formato de imagem inválido. Envie um arquivo JPEG, PNG ou WEBP válido.");
	}

	private boolean isJpeg(byte[] b) {
		return b.length >= 3
				&& (b[0] & 0xFF) == 0xFF
				&& (b[1] & 0xFF) == 0xD8
				&& (b[2] & 0xFF) == 0xFF;
	}

	private boolean isPng(byte[] b) {
		return b.length >= 8
				&& (b[0] & 0xFF) == 0x89
				&& b[1] == 'P'
				&& b[2] == 'N'
				&& b[3] == 'G'
				&& b[4] == 0x0D
				&& b[5] == 0x0A
				&& b[6] == 0x1A
				&& b[7] == 0x0A;
	}

	private boolean isWebp(byte[] b) {
		return b.length >= 12
				&& b[0] == 'R'
				&& b[1] == 'I'
				&& b[2] == 'F'
				&& b[3] == 'F'
				&& b[8] == 'W'
				&& b[9] == 'E'
				&& b[10] == 'B'
				&& b[11] == 'P';
	}

	private BufferedImage decodeSafely(byte[] content, ImageFormat format) {
		Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName(format.readerFormatName());
		if (!readers.hasNext()) {
			throw new IllegalStateException("Leitor de imagem indisponível para o formato " + format);
		}

		ImageReader reader = readers.next();
		try (ImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(content))) {
			reader.setInput(input, true, true);

			int width = reader.getWidth(0);
			int height = reader.getHeight(0);
			validateSourceDimensions(width, height);

			ImageReadParam readParam = reader.getDefaultReadParam();
			int subsampling = calculateSubsampling(width, height);
			if (subsampling > 1) {
				readParam.setSourceSubsampling(subsampling, subsampling, 0, 0);
			}

			BufferedImage decoded = reader.read(0, readParam);
			if (decoded == null || decoded.getWidth() <= 0 || decoded.getHeight() <= 0) {
				throw new BusinessValidationException("Arquivo de imagem inválido ou corrompido.");
			}
			return decoded;
		} catch (IOException | RuntimeException ex) {
			if (ex instanceof BusinessValidationException bve) {
				throw bve;
			}
			throw new BusinessValidationException("Arquivo de imagem inválido ou corrompido.");
		} finally {
			reader.dispose();
		}
	}

	private void validateSourceDimensions(int width, int height) {
		if (width <= 0 || height <= 0) {
			throw new BusinessValidationException("Dimensões da imagem são inválidas.");
		}
		if (width > properties.maxSourceWidth() || height > properties.maxSourceHeight()) {
			throw new BusinessValidationException("As dimensões da imagem excedem o limite máximo permitido.");
		}
		long totalPixels = (long) width * (long) height;
		if (totalPixels > properties.maxSourcePixels()) {
			throw new BusinessValidationException(
					"A resolução da imagem excede o limite máximo de pixels permitido.");
		}
	}

	int calculateSubsampling(int width, int height) {
		int targetThreshold = Math.max(1, properties.maxOutputDimension() * 2);
		int longSide = Math.max(width, height);
		int factor = Math.max(1, longSide / targetThreshold);
		int minSide = Math.min(width, height);
		while (factor > 1 && minSide / factor < 1) {
			factor--;
		}
		return factor;
	}

	private int readExifOrientation(byte[] content) {
		try {
			Metadata metadata = ImageMetadataReader.readMetadata(new ByteArrayInputStream(content));
			ExifIFD0Directory directory = metadata.getFirstDirectoryOfType(ExifIFD0Directory.class);
			if (directory != null && directory.containsTag(ExifDirectoryBase.TAG_ORIENTATION)) {
				int orientation = directory.getInt(ExifDirectoryBase.TAG_ORIENTATION);
				if (orientation >= 1 && orientation <= 8) {
					return orientation;
				}
			}
		} catch (Exception ignored) {
			// Metadados opcionais ausentes ou malformados não devem impedir imagens decodificáveis válidas.
		}
		return 1;
	}

	private BufferedImage applyExifOrientation(BufferedImage image, int orientation) {
		if (orientation == 1) {
			return image;
		}

		int width = image.getWidth();
		int height = image.getHeight();
		int targetWidth = orientation >= 5 ? height : width;
		int targetHeight = orientation >= 5 ? width : height;

		AffineTransform transform = new AffineTransform();
		switch (orientation) {
			case 2 -> {
				transform.translate(width, 0);
				transform.scale(-1, 1);
			}
			case 3 -> {
				transform.translate(width, height);
				transform.rotate(Math.PI);
			}
			case 4 -> {
				transform.translate(0, height);
				transform.scale(1, -1);
			}
			case 5 -> {
				transform.rotate(-Math.PI / 2);
				transform.scale(-1, 1);
			}
			case 6 -> {
				transform.translate(height, 0);
				transform.rotate(Math.PI / 2);
			}
			case 7 -> {
				transform.translate(height, width);
				transform.rotate(Math.PI / 2);
				transform.scale(-1, 1);
			}
			case 8 -> {
				transform.translate(0, width);
				transform.rotate(-Math.PI / 2);
			}
			default -> {
				return image;
			}
		}

		BufferedImage sourceArgb = ensureArgb(image);
		BufferedImage rotated = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_ARGB);
		AffineTransformOp op = new AffineTransformOp(transform, AffineTransformOp.TYPE_BICUBIC);
		return op.filter(sourceArgb, rotated);
	}

	private BufferedImage ensureArgb(BufferedImage image) {
		if (image.getType() == BufferedImage.TYPE_INT_ARGB) {
			return image;
		}
		BufferedImage copy = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
		Graphics2D g2d = copy.createGraphics();
		try {
			g2d.drawImage(image, 0, 0, null);
		} finally {
			g2d.dispose();
		}
		return copy;
	}

	private BufferedImage resizeOnWhiteCanvas(BufferedImage source) {
		int srcWidth = source.getWidth();
		int srcHeight = source.getHeight();
		int maxDim = properties.maxOutputDimension();

		int targetWidth = srcWidth;
		int targetHeight = srcHeight;
		if (srcWidth > maxDim || srcHeight > maxDim) {
			double scale = Math.min((double) maxDim / srcWidth, (double) maxDim / srcHeight);
			targetWidth = Math.max(1, (int) Math.round(srcWidth * scale));
			targetHeight = Math.max(1, (int) Math.round(srcHeight * scale));
		}

		BufferedImage canvas = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB);
		Graphics2D g2d = canvas.createGraphics();
		try {
			g2d.setColor(Color.WHITE);
			g2d.fillRect(0, 0, targetWidth, targetHeight);
			g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
			g2d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
			g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g2d.drawImage(source, 0, 0, targetWidth, targetHeight, null);
		} finally {
			g2d.dispose();
		}
		return canvas;
	}

	private byte[] encodeJpegWithoutMetadata(BufferedImage image) {
		Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
		if (!writers.hasNext()) {
			throw new IllegalStateException("Codificador JPEG indisponível na JVM.");
		}

		ImageWriter writer = writers.next();
		try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
				ImageOutputStream output = new MemoryCacheImageOutputStream(baos)) {
			writer.setOutput(output);
			ImageWriteParam writeParam = writer.getDefaultWriteParam();
			if (writeParam.canWriteCompressed()) {
				writeParam.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
				writeParam.setCompressionQuality(properties.jpegQuality());
			}
			writer.write(null, new IIOImage(image, null, null), writeParam);
			output.flush();
			return baos.toByteArray();
		} catch (IOException ex) {
			throw new IllegalStateException("Falha ao re-encodar imagem para JPEG.", ex);
		} finally {
			writer.dispose();
		}
	}

	private enum ImageFormat {
		JPEG("jpeg"),
		PNG("png"),
		WEBP("webp");

		private final String readerFormatName;

		ImageFormat(String readerFormatName) {
			this.readerFormatName = readerFormatName;
		}

		String readerFormatName() {
			return readerFormatName;
		}
	}
}
