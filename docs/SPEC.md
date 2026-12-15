# SewaTrack spec v1

Universal rental tracking app. Each business enters its own name on first run.
Confirmed by user 2026-12-15:
- Rental price is per day.
- Multi phone sync is required.
- Reminders: phone notification plus WhatsApp to the owner's own number.
- DP option includes a "DP sudah dibayarkan" toggle. Guarantee options: KTP, SIM, KTM, Deposit.
- Financial report export: user chooses Excel or PDF. No expense tracking.
- Universal app, business name entered per business.

## Architecture
- Android native, Kotlin + Jetpack Compose, minSdk 29, targetSdk 36.
- Local first: all data in one JSON document in internal storage, app works offline.
- Sync: Cloudflare Worker + D1 database `sewa-track`. A business workspace is
  identified by a join code plus a secret sync key generated on the first phone.
  Other phones join with code + key (shown as one copyable string and QR-ready text).
  Records merge per record by updatedAt, tombstones for deletes. Last write wins
  per record, never whole-document overwrite.
- Notifications: AlarmManager exact-ish alarms rescheduled on boot and on every
  data change. WhatsApp cannot be auto-sent without the WhatsApp Business API,
  so the notification and in-app buttons open WhatsApp to the owner's own number
  with the reminder text prefilled, one tap to send.

## Entities (JSON, all money in whole rupiah Long, dates epochDay Long)
Settings: businessName, ownerWa, reminderHour (default 7), workspaceCode,
syncKey, updatedAt.
Item: id, name, category, pricePerDay, totalQty, maintenanceQty, note,
updatedAt, deleted.
Customer: id, name, phone, address, note, updatedAt, deleted.
Rental: id, code, customerId, customerName, phone, address, startDay, endDay,
startMinute, endMinute, lines[{itemId,itemName,qty,pricePerDay,returnedQty}],
method (ANTAR|COD|AMBIL), ongkos, discount, dpPaid (Boolean), dpAmount,
paidAmount, guarantee (NONE|KTP|SIM|KTM|DEPOSIT|LAINNYA), guaranteeNote,
depositAmount, status (BOOKING|KELUAR|SELESAI|BATAL), lateFee, damageFee,
note, createdAt, updatedAt, deleted.

## Rules
- Duration days = max(1, endDay - startDay). Same day return = 1 day.
- A rental occupies dates [startDay, endDay), or just startDay when same day.
  The item is free again on the return date.
- Availability(item, date) = totalQty - maintenanceQty - sum of line qty for
  rentals in BOOKING or KELUAR occupying that date.
- Overbooking is blocked in the form with the exact shortfall shown per item
  and date range. Editing a rental excludes itself from the check.
- Total = sum(qty * pricePerDay * days) + ongkos - discount + lateFee + damageFee.
  Deposit is held money, never revenue. Sisa = total - paidAmount.
- dpPaid=true means dpAmount is already inside paidAmount.
- Overdue is derived: status KELUAR and today > endDay, or today == endDay and
  now past endMinute. Never stored.
- Paket dan satuan (user, 2026-12-15): an item is SATUAN (physical stock) or
  PAKET (bundle of satuan components, qty per package). Package availability
  is derived from component stock, renting a package blocks its component
  units and renting units can make a package unformable. Rental lines snapshot
  the composition, so editing a package later never rewrites old rentals.
  Logic is covered by unit tests (LogicTest) run in CI before every build.
- Tambah hari (user, 2026-12-15): from rental detail, extend by N days in one
  action. Shows new return date, added cost, new total and sisa before saving,
  checks stock on the added dates excluding itself, and records an extension
  entry (when, added days, old end, new end, added cost) in the rental history.
- Partial return: returnedQty per line, status stays KELUAR until all returned,
  then SELESAI. Returned units free their stock from the return moment for
  future bookings only through status change; v1 keeps occupancy by date range
  while KELUAR, which is the safe side.

## Screens
Hari Ini (command center), Jadwal (month heatmap + date detail), Sewa
(transactions), Barang (inventory), Customer, Laporan (finance + export),
Pengaturan. Bottom nav: Hari Ini, Jadwal, Sewa, Barang, Lainnya (Customer,
Laporan, Pengaturan). FAB: + Sewa.

Design: dense operational ledger, warm paper background, ink text, one deep
green accent, semantic status colors only (red overdue/out of stock, amber due
today, blue delivery/pickup today, green paid/done). Tabular numbers, no
gradients, no generic card soup. Every list row carries the decision data:
who, what, qty, when, method, money left, guarantee.

## Continuous sync and in-app updates (v1.2.0, user order 2026-12-15)
- Sync is continuous: push 2 seconds after every local change, pull on app
  start and every minute in the foreground, WorkManager periodic sync about
  every 15 minutes in the background with network constraint.
- Updates install in place, never uninstall: same package and signing key,
  versionCode always increases. The app checks the sync server for a newer
  release on start and in Settings, downloads the APK with SHA-256
  verification, and opens the system installer over the existing install.
  Release CI publishes each tagged APK to the update endpoint automatically.
