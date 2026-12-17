package com.nasrotech.exposphere.utils;

import static com.nasrotech.exposphere.support.TestImages.GPS_MARKER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nasrotech.exposphere.exceptions.FieldValidationException;
import com.nasrotech.exposphere.support.TestImages;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/** Sub-module 5.1: what an upload must be (TC-5.1-02 / 03 / 04). Content decides, never the file name. */
class ImageProcessorTest {

    private final ImageProcessor processor = new ImageProcessor(20 * 1024 * 1024, 8000, 1200);

    private static String messageOf(Runnable action) {
        try {
            action.run();
        } catch (FieldValidationException e) {
            return e.getFieldErrors().get("file");
        }
        throw new AssertionError("expected a refusal");
    }

    @Test
    void acceptsJpegPngAndWebpWithTheirSize() {
        ImageProcessor.Result jpeg = processor.process(TestImages.jpeg(1600, 900));
        assertThat(jpeg.contentType()).isEqualTo("image/jpeg");
        assertThat(jpeg.extension()).isEqualTo("jpg");
        assertThat(jpeg.width()).isEqualTo(1600);
        assertThat(jpeg.height()).isEqualTo(900);

        ImageProcessor.Result png = processor.process(TestImages.png(1200, 1200));
        assertThat(png.contentType()).isEqualTo("image/png");
        assertThat(png.width()).isEqualTo(1200);

        ImageProcessor.Result webp = processor.process(TestImages.webpLossless(2000, 1000));
        assertThat(webp.contentType()).isEqualTo("image/webp");
        assertThat(webp.width()).isEqualTo(2000);
        assertThat(webp.height()).isEqualTo(1000);
        ImageProcessor.Result extended = processor.process(TestImages.webpExtended(1300, 1500, false));
        assertThat(extended.height()).isEqualTo(1500);
    }

    @Test
    void refusesOtherTypesWhateverTheirName() {
        String svg = "<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>";
        assertThat(messageOf(() -> processor.process(svg.getBytes(StandardCharsets.UTF_8))))
                .isEqualTo("Upload a JPEG, PNG or WebP image.");
        assertThat(messageOf(() -> processor.process("<html>hi</html>".getBytes(StandardCharsets.UTF_8))))
                .isEqualTo("Upload a JPEG, PNG or WebP image.");
        assertThat(messageOf(() -> processor.process(TestImages.gif(1600, 900))))
                .isEqualTo("Upload a JPEG, PNG or WebP image.");
        assertThat(messageOf(() -> processor.process(new byte[0]))).isEqualTo("Upload a JPEG, PNG or WebP image.");
    }

    @Test
    void refusesCorruptImages() {
        byte[] jpeg = TestImages.jpeg(1600, 900);
        byte[] broken = java.util.Arrays.copyOf(jpeg, 200);
        assertThat(messageOf(() -> processor.process(broken))).isEqualTo("This image could not be read. It may be damaged.");
    }

    @Test
    void refusesFilesAndPicturesOutsideTheLimits() {
        byte[] huge = new byte[20 * 1024 * 1024 + 1];
        System.arraycopy(TestImages.jpeg(1600, 900), 0, huge, 0, 100);
        assertThat(messageOf(() -> processor.process(huge))).isEqualTo("The file is larger than 20 MB.");
        assertThat(messageOf(() -> processor.process(TestImages.webpLossless(8001, 2000))))
                .isEqualTo("The image is larger than 8,000 pixels on a side.");
        assertThat(messageOf(() -> processor.process(TestImages.jpeg(1199, 800))))
                .isEqualTo("The image is too small: at least 1,200 pixels on its longer side.");
    }

    @Test
    void removesMetadataAndAppliesTheCameraOrientation() throws Exception {
        byte[] upload = TestImages.jpegWithExif(1600, 900, 6); // 6 = turn 90° clockwise to display
        assertThat(TestImages.contains(upload, GPS_MARKER)).isTrue();

        ImageProcessor.Result result = processor.process(upload);

        assertThat(TestImages.contains(result.bytes(), GPS_MARKER)).isFalse();
        assertThat(TestImages.contains(result.bytes(), "Exif")).isFalse();
        assertThat(result.width()).isEqualTo(900);
        assertThat(result.height()).isEqualTo(1600);
        BufferedImage stored = ImageIO.read(new ByteArrayInputStream(result.bytes()));
        assertThat(stored.getWidth()).isEqualTo(900);
        // The gold block (top-left before turning) is now top-right.
        assertThat(new java.awt.Color(stored.getRGB(stored.getWidth() - 20, 20)).getRed()).isGreaterThan(150);
        assertThat(new java.awt.Color(stored.getRGB(20, 20)).getRed()).isLessThan(60);
    }

