package com.livestock;

import java.io.IOException;
import java.util.Optional;

/** Storage boundary for animal images; backend can be switched without changing API behavior. */
public interface AnimalPhotoStorage {

    String store(String livestockId, byte[] imageBytes, String contentType, String createdByEmail) throws IOException;

    Optional<StoredAnimalPhoto> findById(String photoId) throws IOException;

    void delete(String photoId);

    record StoredAnimalPhoto(byte[] imageBytes, String contentType) {
    }
}
