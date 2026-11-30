
package com.example.revenuelens.controller;

import com.example.revenuelens.dto.UserRequestDTO;
import com.example.revenuelens.dto.UserResponseDTO;
import com.example.revenuelens.entity.User;
import com.example.revenuelens.service.UserService;

import jakarta.validation.Valid;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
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
}
