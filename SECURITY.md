# Security, SewaTrack

## Model

- Workspace sync key and employee tokens are stored server side only as
  SHA-256 hashes. Email recovery copies of the key are stored encrypted
  with a password-derived key (PBKDF2, 100k iterations, the Workers cap)
  and are only decryptable with that password or the recovery code.
- Local app data is encrypted at rest with an Android Keystore AES-GCM key.
  Android backup is disabled.
- Invite creation, key rotation, email linking, and workspace deletion are
  master key only. Employee tokens can sync operational records only: they
  cannot change settings, inventory, roles, or other members, and cannot
  tombstone rentals.
- Code guessing endpoints are rate limited per IP.
- Backups never contain the sync key, PIN hash, or pending auth state.
- Owner PIN is stored as salted PBKDF2, never in plain text.

## Reporting a vulnerability

Open a private report through GitHub Security Advisories on this repository,
or an issue without exploit details at
https://github.com/Avapage/sewa-track/issues

## If a breach happens

1. Rotate every affected workspace sync key and revoke employee tokens.
2. Notify affected workspace owners through the app update channel and the
   repository, stating what data was exposed and when.
3. Publish a post mortem in the changelog with the fix and the release that
   contains it.
