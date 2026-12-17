package com.nasrotech.exposphere.support;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;

/** Image files made in memory for the 5.1 upload tests: real JPEG / PNG, hand-built WebP headers and EXIF blocks. */
public final class TestImages {

    /** Text placed in the fake GPS block, so a test can prove it is gone after upload. */
    public static final String GPS_MARKER = "GPS-SECRET-19.0760N-72.8777E";

    private TestImages() {}

    public static BufferedImage picture(int width, int height) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(new Color(16, 27, 45));
        g.fillRect(0, 0, width, height);
        g.setColor(new Color(197, 164, 109));
        g.fillRect(0, 0, width / 4, height / 2); // a gold block in the top-left corner shows the orientation
        g.dispose();
        return image;
    }

    public static byte[] jpeg(int width, int height) {
        return encode(picture(width, height), "jpg");
    }

    public static byte[] png(int width, int height) {
        return encode(picture(width, height), "png");
    }

    public static byte[] gif(int width, int height) {
        return encode(picture(width, height), "gif");
    }

    private static byte[] encode(BufferedImage image, String format) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(image, format, out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * A JPEG with an EXIF (APP1) block right after the start marker: orientation tag 0x0112 and a fake GPS text,
     * as a phone writes it.
     */
    public static byte[] jpegWithExif(int width, int height, int orientation) {
        byte[] jpeg = jpeg(width, height);
        byte[] gps = (GPS_MARKER + "\0").getBytes(StandardCharsets.US_ASCII);
        // TIFF, little-endian: header (8) + IFD0 with 2 entries (2 + 2*12 + 4) + the GPS text
        ByteBuffer tiff = ByteBuffer.allocate(8 + 2 + 24 + 4 + gps.length).order(ByteOrder.LITTLE_ENDIAN);
        tiff.put((byte) 'I').put((byte) 'I').putShort((short) 42).putInt(8);
        tiff.putShort((short) 2);
        tiff.putShort((short) 0x0112).putShort((short) 3).putInt(1).putShort((short) orientation).putShort((short) 0);
        tiff.putShort((short) 0x010E).putShort((short) 2).putInt(gps.length).putInt(8 + 2 + 24 + 4); // ImageDescription
        tiff.putInt(0);
        tiff.put(gps);
        byte[] tiffBytes = tiff.array();
        byte[] header = "Exif\0\0".getBytes(StandardCharsets.US_ASCII);
        int length = 2 + header.length + tiffBytes.length;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0xFF);
        out.write(0xD8);
        out.write(0xFF);
        out.write(0xE1);
        out.write(length >> 8);
        out.write(length & 0xFF);
        out.writeBytes(header);
        out.writeBytes(tiffBytes);
        out.write(jpeg, 2, jpeg.length - 2);
        return out.toByteArray();
    }

    /** An extended WebP (VP8X) of the given size, optionally with an EXIF chunk. Header only: not decodable. */
    public static byte[] webpExtended(int width, int height, boolean withExif) {
        ByteArrayOutputStream chunks = new ByteArrayOutputStream();
        byte[] vp8x = new byte[10];
        vp8x[0] = (byte) (withExif ? 0x08 : 0x00);
        put24(vp8x, 4, width - 1);
        put24(vp8x, 7, height - 1);
        chunk(chunks, "VP8X", vp8x);
        chunk(chunks, "VP8L", vp8lPayload(width, height));
        if (withExif) {
            chunk(chunks, "EXIF", ("II*\0" + GPS_MARKER).getBytes(StandardCharsets.US_ASCII));
        }
        return riff(chunks.toByteArray());
    }

    /** A simple lossless WebP (VP8L) of the given size. */
    public static byte[] webpLossless(int width, int height) {
        ByteArrayOutputStream chunks = new ByteArrayOutputStream();
        chunk(chunks, "VP8L", vp8lPayload(width, height));
        return riff(chunks.toByteArray());
    }

    /** A lossless WebP with one extra chunk after the image data (5.7: polyglot attempts). */
    public static byte[] webpWithChunk(int width, int height, String name, byte[] payload) {
        ByteArrayOutputStream chunks = new ByteArrayOutputStream();
        chunk(chunks, "VP8L", vp8lPayload(width, height));
        chunk(chunks, name, payload);
        return riff(chunks.toByteArray());
    }

    /**
     * A tiny PNG whose header claims a huge picture (5.7: decompression bomb): a few hundred bytes that would need
     * gigabytes of memory if decoded.
     */
    public static byte[] pngBomb(int width, int height) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'});
        byte[] ihdr = ByteBuffer.allocate(13).putInt(width).putInt(height).put((byte) 8).put((byte) 2).put((byte) 0)
                .put((byte) 0).put((byte) 0).array();
        pngChunk(out, "IHDR", ihdr);
        java.util.zip.Deflater deflater = new java.util.zip.Deflater(9);
        deflater.setInput(new byte[1 << 20]);
        deflater.finish();
        byte[] buffer = new byte[1 << 16];
        int length = deflater.deflate(buffer);
        pngChunk(out, "IDAT", java.util.Arrays.copyOf(buffer, length));
        pngChunk(out, "IEND", new byte[0]);
        return out.toByteArray();
    }

    private static void pngChunk(ByteArrayOutputStream out, String name, byte[] data) {
        out.writeBytes(ByteBuffer.allocate(4).putInt(data.length).array());
        byte[] type = name.getBytes(StandardCharsets.US_ASCII);
        out.writeBytes(type);
        out.writeBytes(data);
        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
        crc.update(type);
        crc.update(data);
        out.writeBytes(ByteBuffer.allocate(4).putInt((int) crc.getValue()).array());
    }

    private static byte[] vp8lPayload(int width, int height) {
        long bits = ((long) (width - 1) & 0x3FFF) | (((long) (height - 1) & 0x3FFF) << 14);
        byte[] payload = new byte[16];
        payload[0] = 0x2F;
        for (int i = 0; i < 4; i++) {
            payload[1 + i] = (byte) (bits >> (8 * i));
        }
        return payload;
    }

    private static void put24(byte[] target, int offset, int value) {
        target[offset] = (byte) value;
        target[offset + 1] = (byte) (value >> 8);
        target[offset + 2] = (byte) (value >> 16);
    }

    private static void chunk(ByteArrayOutputStream out, String name, byte[] payload) {
        out.writeBytes(name.getBytes(StandardCharsets.US_ASCII));
        out.writeBytes(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(payload.length).array());
        out.writeBytes(payload);
        if (payload.length % 2 == 1) {
            out.write(0);
        }
    }

    private static byte[] riff(byte[] chunks) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes("RIFF".getBytes(StandardCharsets.US_ASCII));
        out.writeBytes(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(4 + chunks.length).array());
        out.writeBytes("WEBP".getBytes(StandardCharsets.US_ASCII));
        out.writeBytes(chunks);
        return out.toByteArray();
    }

    public static boolean contains(byte[] haystack, String text) {
        return new String(haystack, StandardCharsets.ISO_8859_1).contains(text);
    }
}
