package com.capsule.security;

import org.springframework.context.ApplicationContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.*;

@Component
public class SecurityMatrixGenerator {

    public record EndpointSecurityEntry(
            String method,
            String path,
            String requiredCondition,
            String handlerMethod
    ) implements Comparable<EndpointSecurityEntry> {
        @Override
        public int compareTo(EndpointSecurityEntry o) {
            int pathCmp = this.path.compareTo(o.path);
            if (pathCmp != 0) return pathCmp;
            return this.method.compareTo(o.method);
        }
    }

    public List<EndpointSecurityEntry> extractEndpoints(ApplicationContext context) {
        RequestMappingHandlerMapping mapping = context.getBean("requestMappingHandlerMapping", RequestMappingHandlerMapping.class);
        Map<RequestMappingInfo, HandlerMethod> handlerMethods = mapping.getHandlerMethods();

        List<EndpointSecurityEntry> entries = new ArrayList<>();

        for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : handlerMethods.entrySet()) {
            RequestMappingInfo info = entry.getKey();
            HandlerMethod handler = entry.getValue();

            String className = handler.getBeanType().getName();
            if (!className.startsWith("com.capsule.controller") || className.contains("TestSecurityController")) {
                continue; // ignore basic error controller, swagger controllers, and test-only controllers
            }

            Set<RequestMethod> methods = info.getMethodsCondition().getMethods();
            Set<String> patterns = info.getPatternValues();

            String condition = resolveSecurityCondition(handler);

            for (String pattern : patterns) {
                if (methods.isEmpty()) {
                    entries.add(new EndpointSecurityEntry("ALL", pattern, condition, handler.getBeanType().getSimpleName() + "." + handler.getMethod().getName()));
                } else {
                    for (RequestMethod method : methods) {
                        entries.add(new EndpointSecurityEntry(method.name(), pattern, condition, handler.getBeanType().getSimpleName() + "." + handler.getMethod().getName()));
                    }
                }
            }
        }

        Collections.sort(entries);
        return entries;
    }

    public String generateMarkdown(ApplicationContext context) {
        List<EndpointSecurityEntry> entries = extractEndpoints(context);

        StringBuilder sb = new StringBuilder();
        sb.append("# CAPSULE API Security Matrix\n\n");
        sb.append("This document is automatically verified by `AuthorizationSweepIntegrationTest` against the actual controller definitions and `@PreAuthorize` security configuration.\n\n");
        sb.append("| HTTP Method | Endpoint Path | Access Policy / Required Condition | Handler Method |\n");
        sb.append("|-------------|---------------|-----------------------------------|----------------|\n");

        for (EndpointSecurityEntry e : entries) {
            sb.append(String.format("| `%s` | `%s` | `%s` | `%s` |\n",
                    e.method(), e.path(), e.requiredCondition(), e.handlerMethod()));
        }

        return sb.toString();
    }

    private String resolveSecurityCondition(HandlerMethod handler) {
        PreAuthorize methodPre = handler.getMethodAnnotation(PreAuthorize.class);
        if (methodPre != null) {
            return methodPre.value();
        }

        PreAuthorize classPre = handler.getBeanType().getAnnotation(PreAuthorize.class);
        if (classPre != null) {
            return classPre.value();
        }

        String handlerClass = handler.getBeanType().getSimpleName();
        if ("AuthController".equals(handlerClass)) {
            return "permitAll()";
        }
        if ("HealthController".equals(handlerClass)) {
            return "permitAll()";
        }

        return "isAuthenticated()";
    }
}
