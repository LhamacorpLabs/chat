package com.lhamacorp.lhamachat.repository.push;

import com.lhamacorp.lhamachat.domain.push.PushSubscription;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface PushSubscriptionRepository extends MongoRepository<PushSubscription, String> {

    List<PushSubscription> findByUserIdIn(Collection<String> userIds);

}
