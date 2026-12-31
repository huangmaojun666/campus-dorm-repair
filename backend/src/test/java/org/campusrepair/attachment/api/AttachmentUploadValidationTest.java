package org.campusrepair.attachment.api;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import javax.imageio.ImageIO;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;

class AttachmentUploadValidationTest {
    @ParameterizedTest
    @ValueSource(strings = {"jpeg", "png"})
    void acceptsDecodablePhotoAndRejectsTruncatedOrMislabeledFile(String format) throws Exception {
        var output = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2100, 20, BufferedImage.TYPE_INT_RGB), format, output);
        byte[] data = output.toByteArray();
        String type = "image/" + format;
        AttachmentUploadValidation.validate(new MockMultipartFile("file", "photo", type, data));
        for (int length : new int[]{10, data.length - 8}) {
            var bad = new MockMultipartFile("file", "photo", type, Arrays.copyOf(data, length));
            assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> AttachmentUploadValidation.validate(bad)).getStatusCode().value());
        }
        String other = format.equals("png") ? "image/jpeg" : "image/png";
        assertThrows(ResponseStatusException.class, () -> AttachmentUploadValidation.validate(
            new MockMultipartFile("file", "photo", other, data)));
    }
}
