package com.livestock;

import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface LivestockRepository extends MongoRepository<Livestock, String> {
    List<Livestock> findByPhotoUrlsContaining(String photoUrl);
}
