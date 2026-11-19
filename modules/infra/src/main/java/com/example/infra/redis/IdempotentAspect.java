package com.example.infra.redis;

import com.example.global.aop.Idempotent;
import com.example.global.exception.BusinessException;
import com.example.global.exception.ErrorCode;
import java.lang.reflect.Method;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.aop.support.AopUtils;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.AnnotatedElementUtils;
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

    @Around("@annotation(com.example.global.aop.Idempotent)")
    public Object checkIdempotency(ProceedingJoinPoint joinPoint) throws Throwable {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Idempotent idempotent = findIdempotent(joinPoint, signature);
        String idempotentKey = AspectUtils.parseKey(signature, joinPoint.getArgs(), idempotent.key(), idempotent.prefix());
        Duration expiration = Duration.ofMillis(idempotent.timeUnit().toMillis(idempotent.expiration()));
        Boolean acquired = redisTemplate.opsForValue().setIfAbsent(idempotentKey, "1", expiration);

        if (acquired == null) {
            throw new IllegalStateException("멱등성 키 저장 결과를 확인할 수 없습니다.");
        }

        if (!acquired) {
            log.info("처리 중인 알림 등록 요청을 차단했습니다. key={}", idempotentKey);
            throw new BusinessException(ErrorCode.DUPLICATE_NOTIFICATION);
        }

        try {
            return joinPoint.proceed();
        } finally {
            deleteKey(idempotentKey);
        }
    }

    private Idempotent findIdempotent(ProceedingJoinPoint joinPoint, MethodSignature signature) {
        Method method = signature.getMethod();
        if (joinPoint.getTarget() != null) {
            method = AopUtils.getMostSpecificMethod(method, joinPoint.getTarget().getClass());
        }
        Idempotent idempotent = AnnotatedElementUtils.findMergedAnnotation(method, Idempotent.class);
        if (idempotent == null) {
            throw new IllegalStateException("@Idempotent 애너테이션을 찾을 수 없습니다.");
        }
        return idempotent;
    }

    private void deleteKey(String idempotentKey) {
        try {
            redisTemplate.delete(idempotentKey);
        } catch (RuntimeException exception) {
            log.error("멱등성 키 삭제에 실패했습니다. key={}", idempotentKey, exception);
        }
    }
}
