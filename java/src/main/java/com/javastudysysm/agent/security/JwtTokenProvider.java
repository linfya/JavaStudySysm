package com.javastudysysm.agent.security;

import com.javastudysysm.agent.config.AppProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

@Component
public class JwtTokenProvider {

    private final AppProperties appProperties;

    public JwtTokenProvider(AppProperties appProperties) {
        this.appProperties = appProperties;
    }

    public TokenGenerationResult generateToken(Long userId) {
        Instant issuedAt = Instant.now();
        Instant expireAt = issuedAt.plusSeconds(appProperties.getAuth().getJwtExpireSeconds());
        String tokenId = UUID.randomUUID().toString();
        String accessToken = Jwts.builder()
                .id(tokenId)
                .subject(String.valueOf(userId))
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(expireAt))
                .signWith(getSecretKey())
                .compact();
        return new TokenGenerationResult(tokenId, accessToken);
    }

    public record TokenGenerationResult(String tokenId, String accessToken) {
    }

    public Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(getSecretKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public long getExpireSeconds() {
        return appProperties.getAuth().getJwtExpireSeconds();
    }

    public String getRedisKey(String tokenId) {
        return appProperties.getAuth().getRedisKeyPrefix() + tokenId;
    }

    private SecretKey getSecretKey() {
        return Keys.hmacShaKeyFor(Decoders.BASE64.decode(appProperties.getAuth().getJwtSecret()));
    }
}
