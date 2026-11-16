package com.example.infra.redis;

import java.lang.reflect.Method;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AspectUtils {

    private static final ExpressionParser EXPRESSION_PARSER = new SpelExpressionParser();
    private static final DefaultParameterNameDiscoverer PARAMETER_NAME_DISCOVERER = new DefaultParameterNameDiscoverer();

    public static String parseKey(MethodSignature signature, Object[] arguments, String keyExpression, String prefix) {
        Method method = signature.getMethod();
        MethodBasedEvaluationContext context = new MethodBasedEvaluationContext(null, method, arguments, PARAMETER_NAME_DISCOVERER);
        Object parsedKey = EXPRESSION_PARSER.parseExpression(keyExpression).getValue(context);

        if (parsedKey == null || parsedKey.toString().isBlank()) {
            throw new IllegalArgumentException("멱등성 키는 필수입니다.");
        }

        return prefix + parsedKey;
    }
}
