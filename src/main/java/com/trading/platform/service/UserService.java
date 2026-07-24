package com.trading.platform.service;


import com.trading.platform.dto.auth.RegisterRequest;
import com.trading.platform.entity.Portfolio;
import com.trading.platform.entity.User;
import com.trading.platform.entity.UserRole;
import com.trading.platform.repository.PortfolioRepository;
import com.trading.platform.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import com.trading.platform.exception.*;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final PortfolioRepository portfolioRepository;
    private final PasswordEncoder passwordEncoder;


    public User register(RegisterRequest registerRequest) {
        if(userRepository.existsByEmail(registerRequest.getEmail())) {
            throw new EmailAlreadyRegisteredException("Email already registered");

        }
        User user = new User();
        user.setFullName(registerRequest.getFullName());
        user.setEmail(registerRequest.getEmail());
        user.setPassword(passwordEncoder.encode(registerRequest.getPassword()));


    user.setRole(UserRole.CUSTOMER);
    user.setCreatedAt(Instant.now());

    User savedUser = userRepository.save(user);
    Portfolio portfolio = new Portfolio();
    portfolio.setUser(user);
    portfolio.setCashBalance(new BigDecimal("100000.00"));
    portfolio.setCreatedAt(Instant.now());
    portfolioRepository.save(portfolio);
    return savedUser;


    }
    public User findByEmail(String email) {
        return userRepository.findByEmail(email).orElseThrow(()->new UserNotFoundException("User not Found"));
    }
}
