package org.gateway.paygate.operations.webhook;


import lombok.RequiredArgsConstructor;
import org.springframework.cglib.core.Local;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class WebhookRetryQueue {

    private final StringRedisTemplate redisTemplate;
    public void enqueue(UUID webhookEventId, LocalDateTime retryAt) {
        redisTemplate.opsForZSet().add("webhookRetryQueue", webhookEventId.toString(), retryAt.toInstant(ZoneOffset.UTC).toEpochMilli());
    }

    public Set<UUID> pollDueEvents(int limit) {
        long nowMillis = getTime(LocalDateTime.now());
        Set<ZSetOperations.TypedTuple<String>> dueEventIds = redisTemplate.opsForZSet().rangeByScoreWithScores("webhookRetryQueue", 0, nowMillis,0,limit);
        if (dueEventIds != null && !dueEventIds.isEmpty()) {
            dueEventIds.forEach(tuple -> {
                redisTemplate.opsForZSet().remove("webhookRetryQueue", tuple.getValue());
            });
            redisTemplate.opsForZSet().remove("webhookRetryQueue", dueEventIds.toArray());
            return dueEventIds.stream()
                    .map(tuple -> UUID.fromString(tuple.getValue())).collect(Collectors.toSet());
        }
        return Collections.emptySet();
    }



    public void enqueueIfAbsent(UUID id, LocalDateTime nextRetryAt) {
        redisTemplate.opsForZSet().addIfAbsent("webhookRetryQueue", id.toString(), getTime(nextRetryAt));
    }

    private static long getTime(LocalDateTime retryAt) {
        return retryAt.toInstant(ZoneOffset.UTC).toEpochMilli();
    }
}
