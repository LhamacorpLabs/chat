package com.lhamacorp.lhamachat.repository;

import com.lhamacorp.lhamachat.domain.image.Image;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ImageRepository extends MongoRepository<Image, String> {
}
