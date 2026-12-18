package com.keey.x;

/**
 * Central VIP gate for native features. Entitlements must come from a verified
 * account/session source, never from fields inside an imported .Xsave file.
 * This class deliberately does not decide which features are VIP; callers
 * identify the feature they are trying to use.
 */
public final class NativeVipAccessPolicy {
    public enum Feature {
        ADVANCED_PLAYER_EDITOR,
        ADVANCED_CLUB_EDITOR,
        CUSTOM_DATABASE_AND_MODS,
        ADVANCED_SCOUTING,
        YOUTH_ACADEMY,
        ADVANCED_TACTICS,
        CUSTOM_COMPETITION_CREATOR,
        VIP_ONLINE_TOURNAMENTS,
        PRIVATE_ONLINE_LEAGUES,
        ADVANCED_ONLINE_STATS,
        /** Lewati laga: hasil dihitung KeeyX lalu ditulis ke save. */
        MATCH_SIMULATION,
        /** Tanding antarpemain di dekat (Wi-Fi/hotspot yang sama atau satu HP). */
        LOCAL_MULTIPLAYER,
        /** Mode laga yang dimainkan langsung (sentuh/gamepad). */
        LIVE_MATCH,
        /** Mengganti warna tema (klub, warna bebas, preset). Pengguna gratis memakai tema otomatis klub. */
        THEME_CUSTOMIZATION
    }

    /** Supplies account entitlement from a trusted verifier/cache. */
    public interface EntitlementSource {
        boolean hasActiveVip();
    }

    public enum Decision { ALLOWED_FREE, ALLOWED_VIP, VIP_REQUIRED }

    private final EntitlementSource entitlementSource;

    public NativeVipAccessPolicy(EntitlementSource entitlementSource) {
        if (entitlementSource == null) {
            throw new IllegalArgumentException("Sumber status VIP tidak tersedia");
        }
        this.entitlementSource = entitlementSource;
    }

    public Decision check(Feature feature) {
        if (feature == null) throw new IllegalArgumentException("Fitur tidak valid");
        return entitlementSource.hasActiveVip()
                ? Decision.ALLOWED_VIP : Decision.VIP_REQUIRED;
    }

    /** Save import/export is not itself a VIP feature. */
    public Decision checkSaveImportExport() {
        return Decision.ALLOWED_FREE;
    }

    /**
     * Save metadata is intentionally not accepted here. A modified save must
     * never grant VIP or override the account entitlement source.
     */
    public boolean canUnlockVipFromSaveMetadata(Object ignoredSaveMetadata) {
        return false;
    }
}
