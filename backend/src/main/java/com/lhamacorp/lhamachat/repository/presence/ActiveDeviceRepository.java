package com.lhamacorp.lhamachat.repository.presence;

import com.lhamacorp.lhamachat.domain.presence.ActiveDevice;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

@Repository
public interface ActiveDeviceRepository extends MongoRepository<ActiveDevice, String> {

    List<ActiveDevice> findByUserIdInAndActiveAtGreaterThan(Collection<String> userIds, Instant since);
}
