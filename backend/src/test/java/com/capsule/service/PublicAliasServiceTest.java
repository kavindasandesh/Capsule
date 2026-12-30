package com.capsule.service;

import com.capsule.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PublicAliasServiceTest {

    private static final Pattern ALIAS_REGEX = Pattern.compile("^PT-[23456789ABCDEFGHJKMNPQRSTUVWXYZ]{6}$");
    private static final String FORBIDDEN_CHARS = "0O1IL";

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private PublicAliasService publicAliasService;

    @Test
    @DisplayName("Public alias follows PT- + 6 unambiguous chars format without 0, O, 1, I, L")
    void shouldGenerateValidFormatWithoutForbiddenChars() {
        when(userRepository.existsByPublicAlias(anyString())).thenReturn(false);

        for (int i = 0; i < 50; i++) {
            String alias = publicAliasService.generateUniquePublicAlias();
            assertThat(alias).matches(ALIAS_REGEX);
            assertThat(alias).hasSize(9);
            for (char forbidden : FORBIDDEN_CHARS.toCharArray()) {
                assertThat(alias).doesNotContain(String.valueOf(forbidden));
            }
        }
    }

    @Test
    @DisplayName("Public alias is independently generated and not derived from user UUID")
    void shouldNotBeDerivedFromUuid() {
        when(userRepository.existsByPublicAlias(anyString())).thenReturn(false);

        UUID testUserUuid = UUID.fromString("f47ac10b-58cc-4372-a567-0e02b2c3d479");
        String alias = publicAliasService.generateUniquePublicAlias();

        // Alias must not equal or be a substring of the UUID
        assertThat(testUserUuid.toString()).doesNotContain(alias);
        String aliasSuffix = alias.substring(3);
        assertThat(testUserUuid.toString().replace("-", "")).doesNotContain(aliasSuffix.toLowerCase());
    }

    @Test
    @DisplayName("Public alias retries upon candidate collision")
    void shouldRetryOnCollision() {
        when(userRepository.existsByPublicAlias(anyString()))
                .thenReturn(true)  // first attempt collides
                .thenReturn(false); // second attempt succeeds

        String alias = publicAliasService.generateUniquePublicAlias();

        assertThat(alias).matches(ALIAS_REGEX);
        verify(userRepository, times(2)).existsByPublicAlias(anyString());
    }
}
