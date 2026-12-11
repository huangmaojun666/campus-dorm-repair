package org.campusrepair.common.api;

import java.util.List;

public final class CommonDtos {

    private CommonDtos() {
    }

    public record ApiError(
        String code,
        String message,
        List<FieldError> fieldErrors
    ) {
    }

    public record FieldError(
        String field,
        String message
    ) {
    }
}
