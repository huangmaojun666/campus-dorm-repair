package org.campusrepair.attachment.persistence;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.campusrepair.attachment.api.AttachmentDtos.AttachmentUploadResponse;
import org.campusrepair.attachment.domain.AttachmentPurpose;
import org.campusrepair.repair.api.RepairFailure;
import org.campusrepair.repair.persistence.RepairAccounts;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.web.multipart.MultipartFile;

@Repository
public class PhotoStore {
    private final JdbcTemplate db;
    private final RepairAccounts accounts;
    private final Path root;

    public PhotoStore(JdbcTemplate db, RepairAccounts accounts, @Value("${repair.uploads-dir}") String dir) {
        this.db = db;
        this.accounts = accounts;
        this.root = Path.of(dir);
    }

    public AttachmentUploadResponse upload(MultipartFile file, AttachmentPurpose purpose) throws IOException {
        var actor = accounts.current();
        boolean allowed = switch (actor.role()) {
            case STUDENT -> purpose == AttachmentPurpose.FAULT_PHOTO;
            case DORM_ADMIN, REPAIR_WORKER -> purpose == AttachmentPurpose.RESULT_PHOTO;
        };
        if (!allowed) throw RepairFailure.forbidden();
        UUID id = UUID.randomUUID();
        Files.createDirectories(root);
        Path path = root.resolve(id.toString());
        try (var input = file.getInputStream()) {
            Files.copy(input, path);
            db.update("insert into photo_upload(id,uploaded_by,purpose,media_type,byte_count) values(?,?,?,?,?)",
                id, actor.id(), purpose.name(), file.getContentType(), file.getSize());
        } catch (IOException | RuntimeException failure) {
            Files.deleteIfExists(path);
            throw failure;
        }
        return new AttachmentUploadResponse(id.toString(), purpose, file.getContentType(), file.getSize());
    }
}
