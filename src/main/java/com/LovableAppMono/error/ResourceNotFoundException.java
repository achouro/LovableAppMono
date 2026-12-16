package com.LovableAppMono.error;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Getter
@RequiredArgsConstructor
@FieldDefaults(makeFinal = true, level = AccessLevel.PRIVATE)
public class ResourceNotFoundException extends RuntimeException{

    String resourceName;
    String resourceId;

    @Override
    public String getMessage() {
        return "%s not found with ID: %s".formatted(resourceName, resourceId);
    }
}
