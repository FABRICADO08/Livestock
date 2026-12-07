package com.livestock;

import com.livestock.persistence.entity.AnimalPhotoEntity;
import com.livestock.persistence.repository.AnimalPhotoJpaRepository;
import java.io.IOException;
import java.util.Date;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** PostgreSQL photo adapter used after the Neon profile is enabled. */
@Component
@Profile("neon")
public class JpaAnimalPhotoStorage implements AnimalPhotoStorage {

    private final AnimalPhotoJpaRepository repository;

    public JpaAnimalPhotoStorage(AnimalPhotoJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public String store(String livestockId, byte[] imageBytes, String contentType, String createdByEmail) {
        AnimalPhotoEntity photo = new AnimalPhotoEntity();
        photo.setLivestockId(livestockId);
        photo.setImageData(imageBytes);
        photo.setContentType(contentType);
        photo.setFileName("livestock-photo");
        photo.setCreatedByEmail(createdByEmail);
        photo.setCreatedAt(new Date());
        return repository.save(photo).getId();
    }

    @Override
    public Optional<StoredAnimalPhoto> findById(String photoId) {
        return repository.findById(photoId)
                .map(photo -> new StoredAnimalPhoto(photo.getImageData(), photo.getContentType()));
    }

    @Override
    public void delete(String photoId) {
        repository.deleteById(photoId);
    }
}
