# KeeyX Internationalization

## Implemented in this source package
- BCP-47 locale tags (`language` and `language-region`).
- Persistent app-language preference.
- System-default language option.
- Runtime locale inventory from Android/ICU (`Locale.getAvailableLocales()`).
- Locale-aware layout direction, including RTL direction for languages such as Arabic and Hebrew.
- Native Settings language picker.

## Important translation status
The current app contains many hard-coded Indonesian strings in Java screens. Selecting another locale changes the app configuration and regional formatting, but does **not** translate those hard-coded strings automatically. A complete international release still needs string extraction into Android resources and reviewed translations for each supported language. The device locale inventory is not a promise that every listed locale has a complete translation.

## Recommended coverage plan
1. Extract all user-visible strings into Android string resources.
2. Establish English as the fallback and Indonesian as the default for this project.
3. Add reviewed translation packs for every official language target, with country-specific variants where spelling or terminology differs.
4. Test plural rules, date/number/currency formatting, text expansion, fonts, and RTL screens.
5. Add a translation completeness check to CI so no release ships with missing keys unnoticed.
