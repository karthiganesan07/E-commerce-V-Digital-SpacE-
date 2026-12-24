package in.pandac.ecommerce.returns;

import in.pandac.ecommerce.exception.BusinessException;
import jakarta.persistence.EntityNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Safely validates and persists customer return evidence photos (JPEG, PNG, WebP)
 * outside web roots, verifying magic bytes and enforcing filename/path safety.
 */
@Service
@Slf4j
public class ReturnEvidenceStorageService {

    private static final long DEFAULT_MAX_BYTES = 5L * 1024L * 1024L;
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp");
    private static final Pattern SAFE_FILENAME = Pattern.compile("^[A-Za-z0-9_-]+\\.(?:jpg|jpeg|png|webp)$");

    private final Path storageRoot;
    private final long maxFileBytes;

    public ReturnEvidenceStorageService() {
        this("E:/ecommerce-uploads/returns", DEFAULT_MAX_BYTES);
    }

    @Autowired
    public ReturnEvidenceStorageService(
            @Value("${app.returns.evidence-dir:E:/ecommerce-uploads/returns}") String storageDir,
            @Value("${app.returns.max-evidence-bytes:5242880}") long maxFileBytes
    ) {
        this.storageRoot = Paths.get(storageDir).toAbsolutePath().normalize();
        this.maxFileBytes = maxFileBytes > 0 ? maxFileBytes : DEFAULT_MAX_BYTES;
    }

    public ReturnDtos.EvidenceUploadResponse store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("Evidence file cannot be empty.");
        }
        if (file.getSize() > maxFileBytes) {
            throw new BusinessException("Evidence image must not exceed " + (maxFileBytes / (1024 * 1024)) + " MB.");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new BusinessException("Unable to read uploaded evidence file.");
        }
        String detectedExt = detectAllowedImageExtension(bytes);
        if (detectedExt == null) {
            throw new BusinessException("Only valid JPEG, PNG, or WebP images are permitted for return evidence.");
        }

        String originalExt = extractExtension(file.getOriginalFilename());
        if (originalExt != null && !ALLOWED_EXTENSIONS.contains(originalExt)) {
            throw new BusinessException("Unsupported file extension for return evidence.");
        }

        String filename = "rma-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16) + "." + detectedExt;
        try {
            Files.createDirectories(storageRoot);
            Path target = storageRoot.resolve(filename).normalize();
            if (!target.startsWith(storageRoot)) {
                throw new BusinessException("Invalid storage destination.");
            }
            Files.write(target, bytes);
            return new ReturnDtos.EvidenceUploadResponse(
                    filename,
                    "/api/v1/returns/evidence/" + filename,
                    bytes.length
            );
        } catch (IOException ex) {
            log.warn("Failed to persist return evidence file: {}", ex.getMessage());
            throw new BusinessException("Could not save return evidence file.");
        }
    }

    public LoadedEvidence load(String filename) {
        if (filename == null || !SAFE_FILENAME.matcher(filename).matches()) {
            throw new BusinessException("Invalid return evidence filename.");
        }
        Path target = storageRoot.resolve(filename).normalize();
        if (!target.startsWith(storageRoot) || !Files.isRegularFile(target)) {
            throw new EntityNotFoundException("Return evidence file not found: " + filename);
        }
        try {
            byte[] bytes = Files.readAllBytes(target);
            MediaType mt = mediaTypeForFilename(filename);
            return new LoadedEvidence(new ByteArrayResource(bytes), mt);
        } catch (IOException ex) {
            throw new BusinessException("Unable to read return evidence file.");
        }
    }

    static String detectAllowedImageExtension(byte[] bytes) {
        if (bytes == null || bytes.length < 12) {
            return null;
        }
        // JPEG: FF D8 FF
        if ((bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF) {
            return "jpg";
        }
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if ((bytes[0] & 0xFF) == 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47
                && bytes[4] == 0x0D && bytes[5] == 0x0A && bytes[6] == 0x1A && bytes[7] == 0x0A) {
            return "png";
        }
        // WebP: RIFF....WEBP
        if (bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return "webp";
        }
        return null;
    }

    private String extractExtension(String filename) {
        if (filename == null) return null;
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) return null;
        return filename.substring(dot + 1).trim().toLowerCase(Locale.ROOT);
    }

    private MediaType mediaTypeForFilename(String filename) {
        String lower = filename.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".png")) return MediaType.IMAGE_PNG;
        if (lower.endsWith(".webp")) return MediaType.parseMediaType("image/webp");
        return MediaType.IMAGE_JPEG;
    }

    public record LoadedEvidence(Resource resource, MediaType mediaType) {}
}
