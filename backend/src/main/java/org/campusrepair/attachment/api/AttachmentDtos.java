package org.campusrepair.attachment.api;

import java.util.UUID;
import org.campusrepair.attachment.domain.AttachmentPurpose;
import org.campusrepair.attachment.domain.AttachmentVisibility;

public final class AttachmentDtos {

    private AttachmentDtos() {
    }

    public record AttachmentUploadResponse(
        String uploadRef,
        AttachmentPurpose purpose,
        String mediaType,
        Long byteCount
    ) {
    }

    public record AttachmentSummary(
        UUID attachmentId,
        AttachmentPurpose purpose,
        AttachmentVisibility visibility,
        String mediaType,
        Long byteCount
    ) {
    }
}
