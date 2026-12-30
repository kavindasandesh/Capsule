# CAPSULE Admin Web Panel

Flutter Web administration console for **CAPSULE** (connected directly to `Capsule_backend` at `http://localhost:8080/api/v1`).

## Features
- **Admin Sign-In & JWT Refresh:** Refuses non-`ADMIN` accounts; persists tokens in browser `localStorage`; automatically refreshes expired 15-minute JWTs on HTTP `401`.
- **Dashboard:** Live pending counts, urgent claims quick queue, daily verification bar chart, NMRA handling class breakdown, SLA verification times, and stuck-claim alerts.
- **Users Queue:** Filter by Pending / Status / Role / Search, view encrypted NIC & Pharmacy Licence documents (zoom/rotate, audit-logged), Approve, Reject, Block, and Unblock.
- **Prescriptions Queue:** Inspect encrypted prescription scans alongside structured catalog items, Approve, Reject, or assign an approved Doctor for clinical confirmation.
- **Listings Queue:** Inspect pack photos, NMRA warnings, 2-step Class D Special-Risk verification, Approve, and Reject.
- **Claims & Handover Desk:** Review safety warnings, request Class D doctor confirmation, Approve, Reject, Arrange Handover (`handoverNote`), and Resolve Reported Issues (`CANCEL` / `RESUME`).
- **Medicine Catalog:** Search, filter by handling class (A/B/C/D), Create, Edit, and Soft-Deactivate catalog entries.
- **Misuse Reports:** Filter by status/type, Start Review, and Resolve (`DISMISS`, `RESOLVE_NO_ACTION`, `BLOCK_USER`, `REJECT_LISTING`).
- **Audit Logs:** Immutable, read-only, filterable record of every admin decision and document download.

## Run Locally
1. Start `Capsule_backend` with demo seed data:
   ```powershell
   cd ..\..\Capsule_backend
   $env:DEMO_PASSWORD = "CapsuleDemo@2026"
   .\scripts\demo-reset.ps1
   ```
2. Run Admin Web Panel on port `5000` (whitelisted in backend CORS):
   ```powershell
   flutter pub get
   flutter analyze
   flutter test
   flutter run -d chrome --web-port 5000 --dart-define=BASE_URL=http://localhost:8080/api/v1
   ```
3. Build production web bundle:
   ```powershell
   flutter build web --dart-define=BASE_URL=http://localhost:8080/api/v1
   ```
4. Demo admin login: `admin@capsule.lk` / `AdminDemoPass123!`
