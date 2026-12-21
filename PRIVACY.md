# Privacy Policy, SewaTrack

Last updated: 22 December 2026.

SewaTrack is a rental tracking app. This policy explains what data the app
handles, in plain language.

## What data exists

- Business data you enter: items, packages, customers (name, phone, address),
  rentals, payments, expenses, employees, and settings.
- Account data if you sign in: your email address and a recovery copy of your
  workspace code and sync key, stored in your account metadata.
- The app does not collect advertising identifiers, location, contacts, or
  analytics. There are no ads and no trackers.

## Where data lives

- On your phone first. The app works fully offline.
- If you use multi-phone sync, records are stored on the SewaTrack sync server
  (Cloudflare Workers and D1) so your other phones can receive them. Sync keys
  and employee tokens are stored only as SHA-256 hashes.
- If you sign in with Google or email, authentication is handled by Supabase.

## Who can see it

Only phones that hold your workspace sync key or an employee invite you created.
Employees see operational data, not financial reports. The developer does not
read your business data.

## Your rights

- Export: back up all data as JSON from Settings at any time.
- Delete: Settings, Hapus data usaha, removes the workspace and every record
  from the sync server. Local data on each phone must be removed by uninstalling
  or clearing app data.
- Correction: edit any record in the app; changes sync to your phones.

## Retention

Deleted records leave a tombstone for up to 90 days so other phones learn about
the deletion, then the tombstone is pruned.

## Contact

Questions or deletion requests: open an issue at
https://github.com/Avapage/sewa-track/issues
