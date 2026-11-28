package com.lhamacorp.lhamachat.repository.message;

import com.lhamacorp.lhamachat.domain.message.FavoriteMessage;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface FavoriteMessageRepository extends MongoRepository<FavoriteMessage, String> {

    boolean existsByMessageIdAndUserId(String messageId, String userId);

    void deleteByMessageIdAndUserId(String messageId, String userId);

    void deleteByChatId(String chatId);

    List<FavoriteMessage> findAllByChatIdAndUserId(String chatId, String userId);

}
