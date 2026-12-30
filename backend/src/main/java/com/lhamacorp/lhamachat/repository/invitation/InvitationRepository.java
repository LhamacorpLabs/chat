package com.lhamacorp.lhamachat.repository.invitation;

import com.lhamacorp.lhamachat.domain.invitation.Invitation;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface InvitationRepository extends MongoRepository<Invitation, String>, InvitationRepositoryCustom {

    Optional<Invitation> findByCode(String code);

    boolean existsByCode(String code);

    void deleteByChatId(String chatId);
}