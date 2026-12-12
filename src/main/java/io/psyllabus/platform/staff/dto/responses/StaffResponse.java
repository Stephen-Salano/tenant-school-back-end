package io.psyllabus.platform.staff.dto.responses;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.psyllabus.platform.auth.dto.responses.CredentialHandover;
import io.psyllabus.platform.staff.enums.EmploymentStatus;

import java.util.UUID;

/**
 * GET /api/staff
 * { schoolId, name, employeeNumber, department, status }
 */
public record StaffResponse(
        UUID id,
        UUID userId,
        String employeeNumber,
        String firstName,
        String lastName,
        String email,
        EmploymentStatus employmentStatus,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        CredentialHandover credentials
) {
    /** Copy with first-login credential info; set only on create responses. */
    public StaffResponse withCredentials(CredentialHandover credentials) {
        return new StaffResponse(id, userId, employeeNumber, firstName, lastName, email, employmentStatus, credentials);
    }

}
