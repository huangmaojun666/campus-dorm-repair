package org.campusrepair.account.api;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.campusrepair.account.persistence.AccountStore;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.campusrepair.account.api.AccountDtos.AccountOptions;
import org.campusrepair.account.api.AccountDtos.CsrfTokenResponse;
import org.campusrepair.account.api.AccountDtos.LoginRequest;
import org.campusrepair.account.api.AccountDtos.SessionResponse;
import org.campusrepair.account.domain.AccountRole;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class AccountController {
    private final AccountStore accounts;
    private final HttpSessionSecurityContextRepository contexts = new HttpSessionSecurityContextRepository();

    public AccountController(AccountStore accounts) {
        this.accounts = accounts;
    }


    @GetMapping("/auth/csrf")
    public ResponseEntity<CsrfTokenResponse> getCsrfToken(CsrfToken csrfToken) {
        return ResponseEntity.ok(new CsrfTokenResponse(csrfToken.getHeaderName(), csrfToken.getToken()));
    }

    @PostMapping("/auth/login")
    public ResponseEntity<SessionResponse> login(@Valid @RequestBody LoginRequest request,
            HttpServletRequest http, HttpServletResponse response) {
        var identity = accounts.authenticate(request.loginId(), request.password());
        http.changeSessionId();
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(identity, null,
            List.of(new SimpleGrantedAuthority("ROLE_" + identity.role()))));
        SecurityContextHolder.setContext(context);
        contexts.saveContext(context, http, response);
        return ResponseEntity.ok(identity);
    }

    @GetMapping("/auth/session")
    public ResponseEntity<SessionResponse> getSession(@AuthenticationPrincipal SessionResponse identity) {
        return ResponseEntity.ok(identity);
    }

    @PostMapping("/auth/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        SecurityContextHolder.clearContext();
        request.getSession().invalidate();
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/accounts/reporters")
    @PreAuthorize("hasAnyRole('DORM_ADMIN')")
    public ResponseEntity<AccountOptions> findReporters(@RequestParam(name = "query", required = true) @NotBlank @Size(max = 128) String query) {
        return ResponseEntity.ok(accounts.options(AccountRole.STUDENT, query));
    }

    @GetMapping("/accounts/repair-workers")
    @PreAuthorize("hasAnyRole('DORM_ADMIN')")
    public ResponseEntity<AccountOptions> findRepairWorkers(@RequestParam(name = "query", required = false) @Pattern(regexp = "(?s).*\\S.*") @Size(max = 128) String query) {
        return ResponseEntity.ok(accounts.options(AccountRole.REPAIR_WORKER, query));
    }
}
