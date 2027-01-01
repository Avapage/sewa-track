# Changelog

Every SewaTrack release, newest first. Release notes on GitHub mirror this file.

## v1.35.0

Company revenue is now separated from the driver share everywhere: total billed to customers, minus the driver share of delivery fees owed to the driver, equals company revenue. The driver share is presented as an amount to be paid out, not as company income or an operating expense. Applies to the financial PDF, Excel, and the in-app delivery split card.

## v1.34.0

Cash flow correction: every expense reduces operating cash whatever its funding source, the source only records which pocket paid. The financial PDF is rebuilt shorter with no repeated totals: summary, revenue and delivery fees, expenses itemised per entry, operating cash flow, notes, then the appendix sorted by date with package contents explained once and a wider code column. Previous-period growth, ratios, and duplicate net figures removed; customer overpayment is shown as an amount instead of a collection rate above 100 percent.

## v1.33.0

Expenses get the same period picker as financial reports: last 7 days, any month, free date range, or all. Each expense now records where the money came from, income balance or existing business cash. Expenses from income reduce net received and operating cash flow; expenses covered by business cash do not cut the current period income but still count as expenses in net profit. The split shows in the Expenses tab, financial reports, PDF, and Excel. Older expenses count as income balance.

## v1.32.0

Financial reports can pick any period: last 7 days, any month with previous and next arrows (including past months), a free date range, or all time. The in-app summary, growth comparison, PDF, and Excel all follow the chosen period. Upcoming bookings inside the chosen period stay included.

## v1.31.0

Full release. SewaTrack leaves Beta: invoice engine with shareable formal links, payment method and date recorded when a rental is added, business contact and payment account in Settings, one-page invoice layout, and the inventory PDF stock list. Beta labels removed from the app, invoices, and releases.

## v1.30.9-beta

Inventory PDF is a plain stock list now, not a recap: item name, category, price per day, total quantity, and packages with contents. Out, left, maintenance, can-form, potential, and condition notes removed.

## v1.30.8-beta

Inventory PDF report from the Items tab: preview or download a formal A4 report with stock summary, individual items table (category, price per day, total, out, maintenance, left today), packages with contents and how many can be formed, and condition notes. Downloads to the Downloads folder first, then open or send.

## v1.30.7-beta

Consumable item pricing removed by owner decision. All items are priced per day again; the one-page invoice layout stays.

## v1.30.6-beta

Invoice fits one A4 page: tighter print margins and spacing, fixed table column widths, payment status and guarantee side by side, issued date under the invoice number, a separator above payment metadata, no duplicated contact block, and word breaking limited to the invoice URL. Shop logo from Settings appears on the invoice when set.

## v1.30.5-beta

Settings field renamed to payment account details so it is not confused with the payment method, which is chosen in the rental form when adding a rental.

## v1.30.4-beta

Payment date on invoices is the day the rental was added when payment was recorded at creation. Older rentals without a stored payment date fall back to their creation date instead of showing nothing.

## v1.30.3-beta

Invoices now show unit price per day, quantity, rental days, fulfilment method and address, guarantee or deposit held, down payment, payment date and method, business contact, payment details from Settings, and the invoice link in print. Overpayment is recorded as change due, in the form summary and on the invoice. Payment method (cash, transfer, QRIS, other) can be recorded in the rental form and the payment dialog.

## v1.30.2-beta

SewaTrack is marked Beta in Settings and on invoices while the trial runs. Full release follows once everything runs smoothly.

## v1.30.1

Invoice page is a formal document and follows the app language setting, Indonesian or English.

## v1.30.0

Invoice engine: rental detail can create a shareable invoice link. The public page shows items, totals, paid and balance, paid status, and print to PDF. Links are unguessable snapshots.

## v1.29.2

Tablet and landscape: content is capped at 900dp and centered on wide screens, bottom bar capped at 720dp. Phones unchanged.

## v1.29.1

Payment section gains a Paid in full toggle that fills the paid amount with the rental total.

## v1.29.0

Home header now shows a live ticking clock next to the date. Settings gains a time zone picker (automatic following the phone, WIB, WITA, WIT, and common regional zones). A fixed zone is a shared business setting that syncs to every phone and drives the home clock, today's date, overdue checks, timestamps, calendar, and reminder scheduling.

## v1.28.4