    /** Where the gold block (top-left of the stored picture) must appear once the photo is shown as intended. */
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"1,top-left", "2,top-right", "3,bottom-right", "4,bottom-left",
        "5,top-left", "6,top-right", "7,bottom-right", "8,bottom-left"})
    void everyCameraOrientationEndsUpright(int orientation, String corner) throws Exception {
        ImageProcessor.Result result = processor.process(TestImages.jpegWithExif(1600, 900, orientation));
        BufferedImage stored = ImageIO.read(new ByteArrayInputStream(result.bytes()));
        boolean turned = orientation >= 5;
        assertThat(stored.getWidth()).isEqualTo(turned ? 900 : 1600);
        int x = corner.endsWith("left") ? 20 : stored.getWidth() - 20;
        int y = corner.startsWith("top") ? 20 : stored.getHeight() - 20;
        int oppositeX = stored.getWidth() - 1 - x;
        int oppositeY = stored.getHeight() - 1 - y;
        assertThat(new java.awt.Color(stored.getRGB(x, y)).getRed()).as("gold at " + corner).isGreaterThan(150);
        assertThat(new java.awt.Color(stored.getRGB(oppositeX, oppositeY)).getRed()).isLessThan(60);
    }

    @Test
    void refusesWebpWithMetadataWithAdvice() {
        assertThat(messageOf(() -> processor.process(TestImages.webpExtended(1600, 900, true))))
                .isEqualTo("This WebP image contains camera or location data. Export it as JPEG and upload that instead.");
    }

    @Test
    void neverKeepsTheOriginalBytesForJpegOrPng() {
        byte[] upload = TestImages.png(1300, 800);
        assertThatThrownBy(() -> processor.process(null)).isInstanceOf(FieldValidationException.class);
        assertThat(processor.process(upload).bytes()).isNotSameAs(upload);
    }

    // TC-5.7-02: a few hundred bytes claiming a 30,000 × 30,000 picture are refused from the header, before decoding
    @Test
    void refusesDecompressionBombsFromTheHeader() {
        byte[] bomb = TestImages.pngBomb(30_000, 30_000);
        assertThat(bomb.length).isLessThan(5_000);
        long start = System.nanoTime();
        assertThat(messageOf(() -> processor.process(bomb))).isEqualTo("The image is larger than 8,000 pixels on a side.");
        assertThat((System.nanoTime() - start) / 1_000_000).isLessThan(2_000);
    }

    // TC-5.7-02: script appended to a real JPEG or PNG does not survive (the picture is re-encoded)
    @Test
    void dropsAnythingAppendedToAJpegOrPng() {
        byte[] script = "<script>alert(1)</script>".getBytes(StandardCharsets.US_ASCII);
        for (byte[] image : new byte[][] {TestImages.jpeg(1600, 900), TestImages.png(1600, 900)}) {
            byte[] polyglot = java.util.Arrays.copyOf(image, image.length + script.length);
            System.arraycopy(script, 0, polyglot, image.length, script.length);
            assertThat(TestImages.contains(processor.process(polyglot).bytes(), "<script>")).isFalse();
        }
    }

    // TC-5.7-02: WebP is stored as uploaded, so it may carry only the chunks of a still image, nothing after its end
    @Test
    void refusesWebpWithUnknownChunksOrTrailingData() {
        byte[] script = "<script>alert(1)</script>".getBytes(StandardCharsets.US_ASCII);
        assertThat(messageOf(() -> processor.process(TestImages.webpWithChunk(1600, 900, "HTML", script))))
                .isEqualTo("This image could not be read. It may be damaged.");
        byte[] webp = TestImages.webpLossless(1600, 900);
        byte[] trailing = java.util.Arrays.copyOf(webp, webp.length + script.length);
        System.arraycopy(script, 0, trailing, webp.length, script.length);
        assertThat(messageOf(() -> processor.process(trailing))).isEqualTo("This image could not be read. It may be damaged.");
        // Colour profiles stay allowed.
        assertThat(processor.process(TestImages.webpWithChunk(1600, 900, "ICCP", new byte[] {1, 2, 3, 4})).width()).isEqualTo(1600);
    }
}
