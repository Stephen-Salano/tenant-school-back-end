package io.psyllabus.platform.student.dto.responses;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.psyllabus.platform.auth.dto.responses.CredentialHandover;
import io.psyllabus.platform.student.enums.StudentStatus;

import java.util.UUID;

public record StudentResponse(
        UUID id,
        UUID userId,
        String admissionNumber,
        String firstName,
        String lastName,
        StudentStatus status,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        CredentialHandover credentials
) {
    /** Copy with first-login credential info; set only on create responses. */
    public StudentResponse withCredentials(CredentialHandover credentials) {
        return new StudentResponse(id, userId, admissionNumber, firstName, lastName, status, credentials);
    }

}
