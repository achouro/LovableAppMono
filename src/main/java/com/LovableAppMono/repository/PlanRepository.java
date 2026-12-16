package com.LovableAppMono.repository;

import com.LovableAppMono.entity.Plan;
import com.LovableAppMono.entity.Subscription;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.Optional;

@Repository
public interface PlanRepository extends JpaRepository<Plan, Long> {
    Optional<Plan> findByStripePriceId(String id);

    Optional<Plan> findByActiveTrue();
}
