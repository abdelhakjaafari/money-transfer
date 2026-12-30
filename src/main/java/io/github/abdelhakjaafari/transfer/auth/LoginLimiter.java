package io.github.abdelhakjaafari.transfer.auth;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

/** Blocks password guessing: five failures in 15 minutes for the same email and address. */
@Component
class LoginLimiter {

    static final int MAX_FAILURES = 5;
    private static final String WINDOW_SECONDS = "900";
    private static final Logger log = LoggerFactory.getLogger(LoginLimiter.class);

    // One script, so a counter can never be left without an expiry time.
    private static final RedisScript<Long> COUNT_FAILURE = RedisScript.of("""
            local failures = redis.call('INCR', KEYS[1])
            if failures == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]) end
            return failures
            """, Long.class);

    private final StringRedisTemplate redis;

    LoginLimiter(StringRedisTemplate redis) {
        this.redis = redis;
    }

    boolean isBlocked(String email, String address) {
        try {
            String failures = redis.opsForValue().get(key(email, address));
            return failures != null && Integer.parseInt(failures) >= MAX_FAILURES;
        } catch (DataAccessException e) {
            // Users must still be able to log in when Redis is down.
            log.warn("Login limiter unavailable: {}", e.getMessage());
            return false;
        }
    }

    void recordFailure(String email, String address) {
        try {
            redis.execute(COUNT_FAILURE, List.of(key(email, address)), WINDOW_SECONDS);
        } catch (DataAccessException e) {
            log.warn("Login limiter unavailable: {}", e.getMessage());
        }
    }

    private static String key(String email, String address) {
        return "login-failures:" + email + ":" + address;
    }
}
