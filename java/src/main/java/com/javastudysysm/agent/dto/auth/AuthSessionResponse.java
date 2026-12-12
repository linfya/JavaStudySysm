package com.javastudysysm.agent.dto.auth;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuthSessionResponse {

    private String accessToken;

    private String tokenType;

    private Long expiresIn;

    private AuthSessionUserResponse user;
}
