package org.zch.agent.user.domain;

public class UserAccount {

    private String userId;
    private String username;
    private String passwordHash;
    private long monthlyTokenLimit;
    private long usedTokens;

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public long getMonthlyTokenLimit() {
        return monthlyTokenLimit;
    }

    public void setMonthlyTokenLimit(long monthlyTokenLimit) {
        this.monthlyTokenLimit = monthlyTokenLimit;
    }

    public long getUsedTokens() {
        return usedTokens;
    }

    public void setUsedTokens(long usedTokens) {
        this.usedTokens = usedTokens;
    }
}

