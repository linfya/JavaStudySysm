package com.javastudysysm.agent.security;

import com.javastudysysm.agent.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 基于 Redis 固定窗口的轻量级接口频控组件，用于保护向量重建、代码沙箱等高消耗接口。
 * 若 Redis 临时不可用，采用降级放行策略以免阻塞正常演示。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AgentRateLimiter {

    private static final String KEY_PREFIX = "agent:ratelimit:";

    private final StringRedisTemplate stringRedisTemplate;

    public void checkLimit(String action, Long userId, int maxRequests, Duration window) {
        String key = KEY_PREFIX + action + ":" + (userId == null ? "anon" : userId);
        try {
            Long count = stringRedisTemplate.opsForValue().increment(key);
            if (count != null && count == 1L) {
                stringRedisTemplate.expire(key, window);
            }
            if (count != null && count > maxRequests) {
                throw new BusinessException("操作过于频繁，请 " + window.toSeconds() + " 秒后再试");
            }
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            log.debug("限流器降级放行（Redis 不可用），key={}：{}", key, ex.getMessage());
        }
    }
}
