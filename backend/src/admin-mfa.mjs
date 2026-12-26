// Enrollment eligibility is checked separately. Ordinary admin requests require
// an enabled factor and an explicit, completed verification for this request.
export async function confirmedAdminMfa(security, code, verify) {
  if (security?.totp_enabled !== true || !security.totp_secret_enc || typeof code !== 'string') return false;
  try {
    return (await verify(security.totp_secret_enc, code)) === true;
  } catch {
    return false;
  }
}
