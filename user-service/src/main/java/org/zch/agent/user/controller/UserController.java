package org.zch.agent.user.controller;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.zch.agent.common.api.ApiResponse;
import org.zch.agent.common.security.SecurityHeaders;
import org.zch.agent.user.dto.LoginRequest;
import org.zch.agent.user.dto.LoginResponse;
import org.zch.agent.user.dto.ProfileResponse;
import org.zch.agent.user.dto.RegisterRequest;
import org.zch.agent.user.dto.UsageUpdateRequest;
import org.zch.agent.user.service.UserApplicationService;

@RestController
@RequestMapping("/api/user")
public class UserController {

    private final UserApplicationService userApplicationService;

    public UserController(UserApplicationService userApplicationService) {
        this.userApplicationService = userApplicationService;
    }

    @PostMapping("/register")
    public ApiResponse<ProfileResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ApiResponse.ok(userApplicationService.register(request));
    }

    @PostMapping("/login")
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.ok(userApplicationService.login(request));
    }

    @GetMapping("/profile")
    public ApiResponse<ProfileResponse> profile(@RequestHeader(SecurityHeaders.USER_ID) String userId) {
        return ApiResponse.ok(userApplicationService.profile(userId));
    }

    @PutMapping("/usage")
    public ApiResponse<ProfileResponse> updateUsage(
            @RequestHeader(SecurityHeaders.USER_ID) String userId,
            @RequestHeader(value = SecurityHeaders.INTERNAL_TOKEN, required = false) String internalToken,
            @Valid @RequestBody UsageUpdateRequest request
    ) {
        return ApiResponse.ok(userApplicationService.updateUsage(userId, internalToken, request));
    }
}