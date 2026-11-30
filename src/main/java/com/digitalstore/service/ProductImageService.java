
package com.digitalstore.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Set;
import java.util.UUID;

@Service
public class ProductImageService {

    private static final long MAX_SIZE = 5 * 1024 * 1024;

    private final Path uploadDirectory;

    public ProductImageService(
            @Value("${app.upload-dir}") String uploadDir
    ) throws IOException {
        this.uploadDirectory = Path.of(uploadDir)
                .toAbsolutePath()
                .normalize();

        Files.createDirectories(uploadDirectory);
    }

    public String save(MultipartFile file) throws IOException {

        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Выберите изображение"
            );
        }

        if (file.getSize() > MAX_SIZE) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Размер изображения не должен превышать 5 МБ"
            );
        }

        String contentType = file.getContentType();

        if (contentType == null || !Set.of(
                "image/png",
                "image/jpeg",
                "image/webp"
        ).contains(contentType)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Допустимы только PNG, JPG и WebP"
            );
        }

        String extension = switch (contentType) {
            case "image/png" -> ".png";
            case "image/jpeg" -> ".jpg";
            case "image/webp" -> ".webp";
            default -> throw new IllegalArgumentException();
        };

        // Проверяем, что файл действительно является изображением.
        // Для WebP нужен поддерживающий его ImageIO-плагин.
        try (InputStream input = file.getInputStream()) {
            BufferedImage image = ImageIO.read(input);

            if (image == null) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Не удалось распознать изображение"
                );
            }

            if (image.getWidth() > 5000 ||
                    image.getHeight() > 5000) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Слишком большое разрешение изображения"
                );
            }
        }

        String filename = UUID.randomUUID() + extension;
        Path destination = uploadDirectory.resolve(filename);

        try (InputStream input = file.getInputStream()) {
            Files.copy(
                    input,
                    destination,
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING
            );
        }

        return "/uploads/products/" + filename;
    }
}
