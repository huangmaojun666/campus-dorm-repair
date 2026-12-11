package org.campusrepair.attachment.api;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

final class AttachmentUploadValidation {

    private static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final byte[] JPEG = {(byte) 0xff, (byte) 0xd8, (byte) 0xff};
    private static final byte[] PNG = {(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a};

    private AttachmentUploadValidation() {
    }

    static void validate(MultipartFile file) {
        if (file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Photo is required.");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "Photo exceeds 5 MiB.");
        }

        byte[] expected;
        if (MediaType.IMAGE_JPEG_VALUE.equals(file.getContentType())) {
            expected = JPEG;
        } else if (MediaType.IMAGE_PNG_VALUE.equals(file.getContentType())) {
            expected = PNG;
        } else {
            throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Only JPEG and PNG photos are supported.");
        }

        try (InputStream input = file.getInputStream()) {
            if (!Arrays.equals(input.readNBytes(expected.length), expected)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Photo signature does not match the declared type.");
            }
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Could not read the photo.", exception);
        }
    }
}
