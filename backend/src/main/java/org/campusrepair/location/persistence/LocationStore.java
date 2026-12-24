package org.campusrepair.location.persistence;

import java.util.UUID;
import org.campusrepair.account.domain.AccountRole;
import org.campusrepair.location.api.LocationDtos.CreateLocationRequest;
import org.campusrepair.location.api.LocationDtos.EditLocationRequest;
import org.campusrepair.location.api.LocationDtos.LocationOptions;
import org.campusrepair.location.api.LocationDtos.LocationResponse;
import org.campusrepair.location.domain.LocationType;
import org.campusrepair.repair.api.RepairFailure;
import org.campusrepair.repair.persistence.RepairAccounts;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional
public class LocationStore {
    private final JdbcTemplate db;
    private final RepairAccounts accounts;

    public LocationStore(JdbcTemplate db, RepairAccounts accounts) {
        this.db = db;
        this.accounts = accounts;
    }

    static final RowMapper<LocationResponse> LOCATION = (rs, i) -> new LocationResponse(
        rs.getObject("id", UUID.class), rs.getObject("building_id", UUID.class),
        rs.getString("location_number"), LocationType.valueOf(rs.getString("location_type")),
        rs.getBoolean("enabled"));

    private void requireAccess(UUID buildingId) {
        var actor = accounts.current();
        if (actor.role() != AccountRole.DORM_ADMIN) throw RepairFailure.forbidden();
        // 在同一事务内保持管理关系，防止权限被撤销后继续写入。
        if (db.queryForList("""
                select building_id from managed_building where admin_id=? and building_id=? for share
                """, UUID.class, actor.id(), buildingId).isEmpty()) {
            throw RepairFailure.missing();
        }
    }

    public LocationOptions list(UUID buildingId) {
        requireAccess(buildingId);
        return new LocationOptions(db.query("""
            select * from repair_location where building_id=? order by location_type,location_number
            """, LOCATION, buildingId));
    }

    public LocationResponse create(UUID buildingId, CreateLocationRequest request) {
        requireAccess(buildingId);
        return save("""
            insert into repair_location(id,building_id,location_number,location_type)
            values (gen_random_uuid(),?,?,?) returning *
            """, buildingId, request.locationNumber().strip(), request.locationType().name());
    }

    public LocationResponse edit(UUID buildingId, UUID locationId, EditLocationRequest request) {
        requireAccess(buildingId);
        if (!request.isValidEdit()) throw RepairFailure.invalid("enabled", "请提供修改内容，停用后不可重新启用");
        return save("""
            update repair_location set location_number=coalesce(?,location_number),
                location_type=coalesce(?,location_type), enabled=coalesce(?,enabled)
            where building_id=? and id=? returning *
            """, request.locationNumber() == null ? null : request.locationNumber().strip(),
            request.locationType() == null ? null : request.locationType().name(),
            request.enabled(), buildingId, locationId);
    }

    private LocationResponse save(String sql, Object... args) {
        try {
            return db.query(sql, LOCATION, args).stream().findFirst().orElseThrow(RepairFailure::missing);
        } catch (DuplicateKeyException duplicate) {
            throw RepairFailure.conflict("LOCATION_CONFLICT", "该楼栋同类型地点编号已存在");
        }
    }
}
