package com.nasrotech.exposphere.utils;

import com.nasrotech.exposphere.exceptions.FieldValidationException;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;

/**
 * Checks an uploaded image and prepares the file that is stored (5.1, X5-3). Uploads are treated as hostile:
 * <ul>
 * <li>the type comes from the file's first bytes, never its name: JPEG, PNG or WebP only (no SVG: it can carry
 *     scripts);</li>
 * <li>size and dimensions are limited, and dimensions are read from the header before anything is decoded;</li>
 * <li>JPEG and PNG are decoded and saved again (JPEG quality 0.92), which drops every metadata block (location,
 *     camera, names). The camera's orientation tag is applied first, so phone photos stay upright (Q-5.1-2);</li>
 * <li>WebP has no decoder in the JDK: its header is checked and it is kept as uploaded, but only when it has no
 *     EXIF or XMP block.</li>
 * </ul>
 * Uses only the JDK's image tools (X5-7: no new dependency).
 */
public class ImageProcessor {

    public static final String WRONG_TYPE = "Upload a JPEG, PNG or WebP image.";
    public static final String UNREADABLE = "This image could not be read. It may be damaged.";
    public static final String WEBP_METADATA = "This WebP image contains camera or location data. Export it as JPEG "
            + "and upload that instead.";

    public record Result(byte[] bytes, String contentType, String extension, int width, int height) {
    }

    private enum Type { JPEG, PNG, WEBP }

    private final long maxBytes;
    private final int maxSide;
    private final int minLongSide;

    public ImageProcessor(long maxBytes, int maxSide, int minLongSide) {
        this.maxBytes = maxBytes;
        this.maxSide = maxSide;
        this.minLongSide = minLongSide;
    }

    public Result process(byte[] data) {
        if (data == null || data.length == 0) {
            throw refuse(WRONG_TYPE);
        }
        if (data.length > maxBytes) {
            throw refuse("The file is larger than " + (maxBytes / (1024 * 1024)) + " MB.");
        }
        Type type = detect(data);
        if (type == null) {
            throw refuse(WRONG_TYPE);
        }
        return type == Type.WEBP ? webp(data) : reencode(data, type);
    }

    private static FieldValidationException refuse(String message) {
        return FieldValidationException.of("file", message);
    }

