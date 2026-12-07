package com.livestock;

import com.mongodb.client.gridfs.model.GridFSFile;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.bson.types.ObjectId;
import jakarta.servlet.http.HttpSession;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.gridfs.GridFsResource;
import org.springframework.data.mongodb.gridfs.GridFsTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/**
 * Animal photo uploads stored in MongoDB GridFS. Photos belong to a livestock
 * record: only the record owner (or an admin) can add or remove them. Photos
 * are visible to owners/admins and to signed-in users for active marketplace listings.
 */
@RestController
@RequestMapping("/api/livestock")
public class PhotoController {

    private static final long MAX_PHOTO_BYTES = 5L * 1024 * 1024; // 5 MB
    private static final int MAX_PHOTOS_PER_ANIMAL = 5;
    private static final Map<String, MediaType> ALLOWED_TYPES = Map.of(
            "image/jpeg", MediaType.IMAGE_JPEG,
            "image/png", MediaType.IMAGE_PNG,
            "image/webp", MediaType.valueOf("image/webp"),
            "image/gif", MediaType.IMAGE_GIF);

    private final GridFsTemplate gridFsTemplate;
    private final LivestockRepository livestockRepository;
    private final AuthSupport auth;

    public PhotoController(GridFsTemplate gridFsTemplate,
                           LivestockRepository livestockRepository,
                           AuthSupport auth) {
        this.gridFsTemplate = gridFsTemplate;
        this.livestockRepository = livestockRepository;
        this.auth = auth;
    }

