package com.platform.inventory.common.error;

import org.springframework.http.HttpStatus;

public class ResourceNotFoundException extends ApiException {

    public ResourceNotFoundException(String resourceName, Object identifier) {
        super(
                HttpStatus.NOT_FOUND,
                "resource-not-found",
                resourceName + " Not Found",
                resourceName + " was not found for identifier: " + identifier
        );
    }
}
