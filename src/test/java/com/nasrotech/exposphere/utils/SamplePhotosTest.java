package com.nasrotech.exposphere.utils;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Free-plan demo (TC-D2-08): the sample photos are prepared once while the image is built (full CPU), so a restart on
 * a 0.1-CPU instance only copies files. The prepared files are exactly what the upload rules produce.
 */
class SamplePhotosTest {

    @Test
    void preparesEverySamplePhotoAsTheUploadRulesWould(@TempDir Path folder) throws IOException {
        Files.createDirectories(folder.resolve("images"));
        for (String name : new String[] {"diyas.jpg", "services-hero.jpg"}) {
            Files.copy(Path.of("dev-seed/images", name), folder.resolve("images").resolve(name));
        }

        assertThat(SamplePhotos.prepare(folder)).isEqualTo(2);

        ImageProcessor processor = SamplePhotos.processor();
        for (String name : new String[] {"diyas.jpg", "services-hero.jpg"}) {
            byte[] expected = processor.process(Files.readAllBytes(folder.resolve("images").resolve(name))).bytes();
            assertThat(Files.readAllBytes(folder.resolve("processed").resolve(name))).isEqualTo(expected);
        }
    }
}
