package com.example.infra.redis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.global.aop.Idempotent;
import com.example.global.exception.BusinessException;
import com.example.global.exception.ErrorCode;
import java.lang.reflect.Method;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

@ExtendWith(MockitoExtension.class)
class IdempotentAspectTest {

    private static final String REQUEST_ID = "order-1001-payment-completed";
    private static final String IDEMPOTENT_KEY = "notification:register:" + REQUEST_ID;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Mock
    private ProceedingJoinPoint joinPoint;

    @Mock
    private MethodSignature signature;

    @InjectMocks
    private IdempotentAspect idempotentAspect;

    @BeforeEach
    void setUp() throws NoSuchMethodException {
        Method method = TestService.class.getDeclaredMethod("register", TestRequest.class);
        lenient().when(joinPoint.getSignature()).thenReturn(signature);
        lenient().when(joinPoint.getArgs()).thenReturn(new Object[]{new TestRequest(REQUEST_ID)});
        lenient().when(signature.getMethod()).thenReturn(method);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    }

    @Test
    void 최초_알림_등록_요청이면_대상_메서드를_실행한다() throws Throwable {
        when(valueOperations.setIfAbsent(IDEMPOTENT_KEY, "1", Duration.ofMinutes(5))).thenReturn(true);
        when(joinPoint.proceed()).thenReturn("registered");

        Object result = idempotentAspect.checkIdempotency(joinPoint);

        assertThat(result).isEqualTo("registered");
        verify(joinPoint).proceed();
        verify(redisTemplate).delete(IDEMPOTENT_KEY);
    }

    @Test
    void 중복_알림_등록_요청이면_대상_메서드를_실행하지_않는다() throws Throwable {
        when(valueOperations.setIfAbsent(IDEMPOTENT_KEY, "1", Duration.ofMinutes(5))).thenReturn(false);

        assertThatThrownBy(() -> idempotentAspect.checkIdempotency(joinPoint))
                .isInstanceOfSatisfying(BusinessException.class, exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.DUPLICATE_NOTIFICATION));
        verify(joinPoint, never()).proceed();
        verify(redisTemplate, never()).delete(IDEMPOTENT_KEY);
    }

    @Test
    void 알림_등록이_끝나면_실패하더라도_멱등성_키를_삭제한다() throws Throwable {
        IllegalStateException failure = new IllegalStateException("알림 등록 실패");
        when(valueOperations.setIfAbsent(IDEMPOTENT_KEY, "1", Duration.ofMinutes(5))).thenReturn(true);
        when(joinPoint.proceed()).thenThrow(failure);

        assertThatThrownBy(() -> idempotentAspect.checkIdempotency(joinPoint)).isSameAs(failure);
        verify(redisTemplate).delete(IDEMPOTENT_KEY);
    }

    @Test
    void 스프링_AOP_프록시에서도_멱등성_애너테이션을_조회한다() {
        when(valueOperations.setIfAbsent(IDEMPOTENT_KEY, "1", Duration.ofMinutes(5))).thenReturn(true);
        AspectJProxyFactory proxyFactory = new AspectJProxyFactory(new TestService());
        proxyFactory.addAspect(idempotentAspect);
        TestService proxy = proxyFactory.getProxy();

        assertThat(proxy.register(new TestRequest(REQUEST_ID))).isEqualTo(REQUEST_ID);
        verify(redisTemplate).delete(IDEMPOTENT_KEY);
    }

    static class TestService {

        @Idempotent(prefix = "notification:register:", key = "#request.requestId()", expiration = 5, timeUnit = TimeUnit.MINUTES)
        public String register(TestRequest request) {
            return request.requestId();
        }
    }

    private record TestRequest(String requestId) {
    }
}
