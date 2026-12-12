package io.psyllabus.platform.auth.services;

import io.psyllabus.platform.auth.dto.request.LoginRequest;
import io.psyllabus.platform.auth.entities.User;
import io.psyllabus.platform.auth.repository.UserRepository;
import io.psyllabus.platform.common.exception.UnauthorizedException;
import io.psyllabus.platform.common.util.TenantContext;
import io.psyllabus.platform.onboarding.service.OnboardingNotificationService;
import io.psyllabus.platform.platformadmin.repositories.PlatformAdminRepository;
import io.psyllabus.platform.school.entities.School;
import io.psyllabus.platform.school.repository.SchoolRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class AuthServicePhoneLoginTest {

    private final UUID tenantId = UUID.randomUUID();
    private UserRepository userRepository;
    private PasswordService passwordService;
    private AuthServiceImpl service;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        passwordService = mock(PasswordService.class);
        SchoolRepository schoolRepository = mock(SchoolRepository.class);
        when(schoolRepository.findById(tenantId)).thenReturn(Optional.of(new School()));
        service = new AuthServiceImpl(userRepository, schoolRepository, mock(PlatformAdminRepository.class),
                passwordService, mock(JwtService.class), mock(RefreshTokenService.class),
                mock(StringRedisTemplate.class), mock(CacheManager.class), mock(OnboardingNotificationService.class));
        TenantContext.setCurrentTenant(tenantId);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void sharedPhoneNumber_isRejectedWithGuidance() {
        when(userRepository.findByIdentifierAndTenantId("0712000001", tenantId)).thenReturn(Optional.empty());
        when(userRepository.findAllByPhoneAndTenantId("0712000001", tenantId)).thenReturn(List.of(new User(), new User()));

        assertThatThrownBy(() -> service.login(new LoginRequest("0712000001", "Whatever1")))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("Multiple accounts share this phone number");
        verifyNoInteractions(passwordService);
    }

    @Test
    void uniquePhoneNumber_resolvesTheAccount() {
        User user = new User();
        user.setHashedPassword("hash");
        when(userRepository.findByIdentifierAndTenantId("0712000002", tenantId)).thenReturn(Optional.empty());
        when(userRepository.findAllByPhoneAndTenantId("0712000002", tenantId)).thenReturn(List.of(user));
        when(passwordService.verifyPassword("wrong", "hash")).thenReturn(false);

        assertThatThrownBy(() -> service.login(new LoginRequest("0712000002", "wrong")))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Invalid credentials");
        verify(passwordService).verifyPassword("wrong", "hash");
    }
}
