# Rencana Implementasi: User Manual Resmi CV. ANDARA Edisi Visual Anotasi, Alur Kerja Interaktif & Troubleshooting Cepat

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Menyusun dan mengompilasi Buku Panduan Pengguna (*User Manual & Handover Guide*) resmi CV. ANDARA berstandar eksekutif dalam format PDF A4 (est. 45–60 halaman) dan Markdown master, dilengkapi kartu kredensial login resmi, pita alur kerja visual di setiap bab, overlay anotasi lingkaran merah bernomor (`①`, `②`, `③`) penunjuk urutan klik pada tangkapan layar antarmuka, pembesar visual (*zoom-inset*) untuk elemen kecil krusial, matriks aksi tombol (*"Kalau Diklik Bakal Gimana"*), serta tabel pemecahan masalah cepat (*Troubleshooting: "Jika X Terjadi, Lakukan Y"*), dengan format tanggal serah terima dikosongkan (*blank placeholder*).

**Architecture:** Membangun pipeline otomasi Playwright untuk menangkap screenshot antarmuka nyata dan menghasilkan overlay visual lingkaran merah bernomor + zoom-inset pada elemen penting; menyusun konten panduan berbasis aksi nyata dan penyelesaian masalah harian; merakit template HTML CSS Paged Media A4 berdesain korporat elegan (tanpa tanggal spesifik, siap ditandatangani saat BAST); serta mengompilasi PDF beresolusi tinggi (Retina 2x).

**Tech Stack:** Playwright (Chromium headless, SVG overlay annotation, element clipping), HTML5 / CSS3 Paged Media (`@page`, running headers/footers), Markdown, Node.js (v24), Spring Boot backend & React Vite frontend.

