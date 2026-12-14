package com.blog.support;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.util.Base64;
import java.util.zip.CRC32;
import javax.imageio.ImageIO;

public final class TestImages {

    private static final int PNG_IHDR_WIDTH_OFFSET = 16;
    private static final int PNG_IHDR_HEIGHT_OFFSET = 20;
    private static final int PNG_IHDR_CRC_START = 12;
    private static final int PNG_IHDR_CRC_LENGTH = 17;
    private static final int PNG_IHDR_CRC_OFFSET = 29;
    private static final int PNG_IEND_CHUNK_BYTES = 12;
    private static final int PNG_CHUNK_OVERHEAD_BYTES = 12;

    // Minimal valid 1x1 VP8 WEBP image
    private static final byte[] VALID_1X1_WEBP =
            Base64.getDecoder().decode("UklGRh4AAABXRUJQVlA4TBEAAAAvAAAAAAfQ//73v/+BiOh/AAA=");

    private TestImages() {}

    public static byte[] validPng() {
        return createImage("png", 1, 1);
    }

    public static byte[] validPng(int width, int height) {
        return createImage("png", width, height);
    }

    public static byte[] validJpeg() {
        return createImage("jpg", 1, 1);
    }

    public static byte[] validWebp() {
        return VALID_1X1_WEBP.clone();
    }

    public static byte[] pngWithExactByteLength(int targetLength) {
        byte[] base = validPng();
        int payloadLength = targetLength - base.length - PNG_CHUNK_OVERHEAD_BYTES;
        if (payloadLength < 0) {
            throw new IllegalArgumentException("targetLength is smaller than base PNG.");
        }
        int insertPosition = base.length - PNG_IEND_CHUNK_BYTES;
        byte[] chunkType = {'t', 'E', 'X', 't'};
        byte[] payload = new byte[payloadLength];
        payload[0] = 'k';
        CRC32 crc32 = new CRC32();
        crc32.update(chunkType);
        crc32.update(payload);

        ByteBuffer buffer = ByteBuffer.allocate(targetLength);
        buffer.put(base, 0, insertPosition);
        buffer.putInt(payloadLength);
        buffer.put(chunkType);
        buffer.put(payload);
        buffer.putInt((int) crc32.getValue());
        buffer.put(base, insertPosition, PNG_IEND_CHUNK_BYTES);
        return buffer.array();
    }

    public static byte[] pngWithPatchedDimensions(int width, int height) {
        byte[] png = validPng();
        ByteBuffer.wrap(png, PNG_IHDR_WIDTH_OFFSET, Integer.BYTES).putInt(width);
        ByteBuffer.wrap(png, PNG_IHDR_HEIGHT_OFFSET, Integer.BYTES).putInt(height);
        CRC32 crc32 = new CRC32();
        crc32.update(png, PNG_IHDR_CRC_START, PNG_IHDR_CRC_LENGTH);
        ByteBuffer.wrap(png, PNG_IHDR_CRC_OFFSET, Integer.BYTES).putInt((int) crc32.getValue());
        return png;
    }

    private static byte[] createImage(String format, int width, int height) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        try {
            if (!ImageIO.write(image, format, outputStream)) {
                throw new IllegalStateException("No ImageIO writer for format: " + format);
            }
            return outputStream.toByteArray();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
