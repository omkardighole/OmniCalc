package com.mintues.conv.minutes_converter.service;

import com.mintues.conv.minutes_converter.config.FileConversionConfig;
import com.mintues.conv.minutes_converter.exception.FileConversionException;
import com.mintues.conv.minutes_converter.model.ConversionStatus;
import com.mintues.conv.minutes_converter.model.FileConversionRequest;
import com.mintues.conv.minutes_converter.model.FileConversionResponse;
import com.mintues.conv.minutes_converter.service.FileStorageService.StoredFile;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.image.AffineTransformOp;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import net.coobird.thumbnailator.Thumbnails;
import org.springframework.stereotype.Service;

/**
 * Handles image format conversion (JPG, PNG, WEBP, BMP, TIFF, GIF) plus resize,
 * compression quality, crop, rotate, flip, and honest compression reporting.
 */
@Service
public class ImageConversionService {

    private static final Set<String> SUPPORTED_TARGET_FORMATS = Set.of(
            "jpg", "png", "webp", "bmp", "tiff", "gif"
    );
    private static final int MAX_DIMENSION = 12_000;

    private final FileDetectionService detectionService;
    private final FileStorageService storageService;
    private final FileConversionConfig config;
    private final ExecutorService executorService;

    public ImageConversionService(
            FileDetectionService detectionService,
            FileStorageService storageService,
            FileConversionConfig config,
            ExecutorService fileConversionExecutor) {
        this.detectionService = detectionService;
        this.storageService = storageService;
        this.config = config;
        this.executorService = fileConversionExecutor;
    }

    public FileConversionResponse convert(FileConversionRequest request, String sessionId) {
        StoredFile sourceFile = storageService.getOwnedFile(request.getFileId(), sessionId);
        String targetFormat = detectionService.normalizeImageFormat(request.getTargetFormat());
        if (!SUPPORTED_TARGET_FORMATS.contains(targetFormat)) {
            throw new FileConversionException("Unsupported target image format: '" + request.getTargetFormat() + "'.");
        }

        int quality = request.getQuality() == null ? 85 : request.getQuality();
        if (quality < 10 || quality > 100) {
            throw new FileConversionException("Image quality must be between 10 and 100.");
        }

        Future<FileConversionResponse> task = executorService.submit(
                () -> executeConversion(sourceFile, request, targetFormat, quality, sessionId));

        try {
            return task.get(config.getConversionTimeoutSeconds(), TimeUnit.SECONDS);
        } catch (TimeoutException ex) {
            task.cancel(true);
            throw new FileConversionException("Image conversion timed out after "
                    + config.getConversionTimeoutSeconds() + " seconds.");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new FileConversionException("Image conversion was interrupted.", ex);
        } catch (ExecutionException ex) {
            if (ex.getCause() instanceof FileConversionException fce) {
                throw fce;
            }
            throw new FileConversionException("Failed to convert image: " + ex.getCause().getMessage(), ex.getCause());
        }
    }

    private FileConversionResponse executeConversion(
            StoredFile sourceFile,
            FileConversionRequest request,
            String targetFormat,
            int quality,
            String sessionId) throws IOException {
        BufferedImage working = ImageIO.read(sourceFile.path().toFile());
        if (working == null) {
            throw new FileConversionException("Source file could not be decoded as an image.");
        }

        // 1. Optional Crop
        working = applyCrop(working, request);

        // 2. Optional Rotate
        working = applyRotation(working, request.getRotateDegrees());

        // 3. Optional Flip
        working = applyFlip(working, request.getFlipMode());

        // 4. Optional Resize
        working = applyResize(working, request);

        // 5. Strip alpha onto white canvas for formats that don't support transparency
        if ("jpg".equals(targetFormat) || "bmp".equals(targetFormat)) {
            working = ensureRgbOpaque(working);
        }

        String outputFilename = replaceExtension(sourceFile.originalFilename(), targetFormat);
        Path outputPath = storageService.allocateOutputPath(sessionId, outputFilename);

        writeImage(working, targetFormat, quality, outputPath);

        StoredFile generated = storageService.registerGeneratedFile(
                sessionId,
                outputFilename,
                targetFormat,
                detectionService.getMimeType(targetFormat),
                outputPath);

        long originalSize = sourceFile.sizeBytes();
        long convertedSize = generated.sizeBytes();
        long savedBytes = originalSize - convertedSize;
        boolean smaller = convertedSize < originalSize;
        double compressionPct = originalSize > 0
                ? Math.round(((double) Math.abs(savedBytes) / originalSize) * 1000.0) / 10.0
                : 0.0;

        String message = smaller
                ? String.format(Locale.ROOT, "Converted to %s and saved %.1f%% (%s smaller).",
                        targetFormat.toUpperCase(Locale.ROOT), compressionPct, FileDetectionService.formatSize(savedBytes))
                : String.format(Locale.ROOT, "Converted to %s (%s; output is not smaller than original).",
                        targetFormat.toUpperCase(Locale.ROOT), FileDetectionService.formatSize(convertedSize));

        return new FileConversionResponse(
                ConversionStatus.COMPLETED,
                sourceFile.fileId(),
                generated.fileId(),
                generated.originalFilename(),
                "/api/files/download/" + generated.fileId(),
                "/api/files/preview/" + generated.fileId(),
                originalSize,
                convertedSize,
                Math.max(savedBytes, 0),
                smaller ? compressionPct : 0.0,
                smaller,
                working.getWidth(),
                working.getHeight(),
                message);
    }

