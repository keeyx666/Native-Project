package com.keey.x;

/**
 * Single fail-closed entry gate for modules explicitly classified as VIP-only.
 * The entitlement source must be backed by NativeVipSessionCoordinator (verified server entitlement)
 * and/or an offline VIP code whose ECDSA signature is verified against a built-in public key
 * (see VipStatus / NativeProCode). This gate never reads save metadata.
 */
public final class NativeVipFeatureGate {
    public enum Result { ALLOWED, VIP_REQUIRED }

    public interface LockedFeatureHandler {
        void onVipRequired(NativeVipAccessPolicy.Feature feature);
    }

    private final NativeVipAccessPolicy policy;

    public NativeVipFeatureGate(NativeVipAccessPolicy.EntitlementSource verifiedEntitlement) {
        if (verifiedEntitlement == null) {
            throw new IllegalArgumentException("Sumber entitlement terverifikasi wajib tersedia");
        }
        this.policy = new NativeVipAccessPolicy(verifiedEntitlement);
    }

    /** Returns ALLOWED only while the trusted entitlement source reports active VIP. */
    public Result check(NativeVipAccessPolicy.Feature feature) {
        return policy.check(feature) == NativeVipAccessPolicy.Decision.ALLOWED_VIP
                ? Result.ALLOWED : Result.VIP_REQUIRED;
    }

    /** Shared entry-point helper; denied features invoke the supplied UI handler. */
    public boolean enter(NativeVipAccessPolicy.Feature feature, LockedFeatureHandler handler) {
        Result result = check(feature);
        if (result == Result.ALLOWED) return true;
        if (handler != null) handler.onVipRequired(feature);
        return false;
    }

    /** Free capabilities must remain accessible regardless of VIP status. */
    public boolean canUseSaveImportExport() {
        return policy.checkSaveImportExport() == NativeVipAccessPolicy.Decision.ALLOWED_FREE;
    }
}
