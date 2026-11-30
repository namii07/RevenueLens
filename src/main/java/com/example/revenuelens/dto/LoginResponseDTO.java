
package com.example.revenuelens.dto;

public class LoginResponseDTO {

    private String token;
    private String tokenType;

    public LoginResponseDTO(String token) {
        this.token = token;
        this.tokenType = "Bearer";
    }

    public String getToken() {
        return token;
    }

    public String getTokenType() {
        return tokenType;
    }
}