    private static Type detect(byte[] d) {
        if (d.length >= 3 && (d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0xD8 && (d[2] & 0xFF) == 0xFF) {
            return Type.JPEG;
        }
        if (d.length >= 8 && (d[0] & 0xFF) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G'
                && d[4] == 0x0D && d[5] == 0x0A && d[6] == 0x1A && d[7] == 0x0A) {
            return Type.PNG;
        }
        if (d.length >= 12 && d[0] == 'R' && d[1] == 'I' && d[2] == 'F' && d[3] == 'F'
                && d[8] == 'W' && d[9] == 'E' && d[10] == 'B' && d[11] == 'P') {
            return Type.WEBP;
        }
        return null;
    }

    private void checkSize(int width, int height) {
        if (width > maxSide || height > maxSide) {
            throw refuse(String.format("The image is larger than %,d pixels on a side.", maxSide));
        }
        if (Math.max(width, height) < minLongSide) {
            throw refuse(String.format("The image is too small: at least %,d pixels on its longer side.", minLongSide));
        }
    }

    private Result reencode(byte[] data, Type type) {
        BufferedImage image;
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                throw refuse(UNREADABLE);
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true); // ignore metadata while reading
                checkSize(reader.getWidth(0), reader.getHeight(0)); // header only: no decoding yet
                image = reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof FieldValidationException refusal) {
                throw refusal;
            }
            throw refuse(UNREADABLE);
        }
        if (image == null) {
            throw refuse(UNREADABLE);
        }
        if (type == Type.JPEG) {
            image = orient(image, ExifOrientation.read(data));
        }
        byte[] stored = type == Type.JPEG ? writeJpeg(image) : writePng(image);
        return new Result(stored, type == Type.JPEG ? "image/jpeg" : "image/png", type == Type.JPEG ? "jpg" : "png",
                image.getWidth(), image.getHeight());
    }

    private static byte[] writeJpeg(BufferedImage image) {
        BufferedImage rgb = image;
        if (image.getType() != BufferedImage.TYPE_INT_RGB) {
            rgb = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
            rgb.createGraphics().drawImage(image, 0, 0, java.awt.Color.WHITE, null);
        }
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ImageOutputStream stream = ImageIO.createImageOutputStream(out)) {
            writer.setOutput(stream);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(0.92f);
            writer.write(null, new IIOImage(rgb, null, null), param);
        } catch (IOException e) {
            throw refuse(UNREADABLE);
        } finally {
            writer.dispose();
        }
        return out.toByteArray();
    }

    private static byte[] writePng(BufferedImage image) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, "png", out);
        } catch (IOException e) {
            throw refuse(UNREADABLE);
        }
        return out.toByteArray();
    }

    /** Applies an EXIF orientation (1–8) so the stored picture looks the way the camera meant it. */
    static BufferedImage orient(BufferedImage image, int orientation) {
        if (orientation <= 1 || orientation > 8) {
            return image;
        }
        int w = image.getWidth();
        int h = image.getHeight();
        // x' = m00 x + m01 y + m02, y' = m10 x + m11 y + m12 (constructor order: m00, m10, m01, m11, m02, m12)
        AffineTransform t = switch (orientation) {
            case 2 -> new AffineTransform(-1, 0, 0, 1, w, 0);   // mirrored
            case 3 -> new AffineTransform(-1, 0, 0, -1, w, h);  // upside down
            case 4 -> new AffineTransform(1, 0, 0, -1, 0, h);   // mirrored, upside down
            case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);    // transposed
            case 6 -> new AffineTransform(0, 1, -1, 0, h, 0);   // turn 90° clockwise
            case 7 -> new AffineTransform(0, -1, -1, 0, h, w);  // transverse
            default -> new AffineTransform(0, -1, 1, 0, 0, w);  // 8: turn 90° anticlockwise
        };
        boolean turned = orientation >= 5;
        BufferedImage target = new BufferedImage(turned ? h : w, turned ? w : h, BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = target.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.drawImage(image, t, null);
        g.dispose();
        return target;
    }

    private Result webp(byte[] d) {
        int width = 0;
        int height = 0;
        boolean metadata = false;
        // Kept as uploaded, so nothing may hide in it: the RIFF length must match the file exactly (5.7, polyglots).
        if (le32(d, 4) != d.length - 8L) {
            throw refuse(UNREADABLE);
        }
        int offset = 12;
        while (offset + 8 <= d.length) {
            String name = new String(d, offset, 4, java.nio.charset.StandardCharsets.US_ASCII);
            long size = le32(d, offset + 4);
            int payload = offset + 8;
            if (size < 0 || payload + size > d.length) {
                throw refuse(UNREADABLE);
            }
            switch (name) {
                case "VP8X" -> {
                    if (size < 10) {
                        throw refuse(UNREADABLE);
                    }
                    if ((d[payload] & 0x0C) != 0) {
                        metadata = true; // EXIF or XMP flag
                    }
                    width = le24(d, payload + 4) + 1;
                    height = le24(d, payload + 7) + 1;
                }
                case "VP8L" -> {
                    if (width == 0) {
                        if (size < 5 || (d[payload] & 0xFF) != 0x2F) {
                            throw refuse(UNREADABLE);
                        }
                        long bits = le32(d, payload + 1);
                        width = (int) (bits & 0x3FFF) + 1;
                        height = (int) ((bits >> 14) & 0x3FFF) + 1;
                    }
                }
                case "VP8 " -> {
                    if (width == 0) {
                        if (size < 10 || (d[payload + 3] & 0xFF) != 0x9D || (d[payload + 4] & 0xFF) != 0x01
                                || (d[payload + 5] & 0xFF) != 0x2A) {
                            throw refuse(UNREADABLE);
                        }
                        width = ((d[payload + 6] & 0xFF) | (d[payload + 7] & 0xFF) << 8) & 0x3FFF;
                        height = ((d[payload + 8] & 0xFF) | (d[payload + 9] & 0xFF) << 8) & 0x3FFF;
                    }
                }
                case "EXIF", "XMP " -> metadata = true;
                case "ALPH", "ICCP" -> { }
                // Only the chunks of a still image (no animation, no unknown chunks that could carry anything else).
                default -> throw refuse(UNREADABLE);
            }
            offset = (int) (payload + size + (size % 2));
        }
        if (width <= 0 || height <= 0) {
            throw refuse(UNREADABLE);
        }
        if (metadata) {
            throw refuse(WEBP_METADATA);
        }
        checkSize(width, height);
        return new Result(d.clone(), "image/webp", "webp", width, height);
    }

    private static long le32(byte[] d, int i) {
        if (i + 4 > d.length) {
            return -1;
        }
        return (d[i] & 0xFFL) | (d[i + 1] & 0xFFL) << 8 | (d[i + 2] & 0xFFL) << 16 | (d[i + 3] & 0xFFL) << 24;
    }

    private static int le24(byte[] d, int i) {
        return (d[i] & 0xFF) | (d[i + 1] & 0xFF) << 8 | (d[i + 2] & 0xFF) << 16;
    }
}
