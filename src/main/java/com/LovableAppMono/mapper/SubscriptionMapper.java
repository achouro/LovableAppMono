package com.LovableAppMono.mapper;

import com.LovableAppMono.dto.subscription.SubscriptionResponse;
import com.LovableAppMono.entity.Subscription;
import org.mapstruct.Mapper;

@Mapper(componentModel="spring")
public interface SubscriptionMapper {

    SubscriptionResponse subscriptiontoSubscriptionResponse(Subscription subscription);


}
