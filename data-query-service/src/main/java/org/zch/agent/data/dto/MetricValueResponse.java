package org.zch.agent.data.dto;

public record MetricValueResponse(String metric, long value, String windowEnd) {
}