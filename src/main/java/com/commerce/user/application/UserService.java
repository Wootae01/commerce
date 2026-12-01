package com.commerce.user.application;

import org.springframework.stereotype.Service;

import com.commerce.user.domain.User;
import com.commerce.user.domain.UserRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class UserService {
    private final UserRepository userRepository;

    public void save(User user) {
        userRepository.save(user);
    }
}
