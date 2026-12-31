package org.campusrepair.location.persistence;

import java.util.List;
import org.campusrepair.location.api.LocationDtos.BuildingOptions;
import org.campusrepair.location.api.LocationDtos.BuildingOption;
import org.campusrepair.location.api.LocationDtos.LocationOptions;
import java.util.UUID;
import java.util.stream.Stream;
import org.campusrepair.account.domain.AccountRole;
import org.campusrepair.location.api.LocationDtos.LocationResponse;
import org.campusrepair.location.api.LocationDtos.RepairOptions;
import org.campusrepair.location.domain.LocationType;
import org.campusrepair.repair.api.RepairFailure;
import org.campusrepair.repair.persistence.RepairAccounts;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class RepairOptionsStore {
    private final JdbcTemplate db;
    private final RepairAccounts accounts;
    private final List<String> categories;
    private final String contact;

    public RepairOptionsStore(JdbcTemplate db, RepairAccounts accounts,
            @Value("${repair.categories:水电,门窗,家具,空调,网络}") List<String> categories,
            @Value("${repair.emergency-contact:}") String contact) {
        this.db = db;
        this.accounts = accounts;
        this.categories = Stream.concat(categories.stream(), Stream.of("其他"))
            .map(String::strip).filter(s -> !s.isBlank()).distinct().toList();
        this.contact = contact.isBlank() ? null : contact.strip();
    }

    public void checkCategory(String category) {
        if (!categories.contains(category)) {
            throw RepairFailure.invalid("category", "请选择可用的故障类别");
        }
    }

    public BuildingOptions buildings() {
        return new BuildingOptions(db.query("""
            select b.id,b.name from building b join managed_building m on m.building_id=b.id
            where m.admin_id=? order by b.name,b.id
            """, (rs, i) -> new BuildingOption(rs.getObject("id", UUID.class), rs.getString("name")),
            accounts.current().id()));
    }

    public LocationOptions locations(UUID building) {
        var admin = accounts.current().id();
        if (db.queryForList("select building_id from managed_building where admin_id=? and building_id=?",
                UUID.class, admin, building).isEmpty()) throw RepairFailure.forbidden();
        return new LocationOptions(db.query("""
            select l.* from repair_location l join managed_building m on m.building_id=l.building_id
            where m.admin_id=? and l.building_id=? order by location_type,location_number
            """, (rs, i) -> new LocationResponse(rs.getObject("id", UUID.class), building,
                rs.getString("location_number"), LocationType.valueOf(rs.getString("location_type")),
                rs.getBoolean("enabled")), admin, building));
    }

    public RepairOptions options() {
        var actor = accounts.current();
        if (actor.role() == AccountRole.REPAIR_WORKER) throw RepairFailure.forbidden();
        var locations = db.query("""
            select * from repair_location l where enabled and
              (? or exists (select 1 from managed_building m where m.building_id=l.building_id and m.admin_id=?))
            order by building_id,location_type,location_number
            """, (rs, i) -> new LocationResponse(rs.getObject("id", UUID.class),
                rs.getObject("building_id", UUID.class), rs.getString("location_number"),
                LocationType.valueOf(rs.getString("location_type")), true),
            actor.role() == AccountRole.STUDENT, actor.id());
        return new RepairOptions(locations, categories, contact);
    }
}
