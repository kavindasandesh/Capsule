package com.capsule.security;

import com.capsule.domain.User;
import com.capsule.domain.UserRole;
import com.capsule.domain.VerificationStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class UserPrincipalTest {

    @Test
    @DisplayName("fromUser produces the expected ROLE_<role> GrantedAuthority for every UserRole and preserves it across serialization")
    void shouldProduceIdenticalAuthoritiesForAllRolesAndAfterSerialization() throws Exception {
        for (UserRole role : UserRole.values()) {
            User user = User.builder()
                    .id(UUID.randomUUID())
                    .email(role.name().toLowerCase() + "@capsule.lk")
                    .passwordHash("hashed-password")
                    .role(role)
                    .verificationStatus(VerificationStatus.APPROVED)
                    .isBlocked(false)
                    .publicAlias("ALIAS-" + role.name())
                    .build();

            UserPrincipal principal = UserPrincipal.fromUser(user);
            GrantedAuthority expected = new SimpleGrantedAuthority("ROLE_" + role.name());

            assertThat(List.<GrantedAuthority>copyOf(principal.getAuthorities()))
                    .containsExactly(expected);

            // Round-trip Java serialization (where transient authorities becomes null)
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            try (ObjectOutputStream oos = new ObjectOutputStream(baos)) {
                oos.writeObject(principal);
            }
            UserPrincipal deserialized;
            try (ObjectInputStream ois = new ObjectInputStream(new ByteArrayInputStream(baos.toByteArray()))) {
                deserialized = (UserPrincipal) ois.readObject();
            }

            assertThat(List.<GrantedAuthority>copyOf(deserialized.getAuthorities()))
                    .containsExactly(expected);
        }
    }

    @Test
    @DisplayName("Explicit authorities are returned as-is and null authorities with null role returns empty")
    void shouldPreserveExplicitAuthoritiesAndHandleNullRoleFallback() {
        GrantedAuthority custom = new SimpleGrantedAuthority("ROLE_CUSTOM");
        UserPrincipal withExplicit = UserPrincipal.builder()
                .id(UUID.randomUUID())
                .email("explicit@capsule.lk")
                .role(UserRole.PATIENT)
                .authorities(List.of(custom))
                .build();

        assertThat(List.<GrantedAuthority>copyOf(withExplicit.getAuthorities())).containsExactly(custom);

        UserPrincipal withoutRoleOrAuthorities = UserPrincipal.builder()
                .id(UUID.randomUUID())
                .email("norole@capsule.lk")
                .build();

        assertThat(withoutRoleOrAuthorities.getAuthorities()).isEmpty();
    }
}
