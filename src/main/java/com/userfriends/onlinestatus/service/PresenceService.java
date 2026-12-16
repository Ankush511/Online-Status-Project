package com.userfriends.onlinestatus.service;

import com.userfriends.onlinestatus.entity.User;
import com.userfriends.onlinestatus.exception.ResourceNotFoundException;
import com.userfriends.onlinestatus.repository.UserRepository;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

@Service
public class PresenceService {

    // Session expires if no heartbeat arrives within 90s
    private static final long SESSION_TTL_SECONDS = 90;

    // Keep the redis key alive slightly longer than the session window
    private static final Duration KEY_TTL = Duration.ofMinutes(3);

    // Atomically remove the expired sessions and add the current session and refresh the redis key expiration
    private static final RedisScript<Long> HEARTBEAT_SCRIPT =
            RedisScript.of("""
            redis.call(
                'ZREMRANGEBYSCORE',
                KEYS[1],
                '-inf',
                ARGV[1]
            )

            redis.call(
                'ZADD',
                KEYS[1],
                ARGV[2],
                ARGV[3]
            )

            redis.call(
                'EXPIRE',
                KEYS[1],
                ARGV[4]
            )

            redis.call(
                'SET',
                KEYS[2],
                ARGV[5],
                'EX',
                ARGV[4]
            )

            return redis.call('ZCARD', KEYS[1])
            """, Long.class);

    // Atomically remove expired sessions and count the sessions that are still active.
    private static final RedisScript<Long> PRESENCE_SCRIPT =
            RedisScript.of("""
            local expired = redis.call(
                'ZCOUNT',
                KEYS[1],
                '-inf',
                ARGV[1]
            )

            redis.call(
                'ZREMRANGEBYSCORE',
                KEYS[1],
                '-inf',
                ARGV[1]
            )

            local active = redis.call('ZCARD', KEYS[1])

            if active == 0 and expired > 0 then
                return -1
            end

            return active
            """, Long.class);

    // Atomically remove a session and check whether any active session remains
    private static final RedisScript<Long> DISCONNECT_SCRIPT =
            RedisScript.of("""
            redis.call(
                'ZREMRANGEBYSCORE',
                KEYS[1],
                '-inf',
                ARGV[1]
            )

            local before = redis.call('ZCARD', KEYS[1])

            redis.call('ZREM', KEYS[1], ARGV[2])

            local after = redis.call('ZCARD', KEYS[1])

            if before > 0 and after == 0 then
                return 1
            end

            return 0
            """, Long.class);


    private final StringRedisTemplate redisTemplate;
    private final UserRepository userRepository;

    public PresenceService(StringRedisTemplate redisTemplate, UserRepository userRepository) {
        this.redisTemplate = redisTemplate;
        this.userRepository = userRepository;
    }

    private String getSessionUserKey(String sessionId) {
        return "presence:session:" + sessionId + ":user";
    }

    private String getSessionKey(Long userId) {
        return "presence:user:" + userId + ":sessions";
    }

    public void heartbeat(Long userId, String sessionId) {

        String key = getSessionKey(userId);
        String sessionUserKey = getSessionUserKey(sessionId);

        long now = Instant.now().toEpochMilli();

        // Calculate when this session should expire
        long expiresAt = now + (SESSION_TTL_SECONDS * 1000);

        redisTemplate.execute(
                HEARTBEAT_SCRIPT,
                List.of(key, sessionUserKey),
                String.valueOf(now),
                String.valueOf(expiresAt),
                sessionId,
                String.valueOf(KEY_TTL.toSeconds()),
                String.valueOf(userId)
        );

    }

    public boolean isOnline(Long userId) {

        String key = getSessionKey(userId);
        long now = Instant.now().toEpochMilli();

        // Session details
        Long result = redisTemplate.execute(
                PRESENCE_SCRIPT,
                List.of(key),
                String.valueOf(now)
        );

        if (result == null) {
            return false;
        }

        if (result == -1L) {
            updateLastSeen(userId);
            return false;
        }

        return result > 0;
    }

    @Transactional
    public void disconnect(Long userId, String sessionId) {

        String key = getSessionKey(userId);
        long now = Instant.now().toEpochMilli();

        Long becameOffline = redisTemplate.execute(
                DISCONNECT_SCRIPT,
                List.of(key),
                String.valueOf(now),
                sessionId
        );

        // Only update the PostgreSQL when the last active session has been removed
        if (becameOffline != null && becameOffline == 1L) {
            User user = userRepository.findById(userId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found with Id: " + userId));


            user.setLastSeen(LocalDateTime.now());
            userRepository.save(user);
        }
    }

    private void updateLastSeen(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with Id: " + userId));

        user.setLastSeen(LocalDateTime.now());
        userRepository.save(user);
    }

    @Scheduled(fixedDelay = 15000)
    public void cleanupExpiredSessions() {

        Set<String> keys = redisTemplate.keys(
                "presence:user:*:sessions"
        );

        if (keys == null || keys.isEmpty()) {
            return;
        }

        for (String key : keys) {

            String[] parts = key.split(":");
            Long userId = Long.parseLong(parts[2]);
            long now = Instant.now().toEpochMilli();

            Long result = redisTemplate.execute(
                    PRESENCE_SCRIPT,
                    List.of(key),
                    String.valueOf(now)
            );

            if (result != null && result == -1L) {
                updateLastSeen(userId);
            }
        }
    }
}
