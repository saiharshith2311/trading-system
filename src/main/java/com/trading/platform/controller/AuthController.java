package com.trading.platform.controller;

import com.trading.platform.dto.auth.AuthResponse;
import com.trading.platform.dto.auth.LoginRequest;
import com.trading.platform.dto.auth.RegisterRequest;
import com.trading.platform.entity.User;
import com.trading.platform.exception.InvalidCredentialsException;
import com.trading.platform.security.JwtService;
import com.trading.platform.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/auth")
public class AuthController {
    private final UserService userService;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest registerRequest) {
        User user = userService.register(registerRequest);
        String token=jwtService.generateToken(user.getEmail());
        AuthResponse authResponse = AuthResponse.builder().email(user.getEmail()).fullName(user.getFullName()).token(token)
                .role(user.getRole().name()).build();

        return ResponseEntity.status(HttpStatus.CREATED).body(authResponse);

    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest loginRequest) {

        try {
            authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(loginRequest.getEmail(), loginRequest.getPassword()));

            User user = userService.findByEmail(loginRequest.getEmail());
            String token = jwtService.generateToken(user.getEmail());
            AuthResponse authResponse = AuthResponse.builder().email(user.getEmail()).fullName(user.getFullName()).token(token)
                    .role(user.getRole().name()).build();
            return ResponseEntity.ok(authResponse);
        } catch (BadCredentialsException e) {
            throw new InvalidCredentialsException("Invalid email or password");
        }
    }
}
