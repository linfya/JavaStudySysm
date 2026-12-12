package com.javastudysysm.agent.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.javastudysysm.agent.dto.auth.AuthSessionResponse;
import com.javastudysysm.agent.dto.auth.AuthSessionUserResponse;
import com.javastudysysm.agent.dto.auth.LoginRequest;
import com.javastudysysm.agent.dto.auth.RegisterRequest;
import com.javastudysysm.agent.entity.SysUserEntity;
import com.javastudysysm.agent.exception.BusinessException;
import com.javastudysysm.agent.mapper.SysUserMapper;
import com.javastudysysm.agent.security.JwtTokenProvider;
import com.javastudysysm.agent.security.UserSession;
import com.javastudysysm.agent.service.AuthService;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private static final String USER_STATUS_ACTIVE = "ACTIVE";
    private static final String USER_STATUS_LOCKED = "LOCKED";
    private static final String USER_STATUS_DISABLED = "DISABLED";
    private static final String SESSION_STATUS_ONLINE = "ONLINE";
    private static final String SESSION_STATUS_OFFLINE = "OFFLINE";

    private final SysUserMapper sysUserMapper;
    private final PasswordEncoder passwordEncoder;
    private final StringRedisTemplate stringRedisTemplate;
    private final JwtTokenProvider jwtTokenProvider;

    @Override
    @Transactional
    public AuthSessionResponse login(LoginRequest request) {
        SysUserEntity user = getUserByEmail(request.getEmail());
        validateLoginUser(user, request.getPassword());
        LocalDateTime now = LocalDateTime.now();
        user.setLastLoginAt(now);
        if (sysUserMapper.updateById(user) != 1) {
            throw new BusinessException("更新登录时间失败");
        }
        return createLoginResponse(user, now);
    }

    @Override
    @Transactional
    public AuthSessionResponse register(RegisterRequest request) {
        String normalizedEmail = normalizeEmail(request.getEmail());
        if (existsByEmail(normalizedEmail)) {
            throw new BusinessException("该邮箱已注册");
        }
        LocalDateTime now = LocalDateTime.now();
        SysUserEntity user = new SysUserEntity();
        user.setEmail(normalizedEmail);
        user.setNickname(request.getNickname().trim());
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        user.setStatus(USER_STATUS_ACTIVE);
        user.setDeleted(false);
        user.setLastLoginAt(now);
        if (sysUserMapper.insert(user) != 1) {
            throw new BusinessException("注册失败");
        }
        return createLoginResponse(user, now);
    }

    @Override
    public void logout(String authorization) {
        String accessToken = resolveAccessToken(authorization);
        if (accessToken == null) {
            return;
        }
        Claims claims = parseClaimsSilently(accessToken);
        if (claims == null || claims.getId() == null || claims.getId().isBlank()) {
            return;
        }
        String redisKey = jwtTokenProvider.getRedisKey(claims.getId());
        String redisValue = stringRedisTemplate.opsForValue().get(redisKey);
        if (redisValue != null && !redisValue.isBlank()) {
            String[] parts = redisValue.split("\\|", -1);
            if (parts.length >= 1) {
                Long userId = parseLong(parts[0]);
                if (userId != null) {
                    stringRedisTemplate.opsForValue().set(
                            redisKey,
                            userId + "|" + SESSION_STATUS_OFFLINE,
                            Duration.ofSeconds(jwtTokenProvider.getExpireSeconds())
                    );
                }
            }
        }
        SecurityContextHolder.clearContext();
    }

    @Override
    public AuthSessionUserResponse currentUser() {
        UserSession userSession = getCurrentSession();
        SysUserEntity user = requireActiveUser(userSession.getUserId());
        return toAuthSessionUserResponse(user);
    }

    @Override
    public UserSession getCurrentSession() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof UserSession userSession)) {
            throw new BusinessException("未登录或登录已失效");
        }
        return userSession;
    }

    @Override
    public UserSession getSessionByAccessToken(String accessToken) {
        if (accessToken == null || accessToken.isBlank()) {
            return null;
        }
        Claims claims = parseClaimsSilently(accessToken);
        if (claims == null || claims.getId() == null || claims.getId().isBlank()) {
            return null;
        }
        String redisValue = stringRedisTemplate.opsForValue().get(jwtTokenProvider.getRedisKey(claims.getId()));
        if (redisValue == null || redisValue.isBlank()) {
            return null;
        }
        String[] parts = redisValue.split("\\|", -1);
        if (parts.length < 2) {
            return null;
        }
        Long userId = parseLong(parts[0]);
        String sessionStatus = parts[1];
        if (!SESSION_STATUS_ONLINE.equalsIgnoreCase(sessionStatus)) {
            return null;
        }
        if (userId == null) {
            return null;
        }
        if (!String.valueOf(userId).equals(claims.getSubject())) {
            return null;
        }
        SysUserEntity user = requireActiveUser(userId);
        return UserSession.builder()
                .userId(user.getId())
                .email(user.getEmail())
                .nickname(user.getNickname())
                .status(user.getStatus())
                .token(accessToken)
                .loginAt(toLocalDateTime(claims.getIssuedAt()))
                .expireAt(toLocalDateTime(claims.getExpiration()))
                .build();
    }

    private AuthSessionResponse createLoginResponse(SysUserEntity user, LocalDateTime loginAt) {
        JwtTokenProvider.TokenGenerationResult tokenResult = jwtTokenProvider.generateToken(user.getId());
        saveSession(tokenResult.tokenId(), user.getId());
        user.setLastLoginAt(loginAt);
        return buildAuthSessionResponse(user, tokenResult.accessToken());
    }

    private void validateLoginUser(SysUserEntity user, String rawPassword) {
        if (!passwordEncoder.matches(rawPassword, user.getPasswordHash())) {
            throw new BusinessException("账号或密码错误");
        }
        if (USER_STATUS_LOCKED.equalsIgnoreCase(user.getStatus())) {
            throw new BusinessException("账号已锁定");
        }
        if (USER_STATUS_DISABLED.equalsIgnoreCase(user.getStatus())) {
            throw new BusinessException("账号已禁用");
        }
        if (!USER_STATUS_ACTIVE.equalsIgnoreCase(user.getStatus())) {
            throw new BusinessException("账号状态异常");
        }
    }

    private SysUserEntity getUserByEmail(String email) {
        LambdaQueryWrapper<SysUserEntity> queryWrapper = new LambdaQueryWrapper<SysUserEntity>()
                .eq(SysUserEntity::getEmail, normalizeEmail(email))
                .eq(SysUserEntity::getDeleted, false)
                .last("LIMIT 1");
        SysUserEntity user = sysUserMapper.selectOne(queryWrapper);
        if (user == null) {
            throw new BusinessException("账号或密码错误");
        }
        return user;
    }

    private SysUserEntity requireActiveUser(Long userId) {
        LambdaQueryWrapper<SysUserEntity> queryWrapper = new LambdaQueryWrapper<SysUserEntity>()
                .eq(SysUserEntity::getId, userId)
                .eq(SysUserEntity::getDeleted, false)
                .last("LIMIT 1");
        SysUserEntity user = sysUserMapper.selectOne(queryWrapper);
        if (user == null) {
            throw new BusinessException("用户不存在");
        }
        if (!USER_STATUS_ACTIVE.equalsIgnoreCase(user.getStatus())) {
            throw new BusinessException("当前账号不可用");
        }
        return user;
    }

    private boolean existsByEmail(String email) {
        LambdaQueryWrapper<SysUserEntity> queryWrapper = new LambdaQueryWrapper<SysUserEntity>()
                .eq(SysUserEntity::getEmail, normalizeEmail(email))
                .eq(SysUserEntity::getDeleted, false);
        return sysUserMapper.selectCount(queryWrapper) > 0;
    }

    private void saveSession(String tokenId, Long userId) {
        if (tokenId == null || tokenId.isBlank() || userId == null) {
            throw new BusinessException("保存登录会话失败");
        }
        String redisKey = jwtTokenProvider.getRedisKey(tokenId);
        String redisValue = String.valueOf(userId) + "|" + SESSION_STATUS_ONLINE;
        stringRedisTemplate.opsForValue().set(
                redisKey,
                redisValue,
                Duration.ofSeconds(jwtTokenProvider.getExpireSeconds())
        );
    }

    private AuthSessionResponse buildAuthSessionResponse(SysUserEntity user, String accessToken) {
        return AuthSessionResponse.builder()
                .accessToken(accessToken)
                .tokenType("Bearer")
                .expiresIn(jwtTokenProvider.getExpireSeconds())
                .user(toAuthSessionUserResponse(user))
                .build();
    }

    private AuthSessionUserResponse toAuthSessionUserResponse(SysUserEntity user) {
        return AuthSessionUserResponse.builder()
                .id(user.getId())
                .nickname(user.getNickname())
                .email(user.getEmail())
                .avatarUrl(user.getAvatarUrl())
                .status(user.getStatus())
                .tags(List.of())
                .lastLoginAt(user.getLastLoginAt())
                .registeredAt(user.getCreatedAt())
                .build();
    }

    private String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase();
    }

    private String resolveAccessToken(String authorization) {
        if (authorization == null || authorization.isBlank()) {
            return null;
        }
        if (authorization.startsWith("Bearer ")) {
            return authorization.substring(7).trim();
        }
        return authorization.trim();
    }

    private Claims parseClaimsSilently(String accessToken) {
        try {
            return jwtTokenProvider.parseClaims(accessToken);
        } catch (Exception ex) {
            return null;
        }
    }

    private LocalDateTime toLocalDateTime(java.util.Date date) {
        if (date == null) {
            return null;
        }
        return LocalDateTime.ofInstant(date.toInstant(), ZoneId.systemDefault());
    }

    private Long parseLong(String value) {
        try {
            return Long.parseLong(value);
        } catch (Exception ex) {
            return null;
        }
    }
}
