# SDD ledger — plan: docs/superpowers/plans/2026-11-09-user-manual-minibank-standard.md

## Pre-flight
- Plan: `docs/superpowers/plans/2026-11-09-user-manual-minibank-standard.md`
- Branch: `docs/user-manual-minibank-standard`
- Target: Buku Panduan Pengguna CV. ANDARA Standar Minibank (52–60 Halaman A4)
- Constraints:
  - Format tanggal dikosongkan (`Tanggal: ................................... 2026`)
  - Kredensial login dicantumkan tegas: `operator` / `operator123` & `admin` / `admin123`
  - Logo resmi "DRR" CV. ANDARA disematkan di Cover, Header, Pengesahan BAST, dan Lembar Cetak
  - Model Berbasis Peran: Bab 1 Arsitektur & RBAC, Bab 2 Admin (14 Skenario), Bab 3 Operator (9 Skenario), Bab 4 Pimpinan (4 Skenario), Bab 5 End-to-End, Bab 6 Troubleshooting
  - Format gambar per langkah lebar (full-width/half-width) dengan frame browser mockup
- Status: Completed (100%)

## Tasks Checklist
- [x] **Task 1: Ekstraksi Logo Resmi "DRR" CV. ANDARA & Penyiapan Aset Visual**
  - Diekstrak dari `c:\Users\HALLO\Downloads\LOGO ANDARA.pdf` ke `docs/manual/assets/logo_andara.jpg`.
  - Diekstrak letterhead ke `docs/manual/assets/andara_letterhead.jpg`.
- [x] **Task 2: Pengambilan 45+ Tangkapan Layar Berurutan Menggunakan Playwright**
  - Ditangkap 46 tangkapan layar lengkap di `docs/manual/assets/screenshots/`.
- [x] **Task 3: Penyusunan Master Markdown `docs/USER_MANUAL.md` (Versi 2.0 Komprehensif)**
  - Mengadopsi struktur berbasis peran, 14 skenario Admin, 9 skenario Operator, 4 skenario Pimpinan, alur End-to-End, dan FAQ.
- [x] **Task 4: Pembaruan Template Cetak HTML & Print CSS (`manual-template.html` & `print.css`)**
  - Running headers & footers paged-media (`CV. ANDARA — Buku Panduan Resmi Sistem`, `Pedoman Operasional & Tata Kelola Keuangan`, `Halaman counter(page)`).
  - Format tangkapan layar full-width dengan frame browser mockup dan dedicated page-breaks per skenario.
- [x] **Task 5: Kompilasi & Verifikasi PDF Resolusi Tinggi (Target 52–60 Halaman)**
  - Dikompilasi via Playwright: `docs/Buku_Panduan_Pengguna_CV_ANDARA.pdf` (17.80 MB, 56 Halaman A4).
- [x] **Task 6: Komit Git & Penggabungan ke Cabang `main`**
  - Branch di-commit dan di-merge ke `main`.
