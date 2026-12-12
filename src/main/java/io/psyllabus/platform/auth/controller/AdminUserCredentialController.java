package io.psyllabus.platform.auth.controller;

import io.psyllabus.platform.auth.dto.responses.CredentialHandover;
import io.psyllabus.platform.auth.services.AccountCredentialService;
import io.psyllabus.platform.common.controller.BaseController;
import io.psyllabus.platform.common.dto.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * School-admin handover of login details for staff, students and guardians.
 */
@RestController
@RequestMapping("/api/v1/admin/users")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "User Credentials (Admin)", description = "Issue first-login credentials")
public class AdminUserCredentialController extends BaseController {

    private final AccountCredentialService accountCredentialService;

    /**
     * POST /api/v1/admin/users/{userId}/reset-credentials
     *
     * <p>Replaces the user's password with a new temporary one and forces a change at next
     * login. If the school can email the user, the password is emailed and not returned;
     * otherwise it is returned once in {@code initialPassword} for the admin to hand over.
     */
    @PostMapping("/{userId}/reset-credentials")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Issue new first-login credentials for a staff member, student or guardian")
    public ResponseEntity<ApiResponse<CredentialHandover>> resetCredentials(@PathVariable UUID userId) {
        log.info("Credential reset requested for user {}", userId);
        return ok(accountCredentialService.resetCredentials(userId), "Credentials issued");
    }
}
