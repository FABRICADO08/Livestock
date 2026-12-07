package com.livestock;

import com.mongodb.client.gridfs.model.GridFSFile;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Locale;
import java.util.Optional;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.springframework.context.annotation.Profile;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.gridfs.GridFsResource;
import org.springframework.data.mongodb.gridfs.GridFsTemplate;
import org.springframework.stereotype.Component;

/** Mongo GridFS adapter retained only while the legacy Mongo runtime is active. */
@Component
@Profile("!neon")
public class MongoGridFsAnimalPhotoStorage implements AnimalPhotoStorage {

    private final GridFsTemplate gridFsTemplate;

    public MongoGridFsAnimalPhotoStorage(GridFsTemplate gridFsTemplate) {
        this.gridFsTemplate = gridFsTemplate;
    }

    @Override
    public String store(String livestockId, byte[] imageBytes, String contentType, String createdByEmail)
            throws IOException {
        Document metadata = new Document("livestock_id", livestockId)
                .append("created_by_email", createdByEmail);
        try (ByteArrayInputStream input = new ByteArrayInputStream(imageBytes)) {
            ObjectId id = gridFsTemplate.store(input, "livestock-photo", contentType, metadata);
            return id.toString();
        }
    }

    @Override
    public Optional<StoredAnimalPhoto> findById(String photoId) throws IOException {
        if (!ObjectId.isValid(photoId)) {
            return Optional.empty();
        }
        GridFSFile file = gridFsTemplate.findOne(new Query(Criteria.where("_id").is(new ObjectId(photoId))));
        if (file == null) {
            return Optional.empty();
        }
        GridFsResource resource = gridFsTemplate.getResource(file);
        String contentType = file.getMetadata() != null && file.getMetadata().containsKey("_contentType")
                ? String.valueOf(file.getMetadata().get("_contentType")) : "image/jpeg";
        return Optional.of(new StoredAnimalPhoto(
                resource.getInputStream().readAllBytes(),
                contentType.toLowerCase(Locale.ROOT)));
    }

    @Override
    public void delete(String photoId) {
        if (ObjectId.isValid(photoId)) {
            gridFsTemplate.delete(new Query(Criteria.where("_id").is(new ObjectId(photoId))));
        }
    }
}
