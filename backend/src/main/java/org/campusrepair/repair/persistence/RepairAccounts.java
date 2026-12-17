package org.campusrepair.repair.persistence;

import java.util.UUID;
import org.campusrepair.account.api.AccountDtos.SessionResponse;
import org.campusrepair.account.domain.AccountRole;
import org.campusrepair.repair.api.RepairFailure;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Repository;

@Repository
public class RepairAccounts {
    public record Actor(UUID id, AccountRole role) {}

    private final JdbcTemplate db;

    public RepairAccounts(JdbcTemplate db) {
        this.db = db;
    }

    // T01 交接点。只信任服务端认证主体，字符串一律按 login_id 匹配。
    public Actor current() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            throw RepairFailure.forbidden();
        }
        UUID id = switch (auth.getPrincipal()) {
            case SessionResponse session -> session.accountId();
            case UUID uuid -> uuid;
            default -> null;
        };
        String sql = id == null
            ? "select id, role from business_account where enabled and login_id = ?"
            : "select id, role from business_account where enabled and id = ?";
        Actor actor = db.query(sql, (rs, row) -> new Actor(rs.getObject("id", UUID.class),
            AccountRole.valueOf(rs.getString("role"))), id == null ? auth.getName() : id)
            .stream().findFirst().orElseThrow(RepairFailure::forbidden);
        if (auth.getAuthorities().stream().noneMatch(a -> ("ROLE_" + actor.role()).equals(a.getAuthority()))) {
            throw RepairFailure.forbidden();
        }
        return actor;
    }

    public void requireWorker(UUID workerId) {
        if (db.queryForList("""
                select id from business_account
                where id = ? and enabled and role = 'REPAIR_WORKER' for share
                """, UUID.class, workerId).isEmpty()) {
            throw RepairFailure.invalid("workerId", "请选择已启用的维修人员");
        }
    }
}
