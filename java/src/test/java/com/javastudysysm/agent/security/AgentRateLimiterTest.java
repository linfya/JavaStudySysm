package com.javastudysysm.agent.security;

import com.javastudysysm.agent.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

class AgentRateLimiterTest {

    @Test
    void shouldAllowWithinLimitAndRejectWhenExceeded() {
        StringRedisTemplate redisTemplate = Mockito.mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> valueOps = Mockito.mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.increment(anyString())).thenReturn(1L, 2L, 3L);

        AgentRateLimiter limiter = new AgentRateLimiter(redisTemplate);

        assertThatCode(() -> limiter.checkLimit("sandbox_run", 1L, 2, Duration.ofMinutes(1)))
                .doesNotThrowAnyException();
        assertThatCode(() -> limiter.checkLimit("sandbox_run", 1L, 2, Duration.ofMinutes(1)))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> limiter.checkLimit("sandbox_run", 1L, 2, Duration.ofMinutes(1)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("操作过于频繁");
    }

    @Test
    void shouldDegradeGracefullyWhenRedisUnavailable() {
        StringRedisTemplate redisTemplate = Mockito.mock(StringRedisTemplate.class);
        when(redisTemplate.opsForValue()).thenThrow(new RuntimeException("Redis down"));

        AgentRateLimiter limiter = new AgentRateLimiter(redisTemplate);

        assertThatCode(() -> limiter.checkLimit("rag_reindex", 1L, 1, Duration.ofSeconds(60)))
                .doesNotThrowAnyException();
    }
}