Auth errors are typed exceptions with Indonesian user messages, internal codes no longer leak into the UI.

## v1.28.3

Revoked device tokens return device_revoked and the phone clears both token and master key without re-exchange, showing a rejoin message. Stale tokens after rotation clear for re-exchange through a typed auth error. Recovery redeem no longer stores the recovery code as the legacy key.

## v1.28.2

Settings now shows the owner device list next to the recovery code control, with label, device ID, created date, and a revoke action per active device behind a confirmation dialog. The current phone is marked when its stored device token matches a listed device, and revoking it clears the local token so the next sync reissues one. Security tests now cover owner device listing, employee denial, revoke by ID, revoked token auth failure, unknown ID 404, and malformed ID rejection.

## v1.28.1

Hotfix: rotation and 401 clear stale device tokens, backup strips device token, restore keeps local token, recovery code redeem wired into owner join, revoke requires a 16 hex device ID.

## v1.28.0

Auth migration stage 2: owner phones exchange the master key for a revocable device token on sync, Settings copies a one-time 10 minute recovery code instead of the master key, device list and revoke by device ID on the server, owner endpoints accept owner device tokens. Master key is used only until a device token exists; 401 clears a stale token for re-exchange (fixed properly in v1.28.3, the v1.28.0 check never matched).

## v1.27.5

Push is chunked at 1000 records so sync keeps working past 2000 local records. Onboarding PIN minimum is 6 digits everywhere. Pull cursor carries a 5 second safety margin. Rotation dialog warns the old email recovery code stops working.

## v1.27.4

Employee tokens can only claim a brand-new identity, never an existing member. Rate limiter fails closed. Dead signup, signin, link-email, and auth-handoff routes removed. Security docs corrected, clipboard copy no longer promises background clearing.

## v1.27.3

Pull pagination cursor returns last server timestamp with hasMore and client loops, no silent record loss over 5000 changes. New owner PIN minimum 6 digits. Server sign-in legacy accounts fixed, rotation invalidates stale worker recovery copies.

## v1.27.2

Security batch 7: copied master key and invite codes are marked sensitive on Android 13+ and clear from the clipboard after one minute if still present. Server reads request bodies with a streaming 8 MB cap instead of buffering the whole body first.

## v1.27.1

Security batch 4 and 5: server password authentication by decryption with PBKDF2 100k (Workers cap) versioned ciphertext and legacy re-encryption, wider rate limits. Client refuses implicit-flow deep link tokens, logo decode bounds checked, owner PIN hash upgraded to 210k iterations on unlock.

## v1.27.0

Security batch 2 and 3: local data encrypted at rest with an Android Keystore AES-GCM key, plaintext installs migrate on next save. Restore keeps this phone credentials, PIN, and connection flags, backup size capped. Sign out resets role and clears PIN hash. Unknown role defaults to employee. Server: employee pull redacts owner PIN hash and hides activity, deactivated members rejected, timestamps clamped, invite tokens encrypted and claimed atomically, key rotation revokes employee tokens and invites, workspace deletion complete, handoff hardened, publish rollback refused, security headers.

## v1.26.2

Security batch 1: password and PIN fields masked, Android backup disabled, FileProvider narrowed to cache exports, Excel formula injection guard, update download requires checksum and exact size with sanitized filename, dial number sanitized, notifications private on lock screen.

## v1.26.1

Sticky page headers with a hairline divider on Rentals, Inventory, and Expenses while scrolling.

## v1.26.0

Motion per screen: smart extended FAB shrinks to a round icon on scroll down, calendar month slides by direction, active date springs, swipe a rental card to open details with haptic, filter edge fade, stock warning as a soft pill. Stock bar, animateItem lists, and tab transitions already animated.

## v1.25.2

Settings polish checklist: no truncated overdue row, member timestamp without seconds, reminder hour shown as 07:00, one-line copy and sync buttons with sync outlined, sign out, PIN and danger actions grouped in cards with dividers, amber sync warning callout, legal rows with divider and chevron, sans font for word values, update card spacing.

## v1.25.1

Bottom bar tab pill no longer stacks with the click ripple.

## v1.25.0

All six approved DesignBookmark motions, real implementations: custom bottom bar with spring tab pill, segmented control pill, loading to success check on primary buttons, rolling number stepper, pull to refresh sync, animated availability bar.

## v1.24.3

