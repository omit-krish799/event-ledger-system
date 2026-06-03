package com.ledger.gateway.observability;

import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import java.io.IOException;
import java.util.UUID;

@Component
public class TracingFilter implements Filter {
    private static final String TRACE_HEADER = "traceparent";
    private static final String MDC_TRACE_ID = "traceId";

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest httpRequest = (HttpServletRequest) request;
        HttpServletResponse httpResponse = (HttpServletResponse) response;

        String traceHeader = httpRequest.getHeader(TRACE_HEADER);
        String traceId;

        if (traceHeader != null && traceHeader.contains("-")) {
            String[] parts = traceHeader.split("-");
            traceId = parts.length > 1 ? parts[1] : UUID.randomUUID().toString().replace("-", "");
        } else {
            traceId = UUID.randomUUID().toString().replace("-", "");
        }

        MDC.put(MDC_TRACE_ID, traceId);
        httpResponse.setHeader(TRACE_HEADER, "00-" + traceId + "-00f067aa0ba902b7-01");

        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove(MDC_TRACE_ID);
        }
    }
}