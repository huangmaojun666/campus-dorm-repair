package org.campusrepair.attachment.persistence;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.List;
import org.campusrepair.repair.ResultPhotoBinder;
import org.springframework.core.io.FileSystemResource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.campusrepair.attachment.api.AttachmentDtos.AttachmentUploadResponse;
import org.campusrepair.attachment.domain.AttachmentPurpose;
import org.campusrepair.repair.api.RepairFailure;
import org.campusrepair.repair.persistence.RepairAccounts;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Repository;
import org.springframework.web.multipart.MultipartFile;

@Repository
public class PhotoStore implements ResultPhotoBinder {
    public record Photo(FileSystemResource resource, String mediaType) {}

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void bind(String orderNo, UUID roundId, UUID actorId, List<String> refs) {
        if (!accounts.current().id().equals(actorId)) throw RepairFailure.forbidden();
        String purpose = roundId == null ? "FAULT_PHOTO" : "RESULT_PHOTO";
        for (String ref : refs.stream().sorted().toList()) {
            int count = db.update("""
                with consumed as (
                    delete from photo_upload where id::text=? and uploaded_by=? and purpose=? and expires_at>now()
                    returning *
                )
                insert into attachment(id,order_no,round_id,uploaded_by,purpose,media_type,byte_count,storage_ref,visibility)
                select gen_random_uuid(),?,?,uploaded_by,purpose,media_type,byte_count,id::text,'PRIVATE' from consumed
                """, ref, actorId, purpose, orderNo, roundId);
            if (count != 1) throw RepairFailure.invalid("photoRefs", "照片引用无效、已使用或已过期");
        }
    }

    public Photo download(UUID id) {
        var actor = accounts.current();
        String scope = switch (actor.role()) {
            case STUDENT -> """
                w.reporter_id=? or (a.visibility='SHARED' and exists
                    (select 1 from work_order s where s.main_order_no=w.order_no and s.reporter_id=?))
                """;
            case DORM_ADMIN -> """
                exists (select 1 from repair_location l join managed_building m on m.building_id=l.building_id
                    where l.id=w.location_id and m.admin_id=?)
                """;
            case REPAIR_WORKER -> """
                (a.visibility='SHARED' or a.uploaded_by=?) and exists (
                    select 1 from repair_round r join dispatch_record d on d.round_id=r.id
                    where r.order_no=w.order_no and d.is_current and d.worker_id=? and w.main_order_no is null
                    and r.round_no=(select max(round_no) from repair_round where order_no=w.order_no))
                """;
        };
        Object[] args = actor.role() == org.campusrepair.account.domain.AccountRole.DORM_ADMIN
            ? new Object[]{id, actor.id()} : new Object[]{id, actor.id(), actor.id()};
        return db.query("""
            select a.storage_ref,a.media_type from attachment a join work_order w on w.order_no=a.order_no
            where a.id=? and (
            """ + scope + ")", (rs, i) -> {
                Path path = root.resolve(rs.getString("storage_ref")).normalize();
                if (!path.startsWith(root.normalize()) || !Files.isRegularFile(path)) throw RepairFailure.missing();
                return new Photo(new FileSystemResource(path), rs.getString("media_type"));
            }, args).stream().findFirst().orElseThrow(RepairFailure::missing);
    }

    private final JdbcTemplate db;
    private final RepairAccounts accounts;
    private final Path root;

    public PhotoStore(JdbcTemplate db, RepairAccounts accounts, @Value("${repair.uploads-dir}") String dir) {
        this.db = db;
        this.accounts = accounts;
        this.root = Path.of(dir);
    }

    @Scheduled(fixedDelay = 600000, initialDelay = 60000)
    @Transactional(rollbackFor = IOException.class)
    public void removeExpired() throws IOException {
        // Lock the same rows consumed by bind. Bound files have no upload row.
        var expired = db.queryForList("""
            select id from photo_upload where expires_at<=now()
            order by expires_at limit 500 for update skip locked
            """, UUID.class);
        for (UUID id : expired) {
            Files.deleteIfExists(root.resolve(id.toString()));
            db.update("delete from photo_upload where id=?", id);
        }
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
