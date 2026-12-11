package org.campusrepair.account.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.campusrepair.account.api.AccountDtos.AccountOptions;
import org.campusrepair.account.api.AccountDtos.CsrfTokenResponse;
import org.campusrepair.account.api.AccountDtos.LoginRequest;
import org.campusrepair.account.api.AccountDtos.SessionResponse;
import org.campusrepair.common.api.NotImplementedException;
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

    @GetMapping("/auth/csrf")
    public ResponseEntity<CsrfTokenResponse> getCsrfToken(CsrfToken csrfToken) {
        return ResponseEntity.ok(new CsrfTokenResponse(csrfToken.getHeaderName(), csrfToken.getToken()));
    }

    @PostMapping("/auth/login")
    public ResponseEntity<SessionResponse> login(@Valid @RequestBody LoginRequest request) {
        throw new NotImplementedException();
    }

    @GetMapping("/auth/session")
    public ResponseEntity<SessionResponse> getSession() {
        throw new NotImplementedException();
    }

    @PostMapping("/auth/logout")
    public ResponseEntity<Void> logout() {
        throw new NotImplementedException();
    }

    @GetMapping("/accounts/reporters")
    @PreAuthorize("hasAnyRole('DORM_ADMIN')")
    public ResponseEntity<AccountOptions> findReporters(@RequestParam(name = "query", required = true) @NotBlank @Size(max = 128) String query) {
        throw new NotImplementedException();
    }

    @GetMapping("/accounts/repair-workers")
    @PreAuthorize("hasAnyRole('DORM_ADMIN')")
    public ResponseEntity<AccountOptions> findRepairWorkers(@RequestParam(name = "query", required = false) @Pattern(regexp = "(?s).*\\S.*") @Size(max = 128) String query) {
        throw new NotImplementedException();
    }
}
