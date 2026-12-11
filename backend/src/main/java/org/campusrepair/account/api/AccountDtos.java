package org.campusrepair.account.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.campusrepair.account.domain.AccountRole;

public final class AccountDtos {

    private AccountDtos() {
    }

    public record CsrfTokenResponse(
        String headerName,
        String token
    ) {
    }

    public record LoginRequest(
        @NotBlank @Size(max = 128) String loginId,
        @NotBlank @Size(max = 256) String password
    ) {
    }

    public record SessionResponse(
        UUID accountId,
        AccountRole role
    ) {
    }

    public record AccountOption(
        UUID accountId,
        String loginId
    ) {
    }

    public record AccountOptions(
        List<AccountOption> items
    ) {
    }
}
