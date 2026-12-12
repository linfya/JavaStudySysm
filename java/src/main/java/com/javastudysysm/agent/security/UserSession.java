package com.javastudysysm.agent.security;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserSession implements Serializable {

    private Long userId;

    private String email;

    private String nickname;

    private String status;

    private String token;

    private String clientId;

    private LocalDateTime loginAt;

    private LocalDateTime expireAt;     
}
