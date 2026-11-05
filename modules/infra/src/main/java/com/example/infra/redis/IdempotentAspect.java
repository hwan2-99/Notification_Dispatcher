package com.example.infra.redis;

import com.example.global.aop.Idempotent;
import com.example.global.exception.BusinessException;
import com.example.global.exception.ErrorCode;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
@Order(Ordered.HIGHEST_PRECEDENCE)
public class IdempotentAspect {

    private final StringRedisTemplate redisTemplate;

    @Around("@annotation(idempotent)")
    public Object checkIdempotency(ProceedingJoinPoint joinPoint, Idempotent idempotent) throws Throwable {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        String idempotentKey = AspectUtils.parseKey(signature, joinPoint.getArgs(), idempotent.key(), idempotent.prefix());
        Duration expiration = Duration.ofMillis(idempotent.timeUnit().toMillis(idempotent.expiration()));
        Boolean acquired = redisTemplate.opsForValue().setIfAbsent(idempotentKey, "1", expiration);

        if (acquired == null) {
            throw new IllegalStateException("멱등성 키 저장 결과를 확인할 수 없습니다.");
        }

        if (!acquired) {
            log.info("중복 알림 등록 요청을 차단했습니다. key={}", idempotentKey);
            throw new BusinessException(ErrorCode.DUPLICATE_NOTIFICATION);
        }

        try {
            return joinPoint.proceed();
        } catch (Throwable throwable) {
            deleteKey(idempotentKey);
            throw throwable;
        }
    }

    private void deleteKey(String idempotentKey) {
        try {
            redisTemplate.delete(idempotentKey);
        } catch (RuntimeException exception) {
            log.error("멱등성 키 삭제에 실패했습니다. key={}", idempotentKey, exception);
        }
    }
}
