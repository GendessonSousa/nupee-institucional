package br.edu.nupee.media;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import javax.imageio.ImageIO;

final class TestImageFixtures {

	private TestImageFixtures() {
	}

	static byte[] createSolidPng(int width, int height, Color color, boolean withAlpha) throws IOException {
		int type = withAlpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;
		BufferedImage image = new BufferedImage(width, height, type);
		Graphics2D g2d = image.createGraphics();
		try {
			g2d.setColor(color);
			g2d.fillRect(0, 0, width, height);
		} finally {
			g2d.dispose();
		}
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		ImageIO.write(image, "png", baos);
		return baos.toByteArray();
	}

	static byte[] createJpeg(int width, int height, Color leftColor, Color rightColor) throws IOException {
		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
		Graphics2D g2d = image.createGraphics();
		try {
			g2d.setColor(leftColor);
			g2d.fillRect(0, 0, width / 2, height);
			g2d.setColor(rightColor);
			g2d.fillRect(width / 2, 0, width - width / 2, height);
		} finally {
			g2d.dispose();
		}
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		ImageIO.write(image, "jpeg", baos);
		return baos.toByteArray();
	}

	static byte[] createJpegWithExifOrientation(
			int width,
			int height,
			Color leftColor,
			Color rightColor,
			int orientation) throws IOException {
		byte[] jpeg = createJpeg(width, height, leftColor, rightColor);
		byte[] exifSegment = buildApp1ExifOrientationSegment(orientation);

		ByteArrayOutputStream out = new ByteArrayOutputStream(jpeg.length + exifSegment.length);
		out.write(jpeg, 0, 2); // SOI (FF D8)
		out.write(exifSegment);
		out.write(jpeg, 2, jpeg.length - 2);
		return out.toByteArray();
	}

	static byte[] createSolidVp8lWebp(int width, int height, int red, int green, int blue, int alpha) {
		int headerBits = ((width - 1) & 0x3FFF)
				| (((height - 1) & 0x3FFF) << 14)
				| ((alpha < 255 ? 1 : 0) << 28);

		BitWriter bits = new BitWriter();
		bits.writeBits(0, 1); // no transforms
		bits.writeBits(0, 1); // no color cache
		bits.writeBits(0, 1); // no meta huffman

		writeSingleSymbolTree(bits, green & 0xFF);
		writeSingleSymbolTree(bits, red & 0xFF);
		writeSingleSymbolTree(bits, blue & 0xFF);
		writeSingleSymbolTree(bits, alpha & 0xFF);
		writeSingleSymbolTree(bits, 0);
		for (int i = 0; i < 8; i++) {
			bits.writeBits(0, 8);
		}

		byte[] bitStream = bits.toByteArray();
		int vp8lPayloadSize = 1 + 4 + bitStream.length;
		int paddedPayloadSize = vp8lPayloadSize + (vp8lPayloadSize % 2);
		int riffPayloadSize = 4 + 8 + paddedPayloadSize;

		ByteBuffer buffer = ByteBuffer.allocate(8 + riffPayloadSize).order(ByteOrder.LITTLE_ENDIAN);
		buffer.put((byte) 'R').put((byte) 'I').put((byte) 'F').put((byte) 'F');
		buffer.putInt(riffPayloadSize);
		buffer.put((byte) 'W').put((byte) 'E').put((byte) 'B').put((byte) 'P');
		buffer.put((byte) 'V').put((byte) 'P').put((byte) '8').put((byte) 'L');
		buffer.putInt(vp8lPayloadSize);
		buffer.put((byte) 0x2F); // VP8L signature
		buffer.putInt(headerBits);
		buffer.put(bitStream);
		if (paddedPayloadSize > vp8lPayloadSize) {
			buffer.put((byte) 0);
		}
		return buffer.array();
	}

	private static void writeSingleSymbolTree(BitWriter bits, int symbol) {
		bits.writeBits(1, 1); // simple_code_length_code = 1
		bits.writeBits(0, 1); // num_symbols - 1 = 0 (1 symbol)
		bits.writeBits(1, 1); // is_first_8bits = 1
		bits.writeBits(symbol, 8);
	}

	private static byte[] buildApp1ExifOrientationSegment(int orientation) {
		// Minimal big-endian TIFF IFD0 with 1 entry: Tag 0x0112 (Orientation), Type SHORT (3), Count 1
		ByteBuffer tiff = ByteBuffer.allocate(26).order(ByteOrder.BIG_ENDIAN);
		tiff.put((byte) 'M').put((byte) 'M');
		tiff.putShort((short) 0x002A);
		tiff.putInt(8); // offset of IFD0
		tiff.putShort((short) 1); // 1 tag entry
		tiff.putShort((short) 0x0112); // Orientation
		tiff.putShort((short) 3); // SHORT
		tiff.putInt(1); // count
		tiff.putShort((short) orientation);
		tiff.putShort((short) 0); // padding
		tiff.putInt(0); // next IFD offset

		byte[] exifHeader = new byte[] { 'E', 'x', 'i', 'f', 0, 0 };
		int segmentPayloadLength = 2 + exifHeader.length + tiff.capacity();

		ByteBuffer segment = ByteBuffer.allocate(2 + segmentPayloadLength).order(ByteOrder.BIG_ENDIAN);
		segment.put((byte) 0xFF).put((byte) 0xE1); // APP1
		segment.putShort((short) segmentPayloadLength);
		segment.put(exifHeader);
		segment.put(tiff.array());
		return segment.array();
	}

	private static final class BitWriter {
		private final ByteArrayOutputStream out = new ByteArrayOutputStream();
		private int currentByte = 0;
		private int bitCount = 0;

		void writeBits(int value, int numBits) {
			for (int i = 0; i < numBits; i++) {
				int bit = (value >> i) & 1;
				currentByte |= (bit << bitCount);
				bitCount++;
				if (bitCount == 8) {
					out.write(currentByte);
					currentByte = 0;
					bitCount = 0;
				}
			}
		}

		byte[] toByteArray() {
			if (bitCount > 0) {
				out.write(currentByte);
			}
			return out.toByteArray();
		}
	}
}
