package com.lhamacorp.lhamachat.repository.chat;

import com.lhamacorp.lhamachat.domain.chat.Chat;
import com.lhamacorp.lhamachat.domain.chat.Member;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ChatRepository extends MongoRepository<Chat, String>, ChatRepositoryCustom {

    List<Chat> findByMembersContaining(Member userId);

}
