package com.keey.x;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

/**
 * Optional, user-enabled helper for restoring the floating music control after external
 * confirmation dialogs close. Inspects window metadata and root class names only; it never
 * reads node text, entered values, passwords, or page contents.
 */
public final class VolumeOverlayAccessibilityService extends AccessibilityService {
    private static final long SETTLE_MS = 320L;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean suppressed;
    private final Runnable reevaluate = this::evaluateWindows;

    @Override public void onServiceConnected() {
        AccessibilityServiceInfo info = getServiceInfo();
        if (info != null) {
            info.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                    | AccessibilityEvent.TYPE_WINDOWS_CHANGED;
            info.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC;
            info.notificationTimeout = 100;
            info.flags |= AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
            setServiceInfo(info);
        }
        handler.post(reevaluate);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) return;
        CharSequence packageName = event.getPackageName();
        if (packageName != null && getPackageName().contentEquals(packageName)) return;
        handler.removeCallbacks(reevaluate);
        handler.postDelayed(reevaluate, SETTLE_MS);
    }

    private void evaluateWindows() {
        boolean blockingDialog = false;
        try {
            for (AccessibilityWindowInfo window : getWindows()) {
                if (window == null || (!window.isActive() && !window.isFocused())) continue;
                AccessibilityNodeInfo root = window.getRoot();
                CharSequence pkg = root == null ? null : root.getPackageName();
                String packageName = pkg == null ? "" : pkg.toString();
                CharSequence className = root == null ? null : root.getClassName();
                String rootClass = className == null ? "" : className.toString()
                        .toLowerCase(java.util.Locale.ROOT);
                int type = window.getType();
                boolean installerPackage = packageName.equals("com.android.packageinstaller")
                        || packageName.equals("com.google.android.packageinstaller")
                        || packageName.equals("com.android.permissioncontroller")
                        || packageName.equals("com.google.android.permissioncontroller");
                boolean dialogWindow = rootClass.contains("dialog")
                        || rootClass.contains("popupwindow")
                        || rootClass.contains("alertdialog");
                boolean systemInstallerWindow = type == AccessibilityWindowInfo.TYPE_SYSTEM
                        && installerPackage;
                if (dialogWindow || systemInstallerWindow) {
                    blockingDialog = true;
                    break;
                }
            }
        } catch (RuntimeException ignored) {
            // Fail open: never leave the user's floating control hidden after inspection errors.
        }
        if (blockingDialog != suppressed) {
            suppressed = blockingDialog;
            VolumeService.setAccessibilitySuppressed(blockingDialog);
        }
    }

    @Override public void onInterrupt() {
        handler.removeCallbacks(reevaluate);
        suppressed = false;
        VolumeService.setAccessibilitySuppressed(false);
    }

    @Override public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        suppressed = false;
        VolumeService.setAccessibilitySuppressed(false);
        super.onDestroy();
    }
}
