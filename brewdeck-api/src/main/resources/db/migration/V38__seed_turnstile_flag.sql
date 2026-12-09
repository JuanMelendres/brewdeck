-- RELEASE flag for Cloudflare Turnstile on register, login and forgot-password (ADR-025, backlog
-- OPS-03). When on, those endpoints require a valid Turnstile token and fail closed (503) when
-- Turnstile cannot be reached or the keys are not configured.
--
-- Disabled EVERYWHERE until the widget and keys exist; then dev first, then staging.
--
-- Owner: Juan (product owner). Expires: 2027-03-31. Removal condition: enabled in staging and
-- prod, stable for 2 weeks; then make the check unconditional and remove the flag.
INSERT INTO feature_flags
    (feature_key, display_name, description, environment, enabled, flag_type, owner, expires_at, removal_condition)
SELECT 'auth-turnstile',
       'Turnstile bot protection',
       'Requires a Cloudflare Turnstile token on register, login and forgot-password.',
       env, FALSE, 'RELEASE', 'Juan (product owner)', TIMESTAMP '2027-03-31 00:00:00',
       'Enabled in staging and prod, stable for 2 weeks; then make the check unconditional and remove the flag.'
  FROM (VALUES ('local'), ('dev'), ('test'), ('staging'), ('prod')) AS environments(env);
