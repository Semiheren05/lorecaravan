package com.semiheren.lorecaravan.account.internal.security;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** Validation of post-login redirect targets: only same-site relative paths are accepted. */
public final class RedirectTargets {

    private RedirectTargets() {
    }

    public static boolean isSafe(String target) {
        if (target == null || target.isEmpty() || target.length() > 512) {
            return false;
        }
        if (target.charAt(0) != '/' || target.startsWith("//") || target.startsWith("/\\")) {
            return false;
        }
        for (int i = 0; i < target.length(); i++) {
            char c = target.charAt(i);
            if (c <= 0x20 || c == 0x7f || c == '\\' || c == '{' || c == '}') {
                return false;
            }
        }
        return true;
    }

    public static String orDefault(String target) {
        return isSafe(target) ? target : "/";
    }

    public static String loginUrlFor(String target) {
        return isSafe(target) ? "/login?next=" + URLEncoder.encode(target, StandardCharsets.UTF_8) : "/login";
    }
}
