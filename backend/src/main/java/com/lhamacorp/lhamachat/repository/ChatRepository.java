package com.lhamacorp.lhamachat.repository;

import com.lhamacorp.lhamachat.domain.Chat;
import com.lhamacorp.lhamachat.domain.Member;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ChatRepository extends MongoRepository<Chat, String> {

    List<Chat> findByMembersContaining(Member userId);

}
