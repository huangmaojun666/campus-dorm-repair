package org.campusrepair.attachment.api;

import java.util.UUID;
import org.campusrepair.attachment.api.AttachmentDtos.AttachmentUploadResponse;
import org.campusrepair.attachment.domain.AttachmentPurpose;
import org.campusrepair.common.api.NotImplementedException;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
public class AttachmentController {

    @PostMapping(path = "/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<AttachmentUploadResponse> uploadAttachment(
        @RequestPart("file") MultipartFile file,
        @RequestParam("purpose") AttachmentPurpose purpose
    ) {
        AttachmentUploadValidation.validate(file);
        throw new NotImplementedException();
    }

    @GetMapping("/attachments/{attachmentId}")
    public ResponseEntity<Resource> downloadAttachment(@PathVariable("attachmentId") UUID attachmentId) {
        throw new NotImplementedException();
    }
}
