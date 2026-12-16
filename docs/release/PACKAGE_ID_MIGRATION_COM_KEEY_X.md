# KeeyX Android application identity

Canonical Android application ID and namespace: `com.keey.x`.

The active Java source and test packages are `com.keey.x` and are stored under `com/keey/x/`. Test source files are kept under the matching Gradle source-set path as well.
The legacy build templates and Capacitor baseline metadata were also updated to avoid restoring the old identifier.

Changing the application ID means Android treats this as a different app identity from builds signed under `com.x.keeyx2`; it cannot be installed as an in-place update over that package. Existing installed data is not automatically migrated between package IDs. Use the same signing key for future updates of `com.keey.x`.
