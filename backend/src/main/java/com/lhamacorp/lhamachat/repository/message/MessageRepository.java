package com.lhamacorp.lhamachat.repository.message;

import com.lhamacorp.lhamachat.domain.message.Message;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

@Repository
public interface MessageRepository extends MongoRepository<Message, String> {

    List<Message> findByChatIdOrderByIdDesc(String chatId, Pageable pageable);

    List<Message> findByChatIdAndIdLessThanOrderByIdDesc(String chatId, String beforeId, Pageable pageable);

    List<Message> findByChatIdAndIdGreaterThanOrderByIdAsc(String chatId, String afterId, Pageable pageable);

    List<Message> findByChatIdAndCreatedAtLessThanOrderByCreatedAtDescIdDesc(String chatId, Instant before, Pageable pageable);

    List<Message> findByChatIdAndCreatedAtGreaterThanOrderByCreatedAtAscIdAsc(String chatId, Instant after, Pageable pageable);

    Stream<Message> streamByChatId(String chatId);

    Stream<Message> streamAllByOrderByIdAsc();

    void deleteByChatId(String chatId);

}