Real segmented control: one track with a green pill that springs between segments, replacing colour-only chips.

## v1.24.2

Financial report screen: exact rupiah amounts instead of truncated thousands so figures add up at a glance, equal-height KPI cards, shorter delivery split title with company/driver preset caption and Custom badge, one-line helper, thinner KPI accent.

## v1.24.1

Account card revision: Sign in with shows the current method only, email one line with ellipsis, last sync without seconds, dividers between profile, metadata, and linked accounts, Email and password row without repeating the address, verification warning as a soft callout, resend as secondary button. Palette and six tabs unchanged.

## v1.24.0

Motion picks from DesignBookmark, user selected: tab pill and segmented control already sliding, number stepper digits roll, stock bar springs as an animated availability meter, pull to refresh sync on Today. Odometer, copy button, expand card skipped by user order.

## v1.23.0

Shop logo: pick an image in Settings under Business, or tap the profile avatar. Compressed on the phone, shown in the profile, synced to other phones.

## v1.22.1

Expense dialog tidied: cream dialog surface instead of default lavender, category chips one line each, date field full width.

## v1.22.0

New design skills applied (mobile-design craft floor, ux-designer): deleting an expense now offers Undo, destructive actions stay explicitly named, edge-to-edge from v1.21.1 included.

## v1.21.1

UI/UX update from the installed design skills (UI/UX Pro Max, Material 3 Android, Compose): edge-to-edge layout under the system bars, list content types for smoother scrolling, same identity and tab order.

## v1.21.0

English and Indonesian language choice on onboarding and in Settings. Full translation: every screen, form, dialog, enum label, month name, reminder notification, and the formal PDF and Excel reports. Over 800 strings, checked rental and financial vocabulary.

## v1.20.1

Activity log syncs across phones as its own record kind, merged by id, newest first, tested live.

## v1.20.0

Activity log: every rental, expense, and item change on this phone is recorded with who and when, newest first, owner only under Lainnya. Capped at 500 entries, kept local.

## v1.19.2

Consent line on onboarding, SECURITY.md with the security model and breach response plan, legal documents linked from the README.

## v1.19.1

Report disclaimer in the notes section, plus reconciliation identity tests locking revenue breakdown, ongkos split, net profit, cash, receivables, and DP cap math.

## v1.19.0

Privacy policy and terms of use published in the repo and linked from Settings. Owner can delete the whole workspace and every record from the sync server, master key plus explicit confirmation, tested live.

## v1.18.2

Appendix ongkos and dibayar sub-lines no longer overlap: label and amount on separate small lines inside their columns. Column widths rebalanced, customer dates on one line, method and status on their own lines.

## v1.18.1

Key rotation now refreshes the Google recovery copy when a session is present, and tells the owner to relink Google when it is not, so recovery never restores a dead key.

## v1.18.0

Financial report template corrections from review: Bersih rows now subtract the driver share, ongkos relabelled as billed, growth shows Baru (tanpa pembanding), Indonesian decimal commas, pelanggan wording, DP capped at amount actually paid, booking not yet started separated with its down payment as a liability in summary and financial position, appendix code column widened with ongkos and dibayar per transaction.

## v1.17.2

Downloaded report dialog gains a Buka option next to Kirim, opening the file in the phone viewer.

## v1.17.1

Roadmap batch: hairline card borders, tabular numerals across the whole type scale, thin stock utilization bar on inventory rows, haptic tick on primary actions.

## v1.17.0

Export downloads first: PDF and Excel save straight to the phone Downloads folder, then an optional share dialog appears. No forced share sheet. Rental filters now start with Booking, Semua moves to the far right.

## v1.16.1

UI polish: KPI cards use an inset accent bar instead of a pinched top stripe, empty states show a check icon instead of a plain letter, inventory rows use item monograms so rows are distinguishable at a glance, expense metadata uses first names to stop awkward wrapping.

## v1.16.0

One-tap itemized WhatsApp booking recap from rental detail. Worker security regression test added to the repo and verified live 9 of 9.

## v1.15.2

Expense totals show exact rupiah, and expense delete moved from the list row into the edit dialog so scrolling cannot tap it by accident.

## v1.15.1

UI tightening from design review: pills never wrap mid-word, duplicate role label removed, calendar legend matches rendered states, lists get bottom padding so the FAB never covers content, stock warning is one clean line, FAB hidden on Lainnya, Laporan, and Pengaturan.

