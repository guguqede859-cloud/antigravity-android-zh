package com.antigravity.zh.engine;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Immutable compiled dynamic translation rule.
 */
public final class DynamicRule {
    public final String id;
    public final int orderIndex;
    public final List<String> keys;
    public final Pattern pattern;
    public final String replacement;
    public final int[] translateGroups;

    public DynamicRule(
            String id,
            int orderIndex,
            List<String> keys,
            Pattern pattern,
            String replacement,
            int[] translateGroups) {
        this.id = id != null ? id : ("r_" + orderIndex);
        this.orderIndex = orderIndex;
        this.keys = keys == null ? Collections.<String>emptyList() : Collections.unmodifiableList(keys);
        this.pattern = pattern;
        this.replacement = replacement != null ? replacement : "";
        this.translateGroups = translateGroups == null ? new int[0] : Arrays.copyOf(translateGroups, translateGroups.length);
    }

    public boolean isWildcard() {
        return keys.isEmpty();
    }

    public boolean shouldTranslateGroup(int groupIndex) {
        for (int g : translateGroups) {
            if (g == groupIndex) {
                return true;
            }
        }
        return false;
    }
}
