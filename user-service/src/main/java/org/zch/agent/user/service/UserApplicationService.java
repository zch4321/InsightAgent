package org.zch.agent.user.service;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.zch.agent.user.dto.LoginRequest;
import org.zch.agent.user.dto.LoginResponse;
import org.zch.agent.user.dto.ProfileResponse;
import org.zch.agent.user.dto.RegisterRequest;
import org.zch.agent.user.dto.UsageUpdateRequest;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class UserApplicationService {

    private static final long ACCESS_TOKEN_TTL_SECONDS = 7200;
    private static final long MONTHLY_TOKEN_LIMIT = 1_000_000L;

    private final Map<String, UserAccount> usersByUsername = new ConcurrentHashMap<>();
    private final Map<String, UserAccount> usersById = new ConcurrentHashMap<>();
    private final PasswordEncoder passwordEncoder;
    private final SecretKey secretKey;

    public UserApplicationService(
            PasswordEncoder passwordEncoder,
            @Value("${app.jwt.secret}") String jwtSecret
    ) {
        this.passwordEncoder = passwordEncoder;
        this.secretKey = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
    }

    public ProfileResponse register(RegisterRequest request) {
        String encodedPassword = passwordEncoder.encode(request.password());
        UserAccount account = new UserAccount(UUID.randomUUID().toString(), request.username(), encodedPassword, 0);
        UserAccount existing = usersByUsername.putIfAbsent(request.username(), account);
        if (existing != null) {
            throw new IllegalArgumentException("username already exists");
        }
        usersById.put(account.userId(), account);
        return toProfile(account);
    }

    public LoginResponse login(LoginRequest request) {
        UserAccount account = usersByUsername.get(request.username());
        if (account == null || !passwordEncoder.matches(request.password(), account.password())) {
            throw new IllegalArgumentException("invalid username or password");
        }
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(ACCESS_TOKEN_TTL_SECONDS);
        String accessToken = Jwts.builder()
                .subject(account.userId())
                .claim("username", account.username())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(secretKey)
                .compact();
        return new LoginResponse(accessToken, UUID.randomUUID().toString(), ACCESS_TOKEN_TTL_SECONDS);
    }

    public ProfileResponse profile(String userId) {
        return toProfile(findById(userId));
    }

    public ProfileResponse updateUsage(String userId, UsageUpdateRequest request) {
        UserAccount current = findById(userId);
        UserAccount updated = current.withUsedTokens(current.usedTokens() + request.tokensUsed());
        usersById.put(userId, updated);
        usersByUsername.put(updated.username(), updated);
        return toProfile(updated);
    }

    private UserAccount findById(String userId) {
        UserAccount account = usersById.get(userId);
        if (account == null) {
            throw new IllegalArgumentException("user not found");
        }
        return account;
    }

    private ProfileResponse toProfile(UserAccount account) {
        return new ProfileResponse(account.userId(), account.username(), MONTHLY_TOKEN_LIMIT, account.usedTokens());
    }

    private record UserAccount(String userId, String username, String password, long usedTokens) {

        private UserAccount withUsedTokens(long newUsedTokens) {
            return new UserAccount(userId, username, password, newUsedTokens);
        }
    }
}