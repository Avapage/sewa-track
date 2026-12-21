<div align="center">

# SewaTrack

![SewaTrack, the free open-source rental business app for Android](docs/social-preview.png)

**The free, open-source rental business app for Android.**
Inventory, packages, bookings, customers, payments, staff roles, push reminders,
and company-grade financial reports. Offline first, multi-phone sync, no subscription.

[![Build](https://github.com/Avapage/sewa-track/actions/workflows/build.yml/badge.svg)](https://github.com/Avapage/sewa-track/actions/workflows/build.yml)
[![Release](https://github.com/Avapage/sewa-track/actions/workflows/release.yml/badge.svg)](https://github.com/Avapage/sewa-track/actions/workflows/release.yml)
[![Latest release](https://img.shields.io/github/v/release/Avapage/sewa-track?label=latest&color=0E5B45)](https://github.com/Avapage/sewa-track/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/Avapage/sewa-track/total?color=B96A00)](https://github.com/Avapage/sewa-track/releases)
[![Android](https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white)](#install)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)](#tech-stack)
[![License](https://img.shields.io/github/license/Avapage/sewa-track?color=1D4E89)](LICENSE)
[![Stars](https://img.shields.io/github/stars/Avapage/sewa-track?style=social)](https://github.com/Avapage/sewa-track/stargazers)
[![Forks](https://img.shields.io/github/forks/Avapage/sewa-track?style=social)](https://github.com/Avapage/sewa-track/forks)
[![Last commit](https://img.shields.io/github/last-commit/Avapage/sewa-track?color=0E5B45)](https://github.com/Avapage/sewa-track/commits/main)
[![Issues](https://img.shields.io/github/issues/Avapage/sewa-track?color=B96A00)](https://github.com/Avapage/sewa-track/issues)
[![Repo size](https://img.shields.io/github/repo-size/Avapage/sewa-track?color=1D4E89)](https://github.com/Avapage/sewa-track)
[![Cloudflare Workers](https://img.shields.io/badge/Cloudflare-Workers%20%2B%20D1-F38020?logo=cloudflare&logoColor=white)](#tech-stack)
[![Supabase](https://img.shields.io/badge/Supabase-Auth-3FCF8E?logo=supabase&logoColor=white)](#tech-stack)
[![Offline first](https://img.shields.io/badge/Offline-first-0E5B45)](#why-sewatrack)
[![No subscription](https://img.shields.io/badge/No-subscription-B96A00)](#why-sewatrack)

**[Download the APK](https://github.com/Avapage/sewa-track/releases/latest)** ·
[Report a bug](https://github.com/Avapage/sewa-track/issues/new/choose) ·
[Request a feature](https://github.com/Avapage/sewa-track/issues/new/choose) ·
[Bahasa Indonesia](README.id.md)

</div>

Running a rental business from a notebook or a spreadsheet? SewaTrack replaces
both. It is universal: enter your own business name on first launch and the same
app works for party equipment, tools, cameras, tents, vehicles, costumes, or
anything else rented by the day. Your data lives on your phone first and keeps
working offline, then syncs across your team's phones automatically.

## Why SewaTrack

- **Packages that actually understand stock.** A package is a bundle of unit
  items. Renting a package blocks its components, renting components can make
  a package unformable, and the app tells you exactly what is missing.
- **Never lose a booking to a stock check.** Short stock warns instead of
  blocking, and the warning stays on the transaction until stock frees up.
- **Owner and employee roles that are enforced, not decorative.** Employees
  run daily operations without financial reports. Owner PIN is salted PBKDF2,
  locked after 5 wrong tries, relocked after 30 minutes. Invite codes are
  one-time, and an employee token cannot overwrite settings, promote itself,
  or lock the owner out. Tested against the live server.
- **Financial reports like a real company.** Formal PDF statement, all black,
  Times New Roman 12: executive summary, profit and loss, operating cash flow,
  summary financial position, ratios, transaction appendix. Excel is a working
  workbook with live SUM formulas, filters, and freeze panes.
- **Delivery fee split built in.** Company versus driver percentage, synced
  to every phone, flowing into reports and exports.
- **Sign in your way.** Google in-app, email, guest offline mode, employee
  invite code, or legacy workspace code, with connected and verified status.
- **Push reminders** for pickup, return, and overdue, plus an expense tab
  that feeds net profit without disturbing the rental flow.
- **Continuous sync and in-app updates.** No uninstall, data intact.

## Install

1. Download the APK from the [latest release](https://github.com/Avapage/sewa-track/releases/latest).
2. Open it on Android 10 or newer. Allow installs from this source if asked.
3. Sign in with Google or email, continue as guest, or join with an invite code.

## Tech stack

| Part | Technology |
| --- | --- |
| App | Kotlin, Jetpack Compose, Material 3, minSdk 29 |
| Local data | Offline-first JSON, debounced persistence |
| Sync backend | Cloudflare Worker plus D1 |
| Auth | Supabase Auth, native Google Credential Manager |
| Reports | Hand-written PDF and OpenXML Excel generators |
| CI | GitHub Actions, unit tests before every release |

## Build from source

```bash
git clone https://github.com/Avapage/sewa-track.git
cd sewa-track
./gradlew :app:testReleaseUnitTest :app:assembleRelease
```

## FAQ

**Is there a free rental management app for Android?**
Yes. SewaTrack is a free, open-source rental software for small businesses:
equipment rental, party rental, tool rental, camera rental, tent rental, and
vehicle rental, with inventory tracking, booking calendar, customer records,
down payments, deposits, delivery fees, staff roles, and financial reports.

**Does it work offline?**
Yes. SewaTrack is offline first. Bookings, stock, and payments work without
internet, then sync across your team's phones automatically.

**Is it an alternative to paid rental booking software?**
For daily rental businesses that need booking, inventory, and reports without a
subscription, yes. It exports formal PDF and Excel financial reports.

**Aplikasi sewa gratis untuk usaha rental?**
SewaTrack adalah aplikasi manajemen sewa gratis dan open source untuk usaha
rental Indonesia: stok barang, paket sewa, booking, pelanggan, DP, deposit,
ongkos antar, karyawan, dan laporan keuangan PDF dan Excel.

## Contributing

Issues, ideas, and pull requests are welcome. See [CONTRIBUTING.md](CONTRIBUTING.md).
If SewaTrack saves your rental business time, a star helps other owners find it.

## License

MIT. See [LICENSE](LICENSE), [PRIVACY.md](PRIVACY.md), [TERMS.md](TERMS.md), and [SECURITY.md](SECURITY.md).