**Spec:** [docs/PRD.md](file:///c:/project/andara-erp/docs/PRD.md), [AGENTS.md](file:///c:/project/andara-erp/AGENTS.md), [docs/superpowers/specs/2026-10-31-user-manual-design.md](file:///c:/project/andara-erp/docs/superpowers/specs/2026-10-31-user-manual-design.md).

---

## Global Constraints

- **Format Tanggal Dokumen Dikosongkan (*Blank Date Placeholder*):** Sesuai arahan, seluruh tanggal serah terima di Cover Page, Lembar Pengesahan BAST, maupun metadata dokumen **tidak boleh mencantumkan tanggal spesifik dulu**, melainkan menggunakan placeholder garis pengisian resmi (contoh: `Tanggal: .................... 2026`) agar siap ditandatangani sewaktu-waktu saat BAST resmi digelar.
- **Kredensial Login Resmi:** Menyertakan kartu kredensial akun bawaan secara mencolok di Bab 1 dan lembar panduan cepat:
  - **OPERATOR:** Username `operator` | Password `operator123` (Hak Akses Penuh & Transaksi Kasir)
  - **ADMIN:** Username `admin` | Password `admin123` (Hak Akses Operasional Non-Kasir)
- **Anotasi Visual Lingkaran Merah Bernomor (`①`, `②`, `③`, `④`):** Setiap tangkapan layar prosedur operasional wajib dilengkapi overlay lingkaran merah kontras tinggi bernomor urut aksi langsung di atas tombol/input yang dibahas, sehingga user tidak perlu menebak letak elemen.
- **Zoom-Inset (Kaca Pembesar) Terarah:** Elemen-elemen kecil yang sering luput (seperti toggle *"Potong DP Terdahulu"*, tombol print, kotak retensi, dan status pembayaran) ditampilkan dengan zoom-inset berbingkai pembesar di samping atau bawah tangkapan layar utama.
- **Pita Alur Kerja Visual (*Workflow Ribbon*) & Troubleshooting per Bab:** Setiap bab modul diawali diagram alur 3 detik dan diakhiri tabel *Troubleshooting Cepat: Jika X Terjadi, Lakukan Y*.

---

## Review Focus

1. **Efektivitas Navigasi Masalah:** Saat user bingung ("Kenapa tombol mati? Kenapa uang lebih ke deposit?"), tabel troubleshooting di modul terkait harus langsung memberikan solusi dalam 10 detik.
2. **Kesesuaian Urutan Anotasi `①`, `②`, `③`:** Nomor pin merah pada gambar harus persis mencerminkan urutan langkah kerja nyata pada teks instruksi.
3. **Format Tanggal Bersih:** Memverifikasi seluruh dokumen tidak memuat tanggal statis (hanya tahun berjalan 2026 dan garis tanda tangan).
4. **Pencegahan Human Error Finansial:** Menampilkan kotak *Aturan Emas Finansial* berbingkai emas/merah untuk mencegah kesalahan input uang atau faktur.
5. **Kualitas Render PDF:** File PDF A4 tajam, rapi, tanpa potongan halaman canggung (*orphaned headers* atau gambar terbelah).

---

## File Structure

```text
c:\project\andara-erp\
├── docs/
│   ├── USER_MANUAL.md                                # Master Markdown diperbarui dengan kredensial, alur ribbon, & troubleshooting
│   ├── Buku_Panduan_Pengguna_CV_ANDARA.pdf           # Dokumen PDF A4 final resmi (est. 45-60 halaman, tanpa tanggal statis)
│   └── manual/
│       ├── template/
│       │   ├── manual-template.html                  # Template HTML A4 dengan anotasi lingkaran merah, zoom-insets, & tabel troubleshooting
│       │   └── print.css                             # CSS print media dengan styling visual ribbon, badge angka merah, & callout box
│       └── assets/
│           └── screenshots/                          # 30 base screenshots + annotated images dengan overlay pin merah & zoom-insets
└── scripts/
    └── manual/
        ├── annotate-screenshots.mjs                  # Skrip Playwright/Canvas untuk menambahkan overlay lingkaran merah bernomor & zoom callout
        └── build-pdf.mjs                             # Skrip kompilasi Playwright PDF
```

---

## Tasks

### Task 1: Pembuatan Skrip Anotasi Visual (Lingkaran Merah Bernomor & Zoom-Inset Callout)

**Files:**
- Create: `scripts/manual/annotate-screenshots.mjs`
- Target Output: `docs/manual/assets/screenshots/*_annotated.png`

**Interfaces:**
- Consumes: 30 base screenshots yang sudah tersimpan di `docs/manual/assets/screenshots/`.
- Produces: Gambar antarmuka yang diperkaya overlay lingkaran merah bernomor (`①`, `②`, `③`, `④`), panah penunjuk, serta kotak kaca pembesar (*zoom-in callout*) pada elemen-elemen penting (toggle potong DP, tabel alokasi, saldo deposit, dsb.).

- [ ] **Step 1: Rancang skrip overlay grafis Playwright/Canvas**
  Menggunakan Playwright browser context atau Sharp/Canvas untuk merender SVG/HTML overlay di atas screenshot yang memposisikan lingkaran merah berangka putih pada koordinat elemen tombol dan input.

- [ ] **Step 2: Generate anotasi untuk alur kerja utama**
  - Halaman Login: Pin `①` Username, Pin `②` Password, Pin `③` Masuk.
  - Halaman Dashboard: Zoom-inset 4 Kartu KPI Finansial.
  - Halaman Customer: Pin `①` Tombol Tambah, Pin `②` Form Modal PIC & NPWP.
  - Halaman SPH: Pin `①` Pilih Kegiatan, Pin `②` Centang Item, Pin `③` Diskon/Termin, Pin `④` Ajukan.
  - Halaman Faktur: Zoom-inset toggle *"Potong DP Terdahulu"* dan kotak retensi 5%.
  - Halaman Pembayaran: Pin `①` Nominal Transfer, Pin `②` Tabel Alokasi Multi-Faktur, Zoom-inset kotak *Excess Saldo Deposit*.
  - Halaman Kwitansi: Zoom-inset kotak kalimat terbilang rupiah otomatis.
  - Halaman Keamanan Role: Zoom-inset banner peringatan kepatuhan finansial Admin.

- [ ] **Step 3: Verifikasi seluruh gambar beranotasi tersimpan tajam**
  Memastikan gambar hasil anotasi jelas terbaca, kontras warna tinggi, dan nomor pin tidak menutupi teks penting.

- [ ] **Step 4: Commit aset gambar beranotasi**
  ```bash
  git add scripts/manual/annotate-screenshots.mjs docs/manual/assets/screenshots/*_annotated.png
  git commit -m "chore(manual): add automated visual numbered annotations and zoom callout generator"
  ```

---

### Task 2: Pembaruan Konten Master Markdown (`USER_MANUAL.md`) dengan Fitur Baru

**Files:**
- Modify: `docs/USER_MANUAL.md`

**Interfaces:**
- Consumes: Kredensial akun (`operator`/`operator123` & `admin`/`admin123`), instruksi tanggal blank, dan matriks troubleshooting.
- Produces: Master dokumentasi Markdown lengkap yang diperbarui.

- [ ] **Step 1: Hapus seluruh tanggal spesifik dan gantikan dengan placeholder garis resmi**
  Mengubah seluruh tanggal serah terima di Cover dan Lembar Pengesahan menjadi `Tanggal: .................... 2026`.

- [ ] **Step 2: Sisipkan Kotak Kartu Kredensial Login Resmi di Bab 1 & Panduan Cepat**
  Menampilkan tabel kredensial `operator` dan `admin` beserta rincian kewenangan dan pembatasan operasionalnya.

- [ ] **Step 3: Tambahkan "Pita Alur Kerja 3 Detik" di setiap awal bab**
  Membuat diagram alur horizontal teks/mermaid sederhana yang menunjukkan langkah cepat penyelesaian tugas pada modul tersebut.

- [ ] **Step 4: Lengkapi Tabel "Troubleshooting Cepat: Jika X Terjadi, Lakukan Y" di setiap bab**
  Menyajikan solusi untuk skenario kebingungan umum pengguna (tombol tidak bisa diklik, uang muka tidak terpotong, sisa transfer masuk deposit, dll.).

- [ ] **Step 5: Sisipkan Tabel Matriks Aksi Tombol ("Kalau Diklik Bakal Gimana")**
  Menjelaskan konsekuensi visual dan perubahan status/database saat setiap tombol ditekan.

- [ ] **Step 6: Commit pembaruan dokumen master manual**
  ```bash
  git add docs/USER_MANUAL.md
  git commit -m "docs(manual): update master manual with credentials card, workflow ribbons, and troubleshooting tables without static dates"
  ```

---

### Task 3: Desain Ulang Template HTML Cetak A4 (`manual-template.html` & `print.css`)

**Files:**
- Modify: `docs/manual/template/print.css`
- Modify: `docs/manual/template/manual-template.html`

**Interfaces:**
- Consumes: Konten `docs/USER_MANUAL.md` baru dan gambar beranotasi visual.
- Produces: Template cetak A4 elegan, komunikatif, dan siap kompilasi PDF.

- [ ] **Step 1: Tambahkan styling CSS untuk Pita Alur, Kotak Kredensial, dan Tabel Troubleshooting**
  - `.workflow-ribbon`: Pita alur horizontal modern berlatar navy/gold lembut.
  - `.credential-card`: Kartu elegan berbingkai ganda untuk username dan password akun.
  - `.troubleshoot-table`: Tabel berdinding kontras untuk tanya-jawab kendala cepat.
  - `.golden-rule-box`: Kotak peringatan aturan finansial beraksen emas.

- [ ] **Step 2: Perbarui struktur HTML `manual-template.html`**
  - Kosongkan tanggal spesifik pada Cover dan Lembar Pengesahan (gunakan format garis titik-titik tanda tangan).
  - Integrasikan gambar beranotasi pin merah `①`, `②`, `③` dan zoom-inset callout.
  - Masukkan pita alur di setiap bab dan tabel troubleshooting di setiap akhir bab.
  - Masukkan kotak kredensial resmi di Bab 1.

- [ ] **Step 3: Uji visual layout di browser lokal**
  Memastikan pergantian halaman (*page break*) rapi dan elemen visual tampil tajam.

- [ ] **Step 4: Commit pembaruan template cetak**
  ```bash
  git add docs/manual/template/
  git commit -m "feat(manual): update print template with credential card, workflow ribbons, and annotated visual layout"
  ```

---

### Task 4: Kompilasi Playwright PDF Edisi Lengkap & Verifikasi Akhir

**Files:**
- Modify: `scripts/manual/build-pdf.mjs`
- Target Output: `docs/Buku_Panduan_Pengguna_CV_ANDARA.pdf`

**Interfaces:**
- Consumes: Template HTML dan aset gambar beranotasi.
- Produces: Berkas PDF final resmi (est. 45–60 halaman A4) siap serah terima BAST.

- [ ] **Step 1: Eksekusi kompilasi PDF**
  Menjalankan `node scripts/manual/build-pdf.mjs` via Playwright Chromium.

- [ ] **Step 2: Verifikasi dokumen PDF final**
  - Memastikan tanggal spesifik sudah bersih/dikosongkan untuk penandatanganan.
  - Memastikan kredensial `operator` dan `admin` tercetak jelas.
  - Memastikan seluruh pin lingkaran merah bernomor dan zoom-inset terlihat kontras dan tajam.
  - Memastikan tabel troubleshooting per bab terbaca nyaman.

- [ ] **Step 3: Commit hasil PDF final ke repository**
  ```bash
  git add docs/Buku_Panduan_Pengguna_CV_ANDARA.pdf
  git commit -m "docs(manual): generate final official CV. ANDARA user manual PDF with visual annotations and troubleshooting guide"
  ```

---

## Verifikasi & Kriteria Keberhasilan (Acceptance Checklist)

- [x] **Format Tanggal Bersih:** Seluruh tanggal serah terima di Cover, Lembar Pengesahan, dan dokumen tidak mencantumkan tanggal spesifik (menggunakan placeholder garis tanda tangan resmi).
- [x] **Kredensial Login Resmi:** Akun `operator` (`operator123`) dan `admin` (`admin123`) tercantum jelas di Bab 1 beserta batas wewenangnya.
- [x] **Anotasi Urutan Aksi:** Screenshot prosedur operasional dilengkapi lingkaran merah bernomor urut (`①`, `②`, `③`) yang berkorespondensi langsung dengan teks langkah kerja.
- [x] **Kaca Pembesar (Zoom-Inset):** Elemen-elemen kecil yang sering membingungkan ditampilkan dengan zoom-inset berbingkai pembesar.
- [x] **Pita Alur Kerja 3 Detik:** Setiap bab memiliki diagram alur cepat di awal pembahasan.
- [x] **Kamus Masalah Cepat (Troubleshooting):** Setiap modul memiliki tabel "Jika Masalah Ini Terjadi, Lakukan Langkah Ini".
- [x] **Kualitas PDF:** Dokumen A4 berstandar korporat profesional, tajam, siap dicetak fisik maupun diserahkan dalam bentuk PDF digital.
