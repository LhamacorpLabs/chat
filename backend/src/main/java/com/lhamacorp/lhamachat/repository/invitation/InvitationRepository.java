package com.lhamacorp.lhamachat.repository.invitation;

import com.lhamacorp.lhamachat.domain.invitation.Invitation;
import com.lhamacorp.lhamachat.domain.invitation.InvitationStatus;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface InvitationRepository extends MongoRepository<Invitation, String>, InvitationRepositoryCustom {

    Optional<Invitation> findByCode(String code);

    List<Invitation> findByChatIdAndStatus(String chatId, InvitationStatus status);

    boolean existsByCode(String code);

    void deleteByChatId(String chatId);
}