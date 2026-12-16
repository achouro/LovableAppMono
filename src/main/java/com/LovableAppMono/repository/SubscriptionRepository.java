package com.LovableAppMono.repository;

import com.LovableAppMono.entity.Subscription;
import com.LovableAppMono.enums.SubscriptionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.Set;

public interface SubscriptionRepository extends JpaRepository<Subscription, Long> {

    Optional<Subscription> findByStripeSubscriptionId(String gatewaySubscriptionId);

    @Query("""
        SELECT s FROM Subscription s
        WHERE s.user.id = :userId
          AND s.status IN :statusSet
        """)
    Optional<Subscription> findByUserIdAndStatusIn( @Param("userId") Long userId, @Param("statusSet") Set<SubscriptionStatus> statusSet);

    boolean existsByStripeSubscriptionId(String subscriptionId);
}
