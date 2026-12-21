package com.keey.x;

/** Deterministic selection policy for authenticated autosave candidates. */
final class AutosaveRecoveryPolicy {
    enum Choice { TARGET, PREVIOUS, NONE }

    private AutosaveRecoveryPolicy() {}

    static Choice choose(boolean targetValid, boolean previousValid) {
        if (targetValid) return Choice.TARGET;
        if (previousValid) return Choice.PREVIOUS;
        return Choice.NONE;
    }
}
