package com.lhamacorp.lhamachat.repository;

import com.lhamacorp.lhamachat.domain.InvitationCode;
import com.lhamacorp.lhamachat.domain.InvitationStatus;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface InvitationCodeRepository extends MongoRepository<InvitationCode, String> {

    /**
     * Find invitation code by the actual code string
     */
    Optional<InvitationCode> findByCode(String code);

    /**
     * Find all active invitation codes for a specific chat
     */
    List<InvitationCode> findByChatIdAndStatus(String chatId, InvitationStatus status);

    /**
     * Check if a code already exists (for uniqueness validation)
     */
    boolean existsByCode(String code);
}