-- RELEASE flag for the closed production launch (ADR-026, backlog PROD-02). When off,
-- POST /api/auth/register answers 404 and the web hides sign-up.
--
-- On everywhere except prod, so nothing changes for local, dev, test and staging. Prod stays closed
-- until the go-live checklist in ADR-026 is done (PROD-03, LEGAL-01, PROD-04, OPS-05).
--
-- Owner: Juan (product owner). Expires: 2027-06-30. Removal condition: registration open in prod
-- for 2 weeks; then remove the check, the endpoint stays (always open) or goes with the web check.
INSERT INTO feature_flags
    (feature_key, display_name, description, environment, enabled, flag_type, owner, expires_at, removal_condition)
SELECT 'auth-registration',
       'Open registration',
       'Lets anyone sign up. Off in prod during the closed launch.',
       env, env <> 'prod', 'RELEASE', 'Juan (product owner)', TIMESTAMP '2027-06-30 00:00:00',
       'Registration open in prod for 2 weeks; then remove the check and the flag.'
  FROM (VALUES ('local'), ('dev'), ('test'), ('staging'), ('prod')) AS environments(env);
