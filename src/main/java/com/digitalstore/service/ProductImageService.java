
package com.digitalstore.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class ProductImageService {

    private static final long MAX_SIZE = 5 * 1024 * 1024;

    private static final int MAX_DIMENSION = 5000;

    // Импортируемые изображения приводятся к разумному
    // размеру, чтобы каталог загрузок не разрастался.
    private static final int IMPORT_MAX_DIMENSION = 1600;

    private static final long MAX_IMPORT_SIZE = 20 * 1024 * 1024;

    private static final float IMPORT_JPEG_QUALITY = 0.9f;

    private static final String URL_PREFIX = "/uploads/products/";

    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "image/png",
            "image/jpeg",
            "image/webp"
    );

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

        if (contentType == null
                || !ALLOWED_CONTENT_TYPES.contains(contentType)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Допустимы только PNG, JPG и WebP"
            );
        }

        // Файл читается один раз.
        // Формат и размеры определяются по содержимому,
        // а не по расширению из запроса.

        byte[] content = file.getBytes();

        String extension = detectExtension(content);

        String filename = UUID.randomUUID() + extension;

        Files.write(
                uploadDirectory.resolve(filename),
                content
        );

        return URL_PREFIX + filename;
    }

    /**
     * Сохраняет изображение, полученное по ссылке при импорте.
     *
     * <p>Файл перекодируется в JPEG и уменьшается до
     * {@value #IMPORT_MAX_DIMENSION} px по большей стороне:
     * исходники из каталогов бывают очень тяжёлыми.</p>
     */
    public String saveImported(byte[] content) throws IOException {

        if (content == null || content.length == 0) {
            throw invalidImage();
        }

        if (content.length > MAX_IMPORT_SIZE) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Импортируемое изображение слишком большое"
            );
        }

        BufferedImage source;

        try (ByteArrayInputStream input =
                     new ByteArrayInputStream(content)) {
            source = ImageIO.read(input);
        }

        if (source == null) {
            throw invalidImage();
        }

        BufferedImage prepared = toOpaqueRgb(
                scaleDown(source, IMPORT_MAX_DIMENSION)
        );

        byte[] jpeg = writeJpeg(prepared, IMPORT_JPEG_QUALITY);

        String filename = UUID.randomUUID() + ".jpg";

        Files.write(uploadDirectory.resolve(filename), jpeg);

        return URL_PREFIX + filename;
    }

    // ==========================================
    // ПОДГОТОВКА ИМПОРТИРУЕМОГО ИЗОБРАЖЕНИЯ
    // ==========================================

    private static BufferedImage scaleDown(
            BufferedImage source,
            int maxDimension
    ) {

        int width = source.getWidth();
        int height = source.getHeight();

        int largest = Math.max(width, height);

        if (largest <= maxDimension) {
            return source;
        }

        double ratio = (double) maxDimension / largest;

        int targetWidth = Math.max(1, (int) Math.round(width * ratio));
        int targetHeight = Math.max(1, (int) Math.round(height * ratio));

        BufferedImage scaled = new BufferedImage(
                targetWidth,
                targetHeight,
                BufferedImage.TYPE_INT_RGB
        );

        Graphics2D graphics = scaled.createGraphics();

        try {
            graphics.setRenderingHint(
                    RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BILINEAR
            );
            graphics.setRenderingHint(
                    RenderingHints.KEY_RENDERING,
                    RenderingHints.VALUE_RENDER_QUALITY
            );
            graphics.setRenderingHint(
                    RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON
            );

            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, targetWidth, targetHeight);

            graphics.drawImage(
                    source,
                    0,
                    0,
                    targetWidth,
                    targetHeight,
                    null
            );

        } finally {
            graphics.dispose();
        }

        return scaled;
    }

    private static BufferedImage toOpaqueRgb(BufferedImage source) {

        if (source.getType() == BufferedImage.TYPE_INT_RGB) {
            return source;
        }

        BufferedImage rgb = new BufferedImage(
                source.getWidth(),
                source.getHeight(),
                BufferedImage.TYPE_INT_RGB
        );

        Graphics2D graphics = rgb.createGraphics();

        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, rgb.getWidth(), rgb.getHeight());
            graphics.drawImage(source, 0, 0, null);
        } finally {
            graphics.dispose();
        }

        return rgb;
    }

    private static byte[] writeJpeg(
            BufferedImage image,
            float quality
    ) throws IOException {

        Iterator<ImageWriter> writers =
                ImageIO.getImageWritersByFormatName("jpeg");

        if (!writers.hasNext()) {
            throw invalidImage();
        }

        ImageWriter writer = writers.next();

        ByteArrayOutputStream output = new ByteArrayOutputStream();

        try (ImageOutputStream imageOutput =
                     ImageIO.createImageOutputStream(output)) {

            writer.setOutput(imageOutput);

            ImageWriteParam params = writer.getDefaultWriteParam();

            if (params.canWriteCompressed()) {
                params.setCompressionMode(
                        ImageWriteParam.MODE_EXPLICIT
                );
                params.setCompressionQuality(quality);
            }

            writer.write(null, new IIOImage(image, null, null), params);

        } finally {
            writer.dispose();
        }

        return output.toByteArray();
    }

    /**
     * Удаляет ранее загруженное изображение товара.
     *
     * <p>Ошибки удаления не влияют на сохранение товара:
     * старый файл просто останется на диске.</p>
     */
    public void delete(String imageUrl) {

        if (imageUrl == null || !imageUrl.startsWith(URL_PREFIX)) {
            return;
        }

        String filename = imageUrl.substring(URL_PREFIX.length());

        // Защита от выхода за пределы каталога загрузок

        if (filename.isBlank()
                || filename.contains("/")
                || filename.contains("\\")) {
            return;
        }

        try {
            Files.deleteIfExists(uploadDirectory.resolve(filename));
        } catch (IOException ignored) {
            // Некритично: файл останется в каталоге загрузок
        }
    }

    // ==========================================
    // ОПРЕДЕЛЕНИЕ ФОРМАТА ИЗОБРАЖЕНИЯ
    // ==========================================

    private static String detectExtension(byte[] content)
            throws IOException {

        try (ByteArrayInputStream input =
                     new ByteArrayInputStream(content);
             ImageInputStream imageInput =
                     ImageIO.createImageInputStream(input)) {

            if (imageInput == null) {
                throw invalidImage();
            }

            Iterator<ImageReader> readers =
                    ImageIO.getImageReaders(imageInput);

            if (!readers.hasNext()) {
                throw invalidImage();
            }

            ImageReader reader = readers.next();

            try {
                reader.setInput(imageInput);

                int width = reader.getWidth(0);
                int height = reader.getHeight(0);

                if (width > MAX_DIMENSION
                        || height > MAX_DIMENSION) {
                    throw new ResponseStatusException(
                            HttpStatus.BAD_REQUEST,
                            "Слишком большое разрешение изображения"
                    );
                }

                return extensionFor(reader.getFormatName());

            } finally {
                reader.dispose();
            }
        }
    }

    private static String extensionFor(String formatName) {

        String normalized = formatName == null
                ? ""
                : formatName.toLowerCase(Locale.ROOT);

        return switch (normalized) {
            case "jpeg", "jpg" -> ".jpg";
            case "png" -> ".png";
            case "webp" -> ".webp";
            default -> throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Допустимы только PNG, JPG и WebP"
            );
        };
    }

    private static ResponseStatusException invalidImage() {

        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Не удалось распознать изображение"
        );
    }
}
