package com.javastudysysm.agent.service;

import com.javastudysysm.agent.dto.auth.AuthSessionResponse;
import com.javastudysysm.agent.dto.auth.AuthSessionUserResponse;
import com.javastudysysm.agent.dto.auth.LoginRequest;
import com.javastudysysm.agent.dto.auth.RegisterRequest;
import com.javastudysysm.agent.security.UserSession;

public interface AuthService {

    AuthSessionResponse login(LoginRequest request);

    AuthSessionResponse register(RegisterRequest request);

    void logout(String authorization);

    AuthSessionUserResponse currentUser();

    UserSession getCurrentSession();

    UserSession getSessionByAccessToken(String accessToken);
}
