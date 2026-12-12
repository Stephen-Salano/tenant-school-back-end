package io.psyllabus.platform.platformadmin.services;

import io.psyllabus.platform.audit.service.AuditService;
import io.psyllabus.platform.onboarding.enums.ImportJobStatus;
import io.psyllabus.platform.onboarding.service.OnboardingNotificationService;
import io.psyllabus.platform.onboarding.repository.ImportJobRepository;
import io.psyllabus.platform.platformadmin.dto.responses.PlatformKpiResponse;
import io.psyllabus.platform.platformadmin.repositories.PlatformAdminRepository;
import io.psyllabus.platform.school.enums.SchoolStatus;
import io.psyllabus.platform.school.repository.SchoolRepository;
import io.psyllabus.platform.school.service.SchoolService;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class PlatformAdminServiceImplTest {

    @Test
    void getDashboardKpis_usesGroupedCountQueries() {
        SchoolRepository schoolRepository = mock(SchoolRepository.class);
        ImportJobRepository importJobRepository = mock(ImportJobRepository.class);
        PlatformAdminRepository platformAdminRepository = mock(PlatformAdminRepository.class);
        AuditService auditService = mock(AuditService.class);

        PlatformAdminServiceImpl service = new PlatformAdminServiceImpl(
                mock(SchoolService.class),
                schoolRepository,
                importJobRepository,
                platformAdminRepository,
                mock(PasswordEncoder.class),
                auditService,
                mock(OnboardingNotificationService.class)
        );

        when(schoolRepository.countGroupByStatus()).thenReturn(List.of(
                new Object[]{SchoolStatus.ACTIVE, 10L},
                new Object[]{SchoolStatus.SUSPENDED, 3L},
                new Object[]{SchoolStatus.DEACTIVATED, 2L}
        ));
        when(importJobRepository.countGroupByStatus()).thenReturn(List.of(
                new Object[]{ImportJobStatus.QUEUED, 4L},
                new Object[]{ImportJobStatus.PROCESSING, 2L},
                new Object[]{ImportJobStatus.FAILED, 1L}
        ));

        PlatformKpiResponse response = service.getDashboardKpis();

        assertEquals(15L, response.totalSchools());
        assertEquals(10L, response.activeSchools());
        assertEquals(3L, response.suspendedSchools());
        assertEquals(2L, response.deactivatedSchools());
        assertEquals(4L, response.queuedImportJobs());
        assertEquals(2L, response.processingImportJobs());
        assertEquals(1L, response.failedImportJobs());

        verify(schoolRepository).countGroupByStatus();
        verify(importJobRepository).countGroupByStatus();
    }
}
