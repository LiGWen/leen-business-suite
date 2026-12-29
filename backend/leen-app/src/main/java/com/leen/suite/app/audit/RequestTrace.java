package com.leen.suite.app.audit;

import io.micrometer.core.instrument.*;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.slf4j.*;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** 包住认证和 MVC 异常处理，使用最终 HTTP 状态；日志绝不输出原始 URL、请求体和 Cookie。 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class RequestTrace extends OncePerRequestFilter {

    public static final String OPERATION = RequestTrace.class.getName() + ".operation";
    public static final String ACTOR = RequestTrace.class.getName() + ".actor";
    private static final Logger LOG = LoggerFactory.getLogger(RequestTrace.class);
    private final OperationLog operations;
    private final Counter failures;

    RequestTrace(OperationLog operations, MeterRegistry meters) {
        this.operations = operations;
        failures = meters.counter("leen.operation.write.failures");
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith(request.getContextPath() + "/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws IOException, ServletException
    {
        String id = UUID.randomUUID().toString();
        response.setHeader("X-Request-Id", id);
        long start = System.nanoTime();
        try (var ignored = MDC.putCloseable("requestId", id)) {
            int status = 500;
            try {
                chain.doFilter(request, response);
                status = response.getStatus();
            } finally {
                long ms = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
                String actor = Objects.toString(request.getAttribute(ACTOR), "anonymous");
                String key = (String) request.getAttribute(OPERATION);
                if (key == null && (status == 401 || status == 403)) key = "access.denied";
                LOG.info(
                    "method={} operation={} status={} durationMs={}",
                    request.getMethod(),
                    key == null ? "query" : key,
                    status,
                    ms
                );
                if (key != null) {
                    try {
                        operations.append(new OperationLog.Write(id, actor, key, status, ms));
                    } catch (RuntimeException failure) {
                        // 不能把已提交的业务响应变为失败，避免调用方再次入账。
                        failures.increment();
                        LOG.error("operation log write failed: {}", failure.getClass().getSimpleName());
                    }
                }
            }
        }
    }
}
