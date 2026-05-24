package org.zch.agent.data.dto;

import java.util.List;

public record TrendsResponse(String type, String range, List<MetricPointResponse> points) {
}

