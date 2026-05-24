package org.zch.agent.data.dto;

import java.util.List;

public record ActiveUsersResponse(long windowEnd, List<String> users) {
}