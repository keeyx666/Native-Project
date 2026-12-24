package com.keey.x;

import java.net.URI;

/** Build-time public endpoint/key configuration. Empty values intentionally disable live auth/VIP. */
public final class NativeBackendConfig {
    public final String apiBaseUrl;
    public final String vipPublicKeyBase64;

    public NativeBackendConfig(String apiBaseUrl, String vipPublicKeyBase64) {
        this.apiBaseUrl = normalizeBase(apiBaseUrl);
        this.vipPublicKeyBase64 = trimToNull(vipPublicKeyBase64);
    }

    public static NativeBackendConfig fromBuildConfig() {
        return new NativeBackendConfig(BuildConfig.KEEYX_API_BASE_URL,
                BuildConfig.KEEYX_VIP_PUBLIC_KEY_BASE64);
    }

    public boolean hasApiEndpoint() { return apiBaseUrl != null; }
    public boolean hasVipVerificationKey() { return vipPublicKeyBase64 != null; }
    public boolean isAuthConfigured() { return hasApiEndpoint(); }
    public boolean isVipConfigured() { return hasApiEndpoint() && hasVipVerificationKey(); }

    public String authSessionEndpoint() { return endpoint("/v1/auth/session"); }
    public String otpRequestEndpoint() { return endpoint("/v1/auth/email/otp/request"); }
    public String otpVerifyEndpoint() { return endpoint("/v1/auth/email/otp/verify"); }
    public String refreshEndpoint() { return endpoint("/v1/auth/refresh"); }
    public String logoutEndpoint() { return endpoint("/v1/auth/logout"); }
    public String logoutAllEndpoint() { return endpoint("/v1/auth/logout-all"); }
    public String vipEntitlementEndpoint() { return endpoint("/v1/me/entitlement"); }
    public String cloudSavesEndpoint() { return endpoint("/v1/cloud/saves"); }
    public String cloudSaveEndpoint(String slotId) {
        if (slotId == null || !slotId.matches("[a-zA-Z0-9_-]{1,48}")) throw new IllegalArgumentException("ID slot tidak valid");
        return cloudSavesEndpoint() + "/" + slotId;
    }

    private String endpoint(String path) {
        if (apiBaseUrl == null) throw new IllegalStateException("Backend KeeyX belum dikonfigurasi");
        return apiBaseUrl + path;
    }

    private static String normalizeBase(String value) {
        String candidate = trimToNull(value);
        if (candidate == null) return null;
        if (candidate.length() > 512) throw new IllegalArgumentException("Base URL terlalu panjang");
        try {
            URI uri = URI.create(candidate);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                    || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null
                    || (uri.getPath() != null && !uri.getPath().isEmpty() && !"/".equals(uri.getPath()))) {
                throw new IllegalArgumentException("Base URL backend harus origin HTTPS tanpa path/query");
            }
            return "https://" + uri.getRawAuthority();
        } catch (RuntimeException invalid) {
            if (invalid instanceof IllegalArgumentException
                    && "Base URL backend harus origin HTTPS tanpa path/query".equals(invalid.getMessage())) throw invalid;
            throw new IllegalArgumentException("Base URL backend tidak valid", invalid);
        }
    }

    private static String trimToNull(String value) {
        if (value == null || value.trim().isEmpty()) return null;
        return value.trim();
    }
}