    @PostMapping("/{id}/photos")
    public Map<String, Object> upload(@PathVariable("id") String id,
                                      @RequestParam("file") MultipartFile file,
                                      HttpSession session) throws IOException {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        Livestock animal = requireOwnedAnimal(id, session, email);

        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Please choose an image file to upload");
        }
        if (file.getSize() > MAX_PHOTO_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Photos must be 5 MB or smaller");
        }
        byte[] imageBytes = file.getBytes();
        String contentType = detectImageType(imageBytes);
        if (contentType == null || !ALLOWED_TYPES.containsKey(contentType)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The uploaded file is not a supported JPEG, PNG, WebP or GIF image");
        }
        List<String> photos = photoUrls(animal);
        if (photos.size() >= MAX_PHOTOS_PER_ANIMAL) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "An animal can have at most " + MAX_PHOTOS_PER_ANIMAL + " photos - remove one first");
        }

        Object photoId;
        try (ByteArrayInputStream data = new ByteArrayInputStream(imageBytes)) {
            // Never trust a user-supplied filename or MIME type when storing uploads.
            photoId = gridFsTemplate.store(data, "livestock-photo", contentType);
        }
        photos.add("/api/livestock/photos/" + photoId.toString());
        animal.setPhotoUrls(photos);
        livestockRepository.save(animal);

        return Map.of("status", "success",
                "photo_urls", photos,
                "message", "Photo uploaded");
    }

    @GetMapping("/photos/{photoId}")
    public ResponseEntity<byte[]> download(@PathVariable("photoId") String photoId, HttpSession session)
            throws IOException {
        auth.requireEmail(session);
        if (!ObjectId.isValid(photoId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Photo not found");
        }
        GridFSFile file = gridFsTemplate.findOne(new Query(Criteria.where("_id").is(new ObjectId(photoId))));
        if (file == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Photo not found");
        }
        Livestock animal = livestockRepository.findAll().stream()
                .filter(candidate -> candidate.getPhotoUrls() != null
                        && candidate.getPhotoUrls().stream().anyMatch(url -> url != null && url.endsWith("/" + photoId)))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Photo not found"));
        String role = auth.currentUserRole(session);
        String ownerEmail = animal.getCreatedByEmail() != null
                ? animal.getCreatedByEmail() : animal.getCreatedBy();
        boolean owner = ownerEmail != null && ownerEmail.equalsIgnoreCase(auth.requireEmail(session));
        boolean publicListing = (animal.getStatus() == null || "ACTIVE".equalsIgnoreCase(animal.getStatus()))
                && (animal.getForSale() == null || Boolean.TRUE.equals(animal.getForSale()));
        if (!"ADMIN".equalsIgnoreCase(role) && !owner && !publicListing) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot access photos for this private animal");
        }
        GridFsResource resource = gridFsTemplate.getResource(file);
        String contentType = file.getMetadata() != null && file.getMetadata().containsKey("_contentType")
                ? String.valueOf(file.getMetadata().get("_contentType")) : "image/jpeg";
        MediaType mediaType = ALLOWED_TYPES.getOrDefault(contentType.toLowerCase(Locale.ROOT),
                MediaType.APPLICATION_OCTET_STREAM);
        return ResponseEntity.ok()
                .contentType(mediaType)
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Disposition", "inline")
                .contentLength(resource.contentLength())
                .body(resource.getInputStream().readAllBytes());
    }

    @DeleteMapping("/{id}/photos/{photoId}")
    public Map<String, Object> delete(@PathVariable("id") String id,
                                      @PathVariable("photoId") String photoId,
                                      HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        Livestock animal = requireOwnedAnimal(id, session, email);

        String url = "/api/livestock/photos/" + photoId;
        List<String> photos = new ArrayList<>(photoUrls(animal));
        if (!photos.remove(url)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "This photo does not belong to the animal");
        }
        animal.setPhotoUrls(photos);
        livestockRepository.save(animal);
        if (ObjectId.isValid(photoId)) {
            gridFsTemplate.delete(new Query(Criteria.where("_id").is(new ObjectId(photoId))));
        }
        return Map.of("status", "success", "photo_urls", photos, "message", "Photo removed");
    }


    private String detectImageType(byte[] bytes) {
        if (bytes == null) {
            return null;
        }
        if (bytes.length >= 3
                && (bytes[0] & 0xff) == 0xff
                && (bytes[1] & 0xff) == 0xd8
                && (bytes[2] & 0xff) == 0xff) {
            return "image/jpeg";
        }
        byte[] png = {(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a};
        if (bytes.length >= png.length) {
            boolean matches = true;
            for (int i = 0; i < png.length; i++) {
                if (bytes[i] != png[i]) {
                    matches = false;
                    break;
                }
            }
            if (matches) {
                return "image/png";
            }
        }
        if (bytes.length >= 6) {
            String signature = new String(bytes, 0, 6, StandardCharsets.US_ASCII);
            if ("GIF87a".equals(signature) || "GIF89a".equals(signature)) {
                return "image/gif";
            }
        }
        if (bytes.length >= 12
                && "RIFF".equals(new String(bytes, 0, 4, StandardCharsets.US_ASCII))
                && "WEBP".equals(new String(bytes, 8, 4, StandardCharsets.US_ASCII))) {
            return "image/webp";
        }
        return null;
    }

    private List<String> photoUrls(Livestock animal) {
        List<String> photos = animal.getPhotoUrls();
        return photos == null ? new ArrayList<>() : new ArrayList<>(photos);
    }

    private void requireNonBuyer(HttpSession session) {
        if ("BUYER".equalsIgnoreCase(auth.currentUserRole(session))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Buyers cannot manage animal photos");
        }
    }

    private Livestock requireOwnedAnimal(String id, HttpSession session, String email) {
        Optional<Livestock> found = livestockRepository.findById(id);
        if (found.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Animal not found");
        }
        Livestock animal = found.get();
        String role = auth.currentUserRole(session);
        String ownerEmail = animal.getCreatedByEmail() != null ? animal.getCreatedByEmail() : animal.getCreatedBy();
        if (!"ADMIN".equalsIgnoreCase(role)
                && (ownerEmail == null || !ownerEmail.equalsIgnoreCase(email))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "You can only manage photos for your own animals");
        }
        return animal;
    }
}
