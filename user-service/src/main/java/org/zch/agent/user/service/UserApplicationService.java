package org.zch.agent.user.service;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.zch.agent.user.domain.UserAccount;
import org.zch.agent.user.dto.LoginRequest;
import org.zch.agent.user.dto.LoginResponse;
import org.zch.agent.user.dto.ProfileResponse;
import org.zch.agent.user.dto.RegisterRequest;
import org.zch.agent.user.dto.UsageUpdateRequest;
import org.zch.agent.user.exception.BusinessException;
import org.zch.agent.user.mapper.UserAccountMapper;
import org.zch.agent.user.tracking.TrackingClient;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

@Service
public class UserApplicationService {

    private static final long ACCESS_TOKEN_TTL_SECONDS = 7200;
    private static final long MONTHLY_TOKEN_LIMIT = 1_000_000L;

    private final UserAccountMapper userAccountMapper;
    private final PasswordEncoder passwordEncoder;
    private final SecretKey secretKey;
    private final String internalToken;
    private final TrackingClient trackingClient;

    public UserApplicationService(
            UserAccountMapper userAccountMapper,
            PasswordEncoder passwordEncoder,
            @Value("${app.jwt.secret}") String jwtSecret,
            @Value("${app.internal-token}") String internalToken,
            TrackingClient trackingClient
    ) {
        this.userAccountMapper = userAccountMapper;
        this.passwordEncoder = passwordEncoder;
        this.secretKey = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        this.internalToken = internalToken;
        this.trackingClient = trackingClient;
    }

    @Transactional
    public ProfileResponse register(RegisterRequest request) {
        if (userAccountMapper.findByUsername(request.username()) != null) {
            throw new BusinessException(409, "username already exists", HttpStatus.CONFLICT);
        }
        String encodedPassword = passwordEncoder.encode(request.password());
        UserAccount account = new UserAccount();
        account.setUserId(UUID.randomUUID().toString());
        account.setUsername(request.username());
        account.setPasswordHash(encodedPassword);
        account.setMonthlyTokenLimit(MONTHLY_TOKEN_LIMIT);
        account.setUsedTokens(0);
        userAccountMapper.insert(account);
        trackingClient.reportUserEvent(account.getUserId(), "user_register");
        return toProfile(account);
    }

    public LoginResponse login(LoginRequest request) {
        UserAccount account = userAccountMapper.findByUsername(request.username());
        if (account == null || !passwordEncoder.matches(request.password(), account.getPasswordHash())) {
            throw new BusinessException(401, "invalid username or password", HttpStatus.UNAUTHORIZED);
        }
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(ACCESS_TOKEN_TTL_SECONDS);
        String accessToken = Jwts.builder()
                .subject(account.getUserId())
                .claim("username", account.getUsername())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(secretKey)
                .compact();
        trackingClient.reportUserEvent(account.getUserId(), "user_login");
        return new LoginResponse(accessToken, UUID.randomUUID().toString(), ACCESS_TOKEN_TTL_SECONDS);
    }

    public ProfileResponse profile(String userId) {
        return toProfile(findById(userId));
    }

    @Transactional
    public ProfileResponse updateUsage(String userId, String requestInternalToken, UsageUpdateRequest request) {
        verifyInternalToken(requestInternalToken);
        int updatedRows = userAccountMapper.incrementUsedTokens(userId, request.tokensUsed());
        if (updatedRows == 0) {
            UserAccount account = userAccountMapper.findById(userId);
            if (account == null) {
                throw new BusinessException(404, "user not found", HttpStatus.NOT_FOUND);
            }
            throw new BusinessException(429, "monthly token quota exceeded", HttpStatus.TOO_MANY_REQUESTS);
        }
        return toProfile(findById(userId));
    }

    private UserAccount findById(String userId) {
        UserAccount account = userAccountMapper.findById(userId);
        if (account == null) {
            throw new BusinessException(404, "user not found", HttpStatus.NOT_FOUND);
        }
        return account;
    }

    private void verifyInternalToken(String requestInternalToken) {
        if (!StringUtils.hasText(requestInternalToken) || !requestInternalToken.equals(internalToken)) {
            throw new BusinessException(403, "invalid internal token", HttpStatus.FORBIDDEN);
        }
    }

    private ProfileResponse toProfile(UserAccount account) {
        return new ProfileResponse(account.getUserId(), account.getUsername(), account.getMonthlyTokenLimit(), account.getUsedTokens());
    }
}