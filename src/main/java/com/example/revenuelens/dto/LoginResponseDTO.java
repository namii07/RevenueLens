package com.example.revenuelens.dto;

public class LoginResponseDTO {

    private String token;
    private String tokenType;
    private UserResponseDTO user;

    public LoginResponseDTO(String token) {
        this.token = token;
        this.tokenType = "Bearer";
    }

    public LoginResponseDTO(String token, UserResponseDTO user) {
        this.token = token;
        this.tokenType = "Bearer";
        this.user = user;
    }

    public String getToken() {
        return token;
    }

    public String getTokenType() {
        return tokenType;
    }

    public UserResponseDTO getUser() {
        return user;
    }

    public void setUser(UserResponseDTO user) {
        this.user = user;
    }
}