    private BufferedImage applyCrop(BufferedImage image, FileConversionRequest req) {
        if (req.getCropWidth() == null && req.getCropHeight() == null) {
            return image;
        }
        int x = req.getCropX() == null ? 0 : req.getCropX();
        int y = req.getCropY() == null ? 0 : req.getCropY();
        int w = req.getCropWidth() == null ? image.getWidth() - x : req.getCropWidth();
        int h = req.getCropHeight() == null ? image.getHeight() - y : req.getCropHeight();

        if (x < 0 || y < 0 || w <= 0 || h <= 0 || x + w > image.getWidth() || y + h > image.getHeight()) {
            throw new FileConversionException(String.format(
                    "Crop region (%d, %d, %dx%d) exceeds image bounds (%dx%d).",
                    x, y, w, h, image.getWidth(), image.getHeight()));
        }
        return image.getSubimage(x, y, w, h);
    }

    private BufferedImage applyRotation(BufferedImage image, Integer degreesObj) throws IOException {
        int degrees = degreesObj == null ? 0 : degreesObj;
        if (degrees == 0) {
            return image;
        }
        if (degrees != 90 && degrees != 180 && degrees != 270) {
            throw new FileConversionException("Rotation must be 0, 90, 180, or 270 degrees.");
        }
        return Thumbnails.of(image).scale(1.0).rotate(degrees).asBufferedImage();
    }

    private BufferedImage applyFlip(BufferedImage image, String flipMode) {
        if (flipMode == null || flipMode.isBlank() || "NONE".equalsIgnoreCase(flipMode)) {
            return image;
        }
        AffineTransform tx;
        if ("HORIZONTAL".equalsIgnoreCase(flipMode)) {
            tx = AffineTransform.getScaleInstance(-1, 1);
            tx.translate(-image.getWidth(), 0);
        } else if ("VERTICAL".equalsIgnoreCase(flipMode)) {
            tx = AffineTransform.getScaleInstance(1, -1);
            tx.translate(0, -image.getHeight());
        } else {
            throw new FileConversionException("Unsupported flip mode: " + flipMode);
        }
        AffineTransformOp op = new AffineTransformOp(tx, AffineTransformOp.TYPE_NEAREST_NEIGHBOR);
        BufferedImage target = new BufferedImage(image.getWidth(), image.getHeight(),
                image.getType() == BufferedImage.TYPE_CUSTOM ? BufferedImage.TYPE_INT_ARGB : image.getType());
        return op.filter(image, target);
    }

    private BufferedImage applyResize(BufferedImage image, FileConversionRequest req) throws IOException {
        Integer targetW = req.getWidth();
        Integer targetH = req.getHeight();
        if (targetW == null && targetH == null) {
            return image;
        }
        if ((targetW != null && (targetW <= 0 || targetW > MAX_DIMENSION))
                || (targetH != null && (targetH <= 0 || targetH > MAX_DIMENSION))) {
            throw new FileConversionException("Target dimensions must be between 1 and " + MAX_DIMENSION + " px.");
        }

        if (req.isMaintainAspectRatio()) {
            int w = targetW != null ? targetW : targetH;
            int h = targetH != null ? targetH : targetW;
            if (targetW != null && targetH == null) {
                return Thumbnails.of(image).width(w).asBufferedImage();
            }
            if (targetH != null && targetW == null) {
                return Thumbnails.of(image).height(h).asBufferedImage();
            }
            return Thumbnails.of(image).size(w, h).keepAspectRatio(true).asBufferedImage();
        }

        int finalW = targetW != null ? targetW : image.getWidth();
        int finalH = targetH != null ? targetH : image.getHeight();
        return Thumbnails.of(image).forceSize(finalW, finalH).asBufferedImage();
    }

    private BufferedImage ensureRgbOpaque(BufferedImage source) {
        if (source.getType() == BufferedImage.TYPE_INT_RGB) {
            return source;
        }
        BufferedImage rgb = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = rgb.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, source.getWidth(), source.getHeight());
        g.drawImage(source, 0, 0, null);
        g.dispose();
        return rgb;
    }

    private void writeImage(BufferedImage image, String format, int quality, Path outputPath) throws IOException {
        if ("jpg".equals(format)) {
            Thumbnails.of(image)
                    .scale(1.0)
                    .outputFormat("jpg")
                    .outputQuality(quality / 100.0)
                    .toFile(outputPath.toFile());
            return;
        }

        if ("webp".equals(format)) {
            Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("webp");
            if (!writers.hasNext()) {
                throw new FileConversionException("WebP encoder is unavailable on this runtime.");
            }
            ImageWriter writer = writers.next();
            try (ImageOutputStream ios = ImageIO.createImageOutputStream(outputPath.toFile())) {
                writer.setOutput(ios);
                ImageWriteParam writeParam = writer.getDefaultWriteParam();
                if (writeParam.canWriteCompressed()) {
                    writeParam.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                    String[] types = writeParam.getCompressionTypes();
                    if (types != null && types.length > 0) {
                        writeParam.setCompressionType(types[0]);
                    }
                    writeParam.setCompressionQuality(quality / 100.0f);
                }
                writer.write(null, new IIOImage(image, null, null), writeParam);
            } finally {
                writer.dispose();
            }
            return;
        }

        boolean written = ImageIO.write(image, format, outputPath.toFile());
        if (!written) {
            throw new FileConversionException("No ImageIO writer found for format: " + format);
        }
    }

    private String replaceExtension(String originalFilename, String newExt) {
        int idx = originalFilename.lastIndexOf('.');
        String base = idx > 0 ? originalFilename.substring(0, idx) : originalFilename;
        return base + "_converted." + newExt;
    }
}
