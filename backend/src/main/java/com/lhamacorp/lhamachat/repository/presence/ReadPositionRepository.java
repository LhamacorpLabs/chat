package com.lhamacorp.lhamachat.repository.presence;

import com.lhamacorp.lhamachat.domain.presence.ReadPosition;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ReadPositionRepository extends MongoRepository<ReadPosition, String>, ReadPositionRepositoryCustom {

    void deleteByChatId(String chatId);
}
