package com.lhamacorp.lhamachat.repository.message;

import com.lhamacorp.lhamachat.domain.message.ReactMessage;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ReactMessageRepository extends MongoRepository<ReactMessage, String> {

    void deleteByMessageIdAndUserId(String messageId, String userId);

    void deleteByChatId(String chatId);

    List<ReactMessage> findAllByChatIdAndMessageId(String chatId, String messageId);

    List<ReactMessage> findAllByChatId(String chatId);

    List<ReactMessage> findAllByChatIdAndMessageIdGreaterThanEqual(String chatId, String messageId);

    Optional<ReactMessage> findByChatIdAndMessageIdAndUserId(String chatId, String messageId, String userId);

}
