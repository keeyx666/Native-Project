-- NULL means the account has never synced a language preference.
ALTER TABLE accounts ADD COLUMN IF NOT EXISTS app_language text
    CHECK (app_language IN ('system', 'id', 'en'));
