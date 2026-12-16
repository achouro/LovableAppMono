package com.LovableAppMono.mapper;

import com.LovableAppMono.dto.auth.SignupRequest;
import com.LovableAppMono.dto.auth.UserProfileResponse;
import com.LovableAppMono.entity.User;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;


@Mapper(componentModel = "spring")
public interface UserMapper {

    @Mapping(source="username", target="email")
    User toEntity(SignupRequest signupRequest);

    @Mapping(source="email", target="username")
    UserProfileResponse toUserProfileResponse(User user);

}
