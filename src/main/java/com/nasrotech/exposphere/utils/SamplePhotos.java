package com.nasrotech.exposphere.utils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/**
 * Hosted demo on a host without a persistent disk (Render free plan): the sample photos are prepared once while the
 * image is built ({@code prepare-sample-photos}, full CPU) into {@code <seed folder>/processed/}, with the same rules as
 * an upload. After a restart the backend then only copies them back (see DevContentSeeder#ensureSampleContent) instead
 * of re-encoding 17 photos on a 0.1-CPU instance. Runs without the application context (no database needed).
 */
public final class SamplePhotos {

    public static final String COMMAND = "prepare-sample-photos";

    private SamplePhotos() {
    }

    /** The upload rules with the default limits (app.media.*). */
    public static ImageProcessor processor() {
        return new ImageProcessor(20L * 1024 * 1024, 8000, 1200);
    }

    /** Prepares every photo in {@code folder/images}; returns how many were written. */
    public static int prepare(Path folder) throws IOException {
        Path processed = Files.createDirectories(folder.resolve("processed"));
        ImageProcessor processor = processor();
        int count = 0;
        try (Stream<Path> images = Files.list(folder.resolve("images"))) {
            for (Path image : images.filter(Files::isRegularFile).sorted().toList()) {
                Files.write(processed.resolve(image.getFileName().toString()),
                        processor.process(Files.readAllBytes(image)).bytes());
                count++;
            }
        }
        return count;
    }
}
