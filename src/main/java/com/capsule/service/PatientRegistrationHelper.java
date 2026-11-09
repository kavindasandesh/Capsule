package com.capsule.service;

import com.capsule.domain.User;
import com.capsule.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class PatientRegistrationHelper {

    private final UserRepository userRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public User saveUserWithAlias(User user, String alias) {
        user.setPublicAlias(alias);
        return userRepository.saveAndFlush(user);
    }
}
