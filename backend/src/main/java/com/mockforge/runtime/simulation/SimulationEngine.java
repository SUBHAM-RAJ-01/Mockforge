package com.mockforge.runtime.simulation;

import com.mockforge.runtime.model.RuntimeSnapshot;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Evaluates active scenario rules (delay, jitter, failure injection, rate limiting, empty state)
 * for incoming runtime requests.
 */
@Component
@Slf4j
public class SimulationEngine {

    @Value("${mockforge.runtime.max-delay-ms:10000}")
    private int maxDelayMs;

    private final Map<String, Random> seededRandoms = new ConcurrentHashMap<>();
    private final Map<String, Deque<Long>> rateLimitWindows = new ConcurrentHashMap<>();

    public record SimulationOutcome(ResponseEntity<?> shortCircuitResponse, boolean emptyCollection) {}

    public SimulationOutcome evaluate(
            RuntimeSnapshot snapshot,
            HttpServletRequest request,
            String relativePath) {

        if (snapshot == null || snapshot.getScenarios().isEmpty()) {
            return new SimulationOutcome(null, false);
        }

        String headerScenario = request.getHeader("X-MockForge-Scenario");
        String scenarioName = (headerScenario != null && !headerScenario.isBlank())
                ? headerScenario.trim()
                : snapshot.getActiveScenarioName();

        if (scenarioName == null || scenarioName.isBlank()) {
            return new SimulationOutcome(null, false);
        }

        RuntimeSnapshot.ScenarioRuntime scenario = snapshot.getScenarios().get(scenarioName);
        if (scenario == null || scenario.getRules().isEmpty()) {
            return new SimulationOutcome(null, false);
        }

        String method = request.getMethod();
        boolean emptyCollection = false;

        List<RuntimeSnapshot.SimulationRuleRuntime> rules = scenario.getRules();
        for (RuntimeSnapshot.SimulationRuleRuntime rule : rules) {
            if (!rule.isEnabled() || !matches(rule, method, relativePath)) {
                continue;
            }

            // 1. Delay + jitter
            int totalDelay = rule.getDelayMs();
            if (rule.getJitterMs() > 0) {
                totalDelay += ThreadLocalRandom.current().nextInt(rule.getJitterMs() + 1);
            }
            totalDelay = Math.min(Math.max(0, totalDelay), maxDelayMs);
            if (totalDelay > 0) {
                try {
                    Thread.sleep(totalDelay);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }

            // 2. Rate limiting
            if (rule.getRateLimitPerMinute() > 0 && isRateLimited(rule.getId(), rule.getRateLimitPerMinute())) {
                return new SimulationOutcome(
                        ResponseEntity.status(429)
                                .header(HttpHeaders.RETRY_AFTER, "60")
                                .contentType(MediaType.APPLICATION_JSON)
                                .body("{\"error\": \"Rate limit exceeded\", \"scenario\": \"" + scenarioName + "\"}"),
                        false
                );
            }

            // 3. Failure injection (seeded if seed is set)
            if (rule.getFailureRate() > 0.0) {
                double roll = nextDouble(rule);
                if (roll < rule.getFailureRate()) {
                    String body = rule.getFailureBody() != null
                            ? rule.getFailureBody()
                            : "{\"error\": \"Simulated server error\"}";
                    return new SimulationOutcome(
                            ResponseEntity.status(rule.getFailureStatus())
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .body(body),
                            false
                    );
                }
            }

            if (rule.isEmptyCollection()) {
                emptyCollection = true;
            }
        }

        return new SimulationOutcome(null, emptyCollection);
    }

    private boolean matches(RuntimeSnapshot.SimulationRuleRuntime rule, String method, String relativePath) {
        String ruleMethod = rule.getMethod();
        if (ruleMethod != null && !ruleMethod.equals("*") && !ruleMethod.equalsIgnoreCase(method)) {
            return false;
        }
        String pattern = rule.getPathPattern();
        if (pattern == null || pattern.isBlank() || pattern.equals("*")) {
            return true;
        }
        String normPath = relativePath != null ? relativePath : "/";
        if (pattern.endsWith("*")) {
            String prefix = pattern.substring(0, pattern.length() - 1);
            return normPath.startsWith(prefix);
        }
        return normPath.equals(pattern);
    }

    private double nextDouble(RuntimeSnapshot.SimulationRuleRuntime rule) {
        if (rule.getSeed() != null) {
            Random rng = seededRandoms.computeIfAbsent(rule.getId(), k -> new Random(rule.getSeed()));
            synchronized (rng) {
                return rng.nextDouble();
            }
        }
        return ThreadLocalRandom.current().nextDouble();
    }

    private boolean isRateLimited(String ruleId, int limitPerMinute) {
        long now = System.currentTimeMillis();
        long windowStart = now - 60_000L;
        Deque<Long> timestamps = rateLimitWindows.computeIfAbsent(ruleId, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && timestamps.peekFirst() < windowStart) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= limitPerMinute) {
                return true;
            }
            timestamps.addLast(now);
            return false;
        }
    }
}
