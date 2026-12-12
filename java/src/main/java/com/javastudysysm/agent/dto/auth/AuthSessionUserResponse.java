package com.javastudysysm.agent.dto.auth;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuthSessionUserResponse {

    private Long id;

    private String nickname;

    private String email;

    private String avatarUrl;

    private String status;

    private List<String> tags;

    private LocalDateTime lastLoginAt;

    private LocalDateTime registeredAt;
}
