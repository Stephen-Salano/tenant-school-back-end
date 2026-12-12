package io.psyllabus.platform.guardian.dto.responses;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.psyllabus.platform.auth.dto.responses.CredentialHandover;
import io.psyllabus.platform.guardian.enums.RelationshipType;

import java.util.UUID;

/**
 * (single guardian basic info)
 */
public record GuardianResponse(
        UUID id,
        UUID userId,
        String firstName,
        String lastName,
        String phone,
        String email,
        RelationshipType relationshipType,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        CredentialHandover credentials
) {
    /** Copy with first-login credential info; set only on create responses. */
    public GuardianResponse withCredentials(CredentialHandover credentials) {
        return new GuardianResponse(id, userId, firstName, lastName, phone, email, relationshipType, credentials);
    }

}
