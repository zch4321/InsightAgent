package org.zch;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public class ActiveUsersResult {
    private long windowEnd;
    private Set<String> userIds;

    public ActiveUsersResult() {
        this.userIds = Collections.emptySet();
    }

    public ActiveUsersResult(long windowEnd, Set<String> userIds) {
        this.windowEnd = windowEnd;
        this.userIds = userIds == null ? Collections.emptySet() : new HashSet<>(userIds);
    }

    public long getWindowEnd() {
        return windowEnd;
    }

    public void setWindowEnd(long windowEnd) {
        this.windowEnd = windowEnd;
    }

    public Set<String> getUserIds() {
        return userIds;
    }

    public void setUserIds(Set<String> userIds) {
        this.userIds = userIds == null ? Collections.emptySet() : new HashSet<>(userIds);
    }

    @Override
    public String toString() {
        return "ActiveUsersResult{" +
                "windowEnd=" + windowEnd +
                ", userIds=" + userIds +
                '}';
    }
}

