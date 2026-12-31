package org.campusrepair.account.persistence;

import java.util.UUID;
import org.campusrepair.account.api.AccountDtos.AccountOption;
import org.campusrepair.account.api.AccountDtos.AccountOptions;
import org.campusrepair.account.api.AccountDtos.SessionResponse;
import org.campusrepair.account.domain.AccountRole;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Repository;

@Repository
public class AccountStore {
    private final JdbcTemplate db;
    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder();
    private final String placeholder = passwords.encode(UUID.randomUUID().toString());

    public AccountStore(JdbcTemplate db) {
        this.db = db;
    }

    public SessionResponse authenticate(String login, String password) {
        record Entry(SessionResponse identity, String hash) {}
        var entry = db.query("""
            select id,role,password_hash from business_account where enabled and login_id=?
            """, (rs, i) -> new Entry(new SessionResponse(rs.getObject("id", UUID.class),
                AccountRole.valueOf(rs.getString("role"))), rs.getString("password_hash")), login)
            .stream().findFirst().orElse(new Entry(null, placeholder));
        if (!passwords.matches(password, entry.hash()) || entry.identity() == null) {
            throw new BadCredentialsException("Invalid credentials");
        }
        return entry.identity();
    }

    public AccountOptions options(AccountRole role, String query) {
        return new AccountOptions(db.query("""
            select id,login_id from business_account where enabled and role=?
              and strpos(lower(login_id), lower(?)) > 0 order by login_id
            """, (rs, i) -> new AccountOption(rs.getObject("id", UUID.class), rs.getString("login_id")),
            role.name(), query == null ? "" : query.strip()));
    }

    public boolean active(SessionResponse identity) {
        return Boolean.TRUE.equals(db.queryForObject("""
            select exists(select 1 from business_account where id=? and role=? and enabled)
            """, Boolean.class, identity.accountId(), identity.role().name()));
    }
}
