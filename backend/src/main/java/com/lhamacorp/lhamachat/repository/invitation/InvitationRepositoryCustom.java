package com.lhamacorp.lhamachat.repository.invitation;

import com.lhamacorp.lhamachat.domain.invitation.Invitation;

import java.util.Optional;

public interface InvitationRepositoryCustom {

    /** Marks an active invitation as used by this user. Empty if it is not active (anymore). */
    Optional<Invitation> claim(String code, String userId);
}
