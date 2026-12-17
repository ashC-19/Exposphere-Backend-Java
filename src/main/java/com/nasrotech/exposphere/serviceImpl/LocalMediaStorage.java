package com.nasrotech.exposphere.serviceImpl;

import com.nasrotech.exposphere.config.AppProperties;
import com.nasrotech.exposphere.service.MediaStorage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** Media files in a local folder (development, 5.1). Every path is checked to stay inside that folder (TC-5.1-07). */
@Component
public class LocalMediaStorage implements MediaStorage {

    private final Path root;

    public LocalMediaStorage(AppProperties props) {
        this.root = Path.of(props.getMedia().getDir()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new IllegalStateException("The media folder (MEDIA_DIR) could not be created", e);
        }
    }

    private Optional<Path> resolve(String key) {
        if (!MediaStorage.isValidKey(key)) {
            return Optional.empty();
        }
        Path path = root.resolve(key).normalize();
        return path.getParent() != null && path.getParent().equals(root) ? Optional.of(path) : Optional.empty();
    }

    @Override
    public void save(String key, byte[] bytes) {
        Path path = resolve(key).orElseThrow(() -> new IllegalArgumentException("Invalid media key"));
        try {
            Path temp = Files.createTempFile(root, "upload-", ".part");
            Files.write(temp, bytes);
            Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new UncheckedIOException("The media file could not be saved", e);
        }
    }

    @Override
    public Optional<byte[]> read(String key) {
        return resolve(key).filter(Files::isRegularFile).map(path -> {
            try {
                return Files.readAllBytes(path);
            } catch (IOException e) {
                throw new UncheckedIOException("The media file could not be read", e);
            }
        });
    }

    @Override
    public void delete(String key) {
        resolve(key).ifPresent(path -> {
            try {
                Files.deleteIfExists(path);
            } catch (IOException e) {
                throw new UncheckedIOException("The media file could not be deleted", e);
            }
        });
    }
}
