package com.plataformadecisao.controlplane.analytics.domain.model;

import java.time.Instant;

public record DeadRuleInfo(
        String ruleId,
        String ruleName,
        boolean enabled,
        int windowDays,
        Instant lastMatchedAt
) {}
