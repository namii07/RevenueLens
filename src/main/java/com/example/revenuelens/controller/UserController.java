
package com.example.revenuelens.controller;

import com.example.revenuelens.dto.LoginResponseDTO;
import com.example.revenuelens.dto.UserRequestDTO;
import com.example.revenuelens.dto.UserResponseDTO;
import com.example.revenuelens.entity.User;
import com.example.revenuelens.service.JwtService;
import com.example.revenuelens.service.UserService;

import jakarta.validation.Valid;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;
    private final JwtService jwtService;

    public UserController(UserService userService, JwtService jwtService) {
        this.userService = userService;
        this.jwtService = jwtService;
    }

    // Register a new user
    @PostMapping
    public UserResponseDTO registerUser(
            @Valid @RequestBody UserRequestDTO request) {

        User user = new User();

        user.setName(request.getName());
        user.setEmail(request.getEmail());
        user.setPassword(request.getPassword());

        User savedUser = userService.createUser(user);

        return userService.convertToDTO(savedUser);
    }

    // Get the currently authenticated user's profile
    @GetMapping("/me")
    public UserResponseDTO getMyProfile(
            Authentication authentication) {

        String email = authentication.getName();

        User user = userService.getUserByEmail(email);

        return userService.convertToDTO(user);
    }

    // Update authenticated user's profile and return refreshed token
    @PutMapping("/me")
    public LoginResponseDTO updateMyProfile(
            @RequestBody Map<String, String> payload,
            Authentication authentication) {

        User updated = userService.updateProfile(
                authentication.getName(),
                payload.get("name"),
                payload.get("email")
        );
        String token = jwtService.generateToken(updated.getEmail());
        return new LoginResponseDTO(token, userService.convertToDTO(updated));
    }

    // Change authenticated user's password
    @PutMapping("/me/password")
    public Map<String, Object> changePassword(
            @RequestBody Map<String, String> payload,
            Authentication authentication) {

        userService.changePassword(
                authentication.getName(),
                payload.get("currentPassword"),
                payload.get("newPassword")
        );
        return Map.of("updated", true, "message", "Password updated successfully");
    }
}
