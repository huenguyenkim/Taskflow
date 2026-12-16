package com.taskflow.service;

import com.taskflow.entity.User;
import com.taskflow.exception.ResourceNotFoundException;
import com.taskflow.exception.UnauthorizedException;
import com.taskflow.repository.RefreshTokenRepository;
import com.taskflow.service.impl.RefreshTokenServiceImpl;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RefreshTokenSecurityTest {

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @InjectMocks
    private RefreshTokenServiceImpl refreshTokenService;

    @Test
    void expiredRefreshToken_shouldThrowUnauthorizedException() {

        User user = new User();
        user.setId(1L);
        user.setEmail("a@test.com");

        com.taskflow.entity.RefreshToken expiredToken =
                new com.taskflow.entity.RefreshToken();
        expiredToken.setToken("expired-token");
        expiredToken.setUser(user);
        expiredToken.setExpiryDate(Instant.now().minusSeconds(60));

        when(refreshTokenRepository.findByToken("expired-token"))
                .thenReturn(Optional.of(expiredToken));

        UnauthorizedException ex = assertThrows(
                UnauthorizedException.class,
                () -> refreshTokenService.verifyRefreshToken("expired-token")
        );

        assertTrue(ex.getMessage().contains("expired"));
        verify(refreshTokenRepository).findByToken("expired-token");
    }

    @Test
    void validRefreshToken_shouldReturnToken() {

        User user = new User();
        user.setId(1L);
        user.setEmail("a@test.com");

        com.taskflow.entity.RefreshToken validToken =
                new com.taskflow.entity.RefreshToken();
        validToken.setToken("valid-token");
        validToken.setUser(user);
        validToken.setExpiryDate(Instant.now().plusSeconds(60));

        when(refreshTokenRepository.findByToken("valid-token"))
                .thenReturn(Optional.of(validToken));

        com.taskflow.entity.RefreshToken result =
                refreshTokenService.verifyRefreshToken("valid-token");

        assertEquals("valid-token", result.getToken());
        assertEquals(user, result.getUser());
    }

    @Test
    void missingRefreshToken_shouldThrowResourceNotFoundException() {

        when(refreshTokenRepository.findByToken("unknown-token"))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> refreshTokenService.verifyRefreshToken("unknown-token")
        );
    }
}