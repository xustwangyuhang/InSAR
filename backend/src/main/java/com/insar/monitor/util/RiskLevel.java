package com.insar.monitor.util;

import java.math.BigDecimal;

public final class RiskLevel {
    private RiskLevel() {
    }

    public static String fromVelocity(BigDecimal velocity) {
        if (velocity == null) {
            return "NORMAL";
        }
        double value = velocity.abs().doubleValue();
        if (value >= 50) {
            return "DANGER";
        }
        if (value >= 30) {
            return "WARNING";
        }
        if (value >= 10) {
            return "ATTENTION";
        }
        return "NORMAL";
    }
}
