/*
 * Copyright 2026 the zhixing authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.zhixing.framework.idempotent;

import java.lang.reflect.Method;

import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;

/**
 * SpEL 表达式解析工具：表达式含 "#" 或 "T(" 时走 SpEL 求值，否则原样返回。
 */
public final class SpELUtil {

    private static final ExpressionParser PARSER = new SpelExpressionParser();

    private static final ParameterNameDiscoverer PARAMETER_NAME_DISCOVERER = new DefaultParameterNameDiscoverer();

    private SpELUtil() {
    }

    public static Object parseKey(String spEl, Method method, Object[] contextObj) {
        if (spEl.contains("#") || spEl.contains("T(")) {
            return parse(spEl, method, contextObj);
        }
        return spEl;
    }

    public static Object parse(String spEl, Method method, Object[] contextObj) {
        MethodBasedEvaluationContext context =
                new MethodBasedEvaluationContext(null, method, contextObj, PARAMETER_NAME_DISCOVERER);
        return PARSER.parseExpression(spEl).getValue(context);
    }
}