## v1.15.0

Delta sync: server assigns a cursor, phones pull only records changed since their last sync instead of the whole workspace. Tombstones older than 90 days are pruned. Code-guessing endpoints are rate limited, permissive CORS removed, CI release signing fails fast when keys are missing.

## v1.14.3

Employee token security hardening, tested live: member tokens cannot overwrite settings or owner PIN hash, promote themselves, demote the owner, delete items or rentals, or overwrite recovery email. Invite, rotate, and link-email are master-key only.

## v1.14.2

Master-key-only invite creation and key rotation. Auth deep links only accepted for a login flow the phone started.

## v1.14.1

Period reports again include upcoming bookings in the period.

## v1.14.0

Audit fixes: extension double-charge removed, sync merges into latest state, joining no longer overwrites shared settings, sign out keeps role, backups strip secrets, Excel formula injection closed, aggregate package plus unit stock conflicts, partial returns free stock, overdue blocks stock, money bounds, debounced persistence.

## v1.13.1

Removed explanatory notes section from formal PDF and Excel. In-app report dashboard simplified, detail lives in the PDF.

## v1.13.0

Company-grade financial statements: executive summary, profit and loss, operating cash flow, summary financial position, ratios, prior-period comparison. Excel freeze panes, filters, live SUM formulas.

## v1.12.5

Removed redundant employee-downgrade button. Compact Settings UI.

## v1.12.4

Email verification status after Google sign-in, with recheck and resend.

## v1.12.3

Native Google sign-in fixed: raw nonce sent to Supabase. Google Connected confirmed.

## v1.12.2

Nonce handling fix attempt for native Google sign-in.

## v1.12.1

Google sign-in stays in-app, no browser forward. Longer account picker wait.

## v1.12.0

GetSignInWithGoogleOption primary, Activity context unwrap, PKCE fallback.

## v1.11.2

Native Google timeout and fallback handling.

## v1.11.1

Google sign-in moved to application scope with button-flow fallback.

## v1.11.0

Native Google sign-in via Credential Manager.

## v1.10.6

Fixed auth bridge handoff script and persisted Google handoff.

## v1.10.5

Google token handoff polling.

## v1.10.4

Google callback https bridge page.

## v1.10.3

Google link diagnostics and token parsing.

## v1.10.2

Terhubung ke status: Google and Email Connected or Not connected in Settings.

## v1.10.1

Legacy workspace linking persisted across Google redirect.

## v1.10.0

Supabase Auth, Google sign-in, legacy owner workspace linking.

## v1.9.0

Sign in, sign up, continue as guest, employee invite, email accounts with recovery code.

## v1.8.1

Short one-time employee invite codes, valid 24 hours.

## v1.8.0

Login security, company structure, autosave identity fields, salted PBKDF2 owner PIN, sync key rotation.

## v1.7.0

Expense tab synced into financial report, without disturbing rental flow.

## v1.6.0

Owner and Employee roles, sign-in info, push-first reminders, WhatsApp reminders removed, public README with badges, MIT license.

## v1.5.1

Motion polish: directional transitions, press feedback, animated lists and stat tiles.

## v1.5.0

Server reminder queue groundwork, accessibility auto-send removed.

## v1.4.9

Reminder automation experiment, later removed.

## v1.4.8

Settings test buttons for reminders and notifications.

## v1.4.7

Timestamps in report, PDF, Excel, and rental detail.

## v1.4.6

Per-method report table aligned, row alignment audit.

## v1.4.5

Stock override: save anyway with warning shown in list and detail.

## v1.4.4

Package shortage explanation: needed, available, missing per component.

## v1.4.3

PDF appendix table fixed: no overlap, no truncation, full amounts.

## v1.4.2

In-app report simple again, formal style only in PDF, all black Times New Roman 12.

## v1.4.1

Fixed in-app update installation.

## v1.4.0

Formal vertical report, PDF preview, delete cancelled rentals, layout alignment.

## v1.3.0

Delivery fee split company versus driver, UI and performance pass.

## v1.2.0

Continuous sync and in-app updates without uninstall.

## v1.1.0

Unit and package inventory with interconnected stock logic.

## v1.0.0

First release: rental tracking, inventory, customers, reminders, financial report export.

