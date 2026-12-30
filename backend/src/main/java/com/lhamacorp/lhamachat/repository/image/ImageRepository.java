package com.lhamacorp.lhamachat.repository.image;

import com.lhamacorp.lhamachat.domain.image.Image;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ImageRepository extends MongoRepository<Image, String>, ImageRepositoryCustom {

    List<Image> findByChatIdAndMessageId(String chatId, String messageId);

    void deleteByChatId(String chatId);

}
