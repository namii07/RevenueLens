
package com.example.revenuelens.service;

import com.example.revenuelens.entity.User;
import com.example.revenuelens.repository.UserRepository;
import com.example.revenuelens.dto.UserResponseDTO;

import org.springframework.stereotype.Service;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.example.revenuelens.exception.EmailAlreadyExistsException;
import com.example.revenuelens.exception.InvalidRequestException;
import com.example.revenuelens.exception.ResourceNotFoundException;

import java.util.List;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder) {

        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    // Create a new user with encrypted password
    public User createUser(User user) {

        if (userRepository.existsByEmail(user.getEmail())) {
            throw new EmailAlreadyExistsException(
                    "Email already registered"
            );
        }

        String hashedPassword =
                passwordEncoder.encode(user.getPassword());

        user.setPassword(hashedPassword);

        return userRepository.save(user);
    }

    // Update authenticated user's profile
    public User updateProfile(String currentEmail, String name, String newEmail) {
        User user = getUserByEmail(currentEmail);

        if (name == null || name.isBlank()) {
            throw new InvalidRequestException("Name is required");
        }
        if (newEmail == null || newEmail.isBlank()) {
            throw new InvalidRequestException("Email is required");
        }

        String normalizedEmail = newEmail.trim();
        if (!normalizedEmail.equalsIgnoreCase(user.getEmail())
                && userRepository.existsByEmail(normalizedEmail)) {
            throw new EmailAlreadyExistsException("Email already registered");
        }

        user.setName(name.trim());
        user.setEmail(normalizedEmail);
        return userRepository.save(user);
    }

    // Change authenticated user's password
    public void changePassword(String email, String currentPassword, String newPassword) {
        User user = getUserByEmail(email);

        if (currentPassword == null || !passwordEncoder.matches(currentPassword, user.getPassword())) {
            throw new InvalidRequestException("Current password is incorrect");
        }
        if (newPassword == null || newPassword.length() < 8) {
            throw new InvalidRequestException("New password must contain at least 8 characters");
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
    }

    // Convert User entity into UserResponseDTO
    public UserResponseDTO convertToDTO(User user) {

        return new UserResponseDTO(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getCreatedAt()
        );
    }

    // Get all users
    public List<User> getAllUsers() {
        return userRepository.findAll();
    }

    // Get user by ID
    public User getUserById(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException("User not found with ID: " + id));
    }

    // Get user by email
    public User getUserByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new ResourceNotFoundException("User not found with email: " + email));
    }
}
