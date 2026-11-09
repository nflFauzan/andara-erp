# BUKU PANDUAN PENGGUNAAN SISTEM CV. ANDARA
## PEDOMAN OPERASIONAL LENGKAP BERDASARKAN PERAN (ROLE-BASED MANUAL)
**Versi Aplikasi:** 1.0 Final — **Tahun Rilis:** 2026  
**Dokumen Serah Terima Resmi (BAST):** Standar Operasional Prosedur (SOP) Staf & Manajemen  
**Alamat Portal Produksi:** [https://cvandaraerp.web.id](https://cvandaraerp.web.id)  
**Tanggal Pengesahan:** ................................... 2026

---

# LEMBAR PENGESAHAN DOKUMEN & HAK CIPTA

Buku Panduan Penggunaan (*User Manual & Handover Guide*) ini disusun sebagai bagian tak terpisahkan dari Berita Acara Serah Terima (BAST) pekerjaan pengembangan perangkat lunak **Sistem Manajemen Operasional & Transaksi CV. ANDARA**. Dokumen ini menjadi rujukan baku operasional (*Standard Operating Procedure / SOP*) bagi seluruh jajaran manajemen eksekutif, staf kasir/keuangan, dan administrator operasional lapangan.

| Pihak Pengembang Perangkat Lunak | Pihak Pemilik Sistem / Klien |
| :--- | :--- |
| **Tim Pengembang Sistem CV. ANDARA** | **Manajemen CV. ANDARA** |
| Tanda Tangan: ____________________ | Tanda Tangan: ____________________ |
| Tanggal: ................................... 2026 | Tanggal: ................................... 2026 |

---

# KARTU KREDENSIAL PENGGUNA RESMI (*DEFAULT ACCESS CARDS*)

Sistem CV. ANDARA dilengkapi dua akun bawaan resmi sesuai dengan pemisahan tugas (*separation of duties*). Simpan dan gunakan kredensial ini dengan bijak:

| Peran (Role) | Nama Pengguna (*Username*) | Kata Sandi (*Password*) | Lingkup Wewenang & Batasan Akses Sistem |
| :--- | :--- | :--- | :--- |
| **OPERATOR** | `operator` | `operator123` | **Hak Akses Penuh Finansial & Kasir:**<br>Berwenang mencatat penerimaan kas/bank, mengunggah bukti transfer, mengalokasikan pembayaran ke faktur, mencairkan atau memotong saldo deposit pelanggan, dan mengelola seluruh transaksi operasional. |
| **ADMIN** | `admin` | `admin123` | **Hak Akses Operasional Lapangan (Non-Kasir):**<br>Berwenang mengelola data customer, membuat proyek kegiatan, katalog item pekerjaan, surat penawaran harga (SPH), dan menerbitkan faktur penjualan.<br>**Batasan Ketat:** Terkunci dalam mode *Read-Only* dari transaksi kas masuk, pencatatan pembayaran, dan pemotongan saldo deposit. |

---

# DAFTAR ISI PANDUAN

- [BAB 1: PENGENALAN DAN ARSITEKTUR SISTEM CV. ANDARA](#bab-1-pengenalan-dan-arsitektur-sistem-cv-andara)
  - 1.1 Sekilas Mengenai Sistem CV. ANDARA
  - 1.2 Peta Besar Rantai Bisnis 9 Simpul & 4 Filosofi Transaksi
  - 1.3 Prinsip Pengendalian Finansial & Pemisahan Wewenang (Separation of Duties)
  - 1.4 Matriks Hak Akses & Pembagian Wewenang (RBAC Matrix)
  - 1.5 Akun Standar Pengguna (Default Access Cards)
  - 1.6 Alur Akses Awal: Login, Error Handling & Mode Tema (Dark/Light)
- [BAB 2: PANDUAN OPERASIONAL PERAN ADMIN (OPERASIONAL PROYEK & PENAGIHAN)](#bab-2-panduan-operasional-peran-admin-operasional-proyek--penagihan)
  - 2.1 Profil Peran & Navigasi Sidebar Admin
  - 2.2 Dashboard Khusus Admin
  - 2.3 Skenario 1: Pendaftaran Master Customer Baru (Client Profiling)
  - 2.4 Skenario 2: Pencarian & Pemeliharaan Data Mitra (Customer Inquiry & Edit)
  - 2.5 Skenario 3: Pembuatan Kegiatan/Proyek Lapangan Baru
  - 2.6 Skenario 4: Inventarisasi Rincian Item Pekerjaan (Volume × Tarif)
  - 2.7 Skenario 5: Pengelolaan Katalog Tarif Standar (Bahan Baku, Jasa, Alat)
  - 2.8 Skenario 6: Pembuatan Dokumen Surat Penawaran Harga (SPH) dari Kegiatan
  - 2.9 Skenario 7: Pengajuan SPH ke Pelanggan & Alur Persetujuan (Approval Flow)
  - 2.10 Skenario 8: Penerbitan SPH Addendum (Pekerjaan Tambah/Kurang Lapangan)
  - 2.11 Skenario 9: Penerbitan Faktur Penjualan Sekaligus (Pelunasan 100%)
  - 2.12 Skenario 10: Penerbitan Faktur Termin Bertahap (DP 30%, Progres 50% Potong DP, Pelunasan 20%)
  - 2.13 Skenario 11: Penerbitan Faktur Gabungan (Konsolidasi Multi-SPH dalam 1 Faktur)
  - 2.14 Skenario 12: Penagihan Retensi Konstruksi (Masa Pemeliharaan 5%)
  - 2.15 Skenario 13: Konfigurasi Pola Format Penomoran Dokumen Otomatis
  - 2.16 Skenario 14: Pengawasan Status Sistem & Proteksi Akses Finansial
- [BAB 3: PANDUAN OPERASIONAL PERAN OPERATOR (KASIR & FINANSIAL)](#bab-3-panduan-operasional-peran-operator-kasir--finansial)
  - 3.1 Profil Peran & Navigasi Sidebar Operator
  - 3.2 Dashboard Khusus Operator
  - 3.3 Skenario 1: Pencatatan Pembayaran Masuk Kas/Bank & Upload Bukti Transfer
  - 3.4 Skenario 2: Alokasi Pelunasan Faktur Tunggal
  - 3.5 Skenario 3: Alokasi Multi-Faktur Sekaligus (1 Transfer Melunasi Banyak Faktur)
  - 3.6 Skenario 4: Penanganan Pembayaran Lebih (Overpayment) & Otomasi Masuk Saldo Deposit
  - 3.7 Skenario 5: Pembayaran Kombinasi (Split Funding: Kas Baru + Potong Saldo Deposit)
  - 3.8 Skenario 6: Monitoring Buku Kas Deposit Pelanggan (Buku Besar Ledger)
  - 3.9 Skenario 7: Pengembalian Sisa Dana Deposit Pelanggan (Deposit Refund)
  - 3.10 Skenario 8: Penerbitan & Cetak Kwitansi Tanda Terima Resmi
  - 3.11 Skenario 9: Rekapitulasi Laporan Keuangan Eksekutif & Ekspor Excel (.xlsx)
- [BAB 4: PANDUAN MANAJEMEN & PIMPINAN (EXECUTIVE MONITORING & AUDIT)](#bab-4-panduan-manajemen--pimpinan-executive-monitoring--audit)
  - 4.1 Pemantauan Kesehatan Finansial & Portofolio Proyek CV. ANDARA
  - 4.2 Analisis Piutang Tertunggak (Aging Receivables) per Customer
  - 4.3 Evaluasi Mutasi Kas Masuk & Saldo Titipan Deposit Mengendap
  - 4.4 Pengawasan Integritas Data & Jejak Audit (Audit Trail Compliance)
- [BAB 5: SKENARIO LENGKAP END-TO-END (CROSS-ROLE LIVING WORKFLOWS)](#bab-5-skenario-lengkap-end-to-end-cross-role-living-workflows)
  - 5.1 Alur Hidup Proyek Standar: Dari Survei Lapangan Hingga Kas Lunas
  - 5.2 Alur Proyek Konstruksi Bertahap (Termin DP 30%, Progres 50% Potong DP, Pelunasan 20%)
  - 5.3 Alur Kelebihan Pembayaran & Investasi Ulang Deposit (Overpayment to Split Funding)
- [BAB 6: PANDUAN PEMECAHAN MASALAH (TROUBLESHOOTING & FAQ)](#bab-6-panduan-pemecahan-masalah-troubleshooting--faq)
  - 6.1 Matriks Penanganan Galat & Validasi Formulir
  - 6.2 Prosedur Darurat Gangguan Jaringan / Server Offline
  - 6.3 Kontak Bantuan Teknis & Garansi Pemeliharaan

---

# BAB 1: PENGENALAN DAN ARSITEKTUR SISTEM CV. ANDARA

## 1.1 Sekilas Mengenai Sistem CV. ANDARA
Sistem Manajemen Operasional & Transaksi CV. ANDARA adalah platform tata kelola terintegrasi berbasis web (*enterprise resource planning / ERP*) yang dibangun khusus untuk memodernisasi seluruh siklus bisnis di CV. ANDARA. Sistem ini menghubungkan pekerjaan survei fisik di lapangan, penyusunan estimasi rincian biaya, penerbitan surat penawaran harga resmi (SPH), penagihan faktur bertahap (termin uang muka & progres fisik), pencatatan penerimaan kas bank, pencairan deposit pelanggan (*split funding*), hingga otomatisasi pencetakan kwitansi sah dan pelaporan eksekutif.

## 1.2 Peta Besar Rantai Bisnis 9 Simpul & 4 Filosofi Transaksi

```mermaid
flowchart LR
    A["1. CUSTOMER<br>(Data Mitra/Klien)"] --> B["2. KEGIATAN<br>(Rencana Kerja & Item)"]
    B --> C["3. SPH<br>(Penawaran Biaya)"]
    C --> D["4. FAKTUR<br>(Tagihan Invoice/Termin)"]
    D --> E["5. PEMBAYARAN<br>(Kas Masuk/Transfer)"]
    E --> F["6. ALOKASI FAKTUR<br>(Pelunasan Piutang)"]
    E --> G["7. DEPOSIT<br>(Kelebihan Bayar)"]
    F --> H["8. KWITANSI<br>(Bukti Sah Pembayaran)"]
    G --> D
    F & G --> I["9. REKAP & DASHBOARD<br>(Laporan Eksekutif)"]
```

### Empat Filosofi Rantai Transaksi Sistem:
1. **Mengapa Kegiatan dibuat sebelum SPH?** Tim teknis lapangan melakukan survei dan menginventarisasi kebutuhan material/jasa (Kegiatan & Item). Setelah angka riil terkumpul di database, barulah tim administrasi menerbitkan Surat Penawaran Harga (SPH) resmi kepada calon pelanggan tanpa risiko salah hitung manual.
2. **Mengapa SPH harus Disetujui (Approved) sebelum diterbitkan Faktur?** Untuk menjamin kepastian hukum penagihan. Faktur tidak boleh diterbitkan secara sepihak sebelum kesepakatan harga dan spesifikasi disetujui resmi oleh klien.
3. **Mengapa 1 SPH bisa dipecah menjadi beberapa Faktur?** Proyek bernilai besar di CV. ANDARA seringkali menggunakan skema pembayaran bertahap (Uang Muka / DP 30%, Termin Progres Fisik 50%, dan Pelunasan 20%). Sistem mendukung penagihan termin persentase dengan proteksi anti-double billing.
4. **Mengapa kelebihan transfer otomatis masuk ke Deposit Customer?** Sesuai standar tata kelola keuangan (*good corporate governance*), uang lebih yang ditransfer klien adalah dana titipan sah yang tercatat di buku kas CV. ANDARA. Saldo ini siap dipotongkan untuk tagihan proyek berikutnya (*Split Funding*) atau dikembalikan (*refund*).

## 1.3 Prinsip Pengendalian Finansial & Pemisahan Wewenang (Separation of Duties)
Salah satu pilar integritas tertinggi pada sistem CV. ANDARA adalah **Pemisahan Wewenang Nyata (*Separation of Duties / Four-Eyes Principle*)**. Dalam tata kelola keuangan yang sehat, pihak yang membuat tagihan proyek (Admin) tidak boleh merangkap sebagai pihak yang menerima uang fisik atau memutasi kas masuk (Operator Kasir).

> [!CAUTION]
> **Aturan Keamanan Finansial (AGENTS.md Bagian 11):**  
> Staf ber-role ADMIN memiliki wewenang penuh membuat proyek, SPH, dan faktur tagihan, namun **dilarang keras mencatat penerimaan kas, mengalokasikan pembayaran, atau memotong saldo deposit pelanggan**. Sistem backend Spring Boot memblokir upaya mutasi kas oleh Admin dengan status keamanan `403 Forbidden`.

## 1.4 Matriks Hak Akses & Pembagian Wewenang (RBAC Matrix)

| Menu Navigasi Sidebar | Role OPERATOR (Kasir) | Role ADMIN (Proyek) | Keterangan Kebijakan Sistem |
| :--- | :---: | :---: | :--- |
| **Dashboard Utama** | ✅ Akses Penuh | ✅ Akses Penuh | Tampilan KPI disesuaikan wewenang |
| **Master Pelanggan (Customer)** | ✅ Akses Penuh | ✅ Akses Penuh | Kelola database profil mitra |
| **Kegiatan & Item Pekerjaan** | ✅ Akses Penuh | ✅ Akses Penuh | Inventarisasi volume & tarif proyek |
| **Katalog Tarif Master** | ✅ Akses Penuh | ✅ Akses Penuh | Standardisasi tarif bahan & jasa |
| **Penawaran Harga (SPH)** | ✅ Akses Penuh | ✅ Akses Penuh | Buat, ajukan, dan setujui SPH |
| **Faktur Penjualan (Invoice)** | ✅ Akses Penuh | ✅ Akses Penuh | Terbitkan faktur termin & pelunasan |
| **Pembayaran Masuk (Kas/Bank)** | ✅ Akses Penuh | ❌ Terkunci (Read-Only) | Admin dilarang memutasi transaksi kas |
| **Deposit Customer (Buku Kas)** | ✅ Akses Penuh | ❌ Terkunci (Read-Only) | Admin dilarang memotong saldo titipan |
| **Kwitansi Resmi & Rekap** | ✅ Akses Penuh | ✅ Akses Penuh | Admin dapat melihat dan mencetak |
| **Konfigurasi Format Nomor** | ✅ Akses Penuh | ✅ Akses Penuh | Atur pola penomoran surat resmi |

## 1.5 Alur Akses Awal: Login, Error Handling & Mode Tema (Dark/Light)

```
[1. Buka cvandaraerp.web.id] ──> [2. Masukkan Username & Password] ──> [3. Klik Masuk] ──> [4. Tiba di Dashboard]
```

![Halaman Login Utama](manual/assets/screenshots/01_login_page.png)  
*Gambar 1.1: Halaman Login Autentikasi Pengguna Sistem CV. ANDARA*

![Validasi Error Login](manual/assets/screenshots/02_login_error_validation.png)  
*Gambar 1.2: Peringatan Sistem jika Form Kosong atau Kredensial Tidak Sesuai*

![Login Dark Mode](manual/assets/screenshots/31_login_dark_mode.png)  
*Gambar 1.3: Tampilan Antarmuka Login dalam Mode Gelap (Dark Theme)*

---

# BAB 2: PANDUAN OPERASIONAL PERAN ADMIN (OPERASIONAL PROYEK & PENAGIHAN)

## 2.1 Profil Peran & Navigasi Sidebar Admin
Administrator Operasional bertanggung jawab atas pencatatan harian data mitra rekanan (*clients*), proyek pekerjaan lapangan, inventarisasi volume dan tarif item pekerjaan, penerbitan Surat Penawaran Harga (SPH), serta penerbitan Faktur Penjualan (Invoices) bertahap.

![Dashboard Admin](manual/assets/screenshots/29_dashboard_admin.png)  
*Gambar 2.1: Tampilan Dashboard Operasional Pengguna Role Admin*

## 2.2 Skenario 1: Pendaftaran Master Customer Baru (Client Profiling)
Setiap proyek baru wajib terikat pada satu mitra yang terdaftar di basis data Master Pelanggan.

![Daftar Pelanggan](manual/assets/screenshots/05_customer_list.png)  
*Gambar 2.2: Tabel Master Pelanggan Lengkap dengan Pencarian Instan dan Monitoring Saldo Deposit*

![Modal Tambah Customer](manual/assets/screenshots/06_customer_create_modal.png)  
*Gambar 2.3: Formulir Modal Pendaftaran Customer Baru*

| Kolom Input | Status | Contoh Isian | Dampak / Aturan Pengisian |
| :--- | :--- | :--- | :--- |
| **Kode Pelanggan** | Wajib | `CUST-001` | Identitas unik sistem untuk relasi transaksi faktur. |
| **Nama Customer** | Wajib | PT. Mahakarya Citra Sejahtera | Nama resmi instansi yang tercetak di KOP penawaran dan faktur. |
| **Kontak PIC** | Wajib | Bambang Wijaya | Nama staf rekanan untuk konfirmasi penagihan dan surat jalan. |
| **Telepon / WhatsApp** | Wajib | 021-5551234 / 08123456789 | Nomor aktif untuk pengiriman notifikasi invoice. |
| **Alamat Kantor** | Wajib | Gedung Mahakarya Lt. 12, Jakarta | Alamat tujuan fisik pengiriman surat tagihan resmi. |
| **Email Resmi** | Opsional | finance@mahakarya.co.id | Tujuan pengiriman softcopy invoice PDF digital. |

## 2.3 Skenario 2: Pencarian & Pemeliharaan Data Mitra (Customer Inquiry & Edit)
![Detail Profil Pelanggan](manual/assets/screenshots/07_customer_detail_profile.png)  
*Gambar 2.4: Informasi Profil Pelanggan Lengkap, Riwayat Proyek, dan Saldo Deposit Mengendap*

## 2.4 Skenario 3 & 4: Pembuatan Kegiatan & Inventarisasi Item Lapangan
![Daftar Kegiatan Proyek](manual/assets/screenshots/08_kegiatan_list.png)  
*Gambar 2.5: Daftar Kegiatan Proyek Lapangan yang Sedang Berjalan*

![Detail Item Pekerjaan Kegiatan](manual/assets/screenshots/09_kegiatan_detail_items.png)  
*Gambar 2.6: Tabel Rincian Item Pekerjaan, Volume, Satuan, dan Harga Satuan*

$$\text{Subtotal Item} = \text{Volume Fisik} \times \text{Harga Satuan (Rp)}$$

## 2.5 Skenario 5: Pengelolaan Database Katalog Tarif Master
![Katalog Master Item dan Tarif](manual/assets/screenshots/10_item_catalog_list.png)  
*Gambar 2.7: Database Master Katalog Bahan Material, Sewa Alat, dan Jasa Tenaga Kerja*

## 2.6 Skenario 6 & 7: Pembuatan SPH & Alur Persetujuan (Approval Flow)
![Daftar Dokumen SPH](manual/assets/screenshots/11_sph_list.png)  
*Gambar 2.8: Direktori Dokumen SPH dengan Status (Draft, Diajukan, Disetujui, Addendum)*

![Form Buat SPH](manual/assets/screenshots/12_sph_create_form.png)  
*Gambar 2.9: Formulir Penarikan Item Kegiatan Menjadi Dokumen Penawaran Formal*

![Detail SPH](manual/assets/screenshots/13_sph_detail_view.png)  
*Gambar 2.10: Halaman Detail Dokumen SPH dengan Tombol Ajukan, Setujui, dan Cetak PDF*

![Format Cetak SPH](manual/assets/screenshots/14_sph_print_preview.png)  
*Gambar 2.11: Dokumen Cetak Resmi SPH KOP CV. ANDARA Lengkap dengan Kolom Tanda Tangan*

## 2.7 Skenario 8 s/d 12: Penagihan Faktur Penjualan (Termin DP, Progres, & Retensi)
![Daftar Faktur Penjualan](manual/assets/screenshots/15_invoice_list.png)  
*Gambar 2.12: Daftar Faktur Penjualan dengan Tagihan, Terbayar, dan Sisa Piutang*

![Form Pembuatan Faktur](manual/assets/screenshots/16_invoice_create_from_sph.png)  
*Gambar 2.13: Form Pembuatan Faktur Mendukung Termin Persentase & Potongan DP Terdahulu*

![Detail Faktur Penjualan](manual/assets/screenshots/17_invoice_detail_view.png)  
*Gambar 2.14: Rincian Faktur Penjualan dengan Riwayat Alokasi Pembayaran Kas & Status Piutang*

![Format Cetak Faktur](manual/assets/screenshots/18_invoice_print_preview.png)  
*Gambar 2.15: Dokumen Cetak Invoice Resmi CV. ANDARA dengan Rekening Bank & QR Code*

## 2.8 Skenario 13 & 14: Konfigurasi Penomoran & Proteksi Role Admin
![Konfigurasi Penomoran Dokumen](manual/assets/screenshots/27_numbering_settings.png)  
*Gambar 2.16: Formulir Konfigurasi Pola Format Penomoran Dokumen Otomatis*

![Proteksi Akses Pembayaran Admin](manual/assets/screenshots/30_admin_restricted_payment.png)  
*Gambar 2.17: Banner Peringatan Kepatuhan Regulasi Finansial saat Admin Membuka Modul Kas*

---

# BAB 3: PANDUAN OPERASIONAL PERAN OPERATOR (KASIR & FINANSIAL)

## 3.1 Profil Peran & Dashboard Khusus Operator
Petugas Operator Keuangan (*Cashier & Finance*) memegang wewenang penuh atas penerimaan uang tunai dan transfer bank riil, pengunggahan bukti bayar, alokasi settlement ke faktur piutang, pengelolaan buku kas mutasi deposit pelanggan (*deposit ledger*), dan penerbitan bukti kwitansi tanda terima sah.

![Dashboard Utama Operator](manual/assets/screenshots/03_dashboard_operator.png)  
*Gambar 3.1: Tampilan Dashboard Eksekutif Pengguna Role Operator*

![Detail Kartu KPI Keuangan](manual/assets/screenshots/04_dashboard_metrics_detail.png)  
*Gambar 3.2: Rincian Kartu Metrik KPI Finansial, Likuiditas Kas, dan Sisa Piutang*

## 3.2 Skenario 1 & 2: Pencatatan Kas Masuk & Alokasi Faktur Tunggal
![Daftar Pembayaran Masuk](manual/assets/screenshots/19_payment_list.png)  
*Gambar 3.3: Riwayat Transaksi Kas dan Transfer Bank yang Terkonfirmasi*

![Form Catat Pembayaran](manual/assets/screenshots/20_payment_create_form.png)  
*Gambar 3.4: Formulir Catat Pembayaran dengan Upload Bukti Transfer dan Pilihan Sumber Dana*

## 3.3 Skenario 3 & 4: Alokasi Multi-Faktur & Kelebihan Bayar Masuk Deposit
![Alokasi Pembayaran dan Excess Deposit](manual/assets/screenshots/21_payment_allocation_excess.png)  
*Gambar 3.5: Alokasi Pelunasan Multi-Faktur dan Otomasi Kelebihan Bayar Masuk Saldo Deposit*

![Detail Pembayaran Masuk](manual/assets/screenshots/22_payment_detail_view.png)  
*Gambar 3.6: Rincian Pembayaran Masuk Terkonfirmasi dengan Bukti Transfer dan Daftar Faktur Terpotong*

$$\sum \text{Alokasi Pembayaran ke Faktur} \le \text{Nominal Pembayaran Diterima}$$

## 3.4 Skenario 5, 6, & 7: Split Funding, Buku Kas Deposit, & Refund
![Buku Kas Mutasi Deposit](manual/assets/screenshots/23_deposit_ledger_list.png)  
*Gambar 3.7: Buku Kas Mutasi Saldo Deposit Customer (DEPOSIT_IN, DEPOSIT_USED, DEPOSIT_REFUND)*

$$\text{Saldo Deposit} = \sum \text{DEPOSIT\_IN} - \sum \text{DEPOSIT\_USED} - \sum \text{DEPOSIT\_REFUND}$$

## 3.5 Skenario 8: Penerbitan & Cetak Kwitansi Tanda Terima Resmi
![Daftar Kwitansi Resmi](manual/assets/screenshots/24_receipt_list.png)  
*Gambar 3.8: Daftar Seluruh Dokumen Kwitansi Tanda Terima Resmi CV. ANDARA*

![Format Cetak Kwitansi Resmi](manual/assets/screenshots/25_receipt_detail_print.png)  
*Gambar 3.9: Lembar Kwitansi Resmi CV. ANDARA dengan Terbilang Rupiah Otomatis & Kolom Bea Meterai*

## 3.6 Skenario 9: Rekapitulasi Laporan Keuangan Eksekutif & Ekspor Excel
![Rekapitulasi Keuangan dan Filter](manual/assets/screenshots/26_rekap_dashboard_filter.png)  
*Gambar 3.10: Layar Rekap Keuangan dengan Filter Tanggal & Tombol Ekspor Spreadsheet (.xlsx)*

![Rekap Filtered View](manual/assets/screenshots/32_rekap_filtered_view.png)  
*Gambar 3.11: Agregasi Laporan Keuangan dengan Filter Customer dan Rentang Tanggal Terpilih*

---

# BAB 4: PANDUAN MANAJEMEN & PIMPINAN (EXECUTIVE MONITORING & AUDIT)

## 4.1 Pemantauan Portofolio Finansial & Piutang Tertunggak (Aging Receivables)
![Customer Statement View](manual/assets/screenshots/33_customer_statement_view.png)  
*Gambar 4.1: Lembar Laporan Rekening Koran Piutang dan Saldo Deposit per Mitra Pelanggan*

## 4.2 Pengawasan Integritas Data & Jejak Audit (Audit Trail Compliance)
![Status Server dan Database](manual/assets/screenshots/28_system_status.png)  
*Gambar 4.2: Halaman Status Kesehatan Server REST API, Database PostgreSQL, dan Storage R2*

---

# BAB 5: SKENARIO LENGKAP END-TO-END (CROSS-ROLE LIVING WORKFLOWS)

### 5.1 Alur Hidup Proyek Standar: Dari Survei Lapangan Hingga Kas Lunas
1. **Tim Lapangan & Admin:** Melakukan survei fisik di lokasi klien, membuat data **Customer** baru, lalu membuat data **Kegiatan** dan memasukkan rincian item (volume &times; harga satuan).
2. **Admin:** Menarik item kegiatan ke dalam dokumen **SPH** &rarr; Mengklik *"Ajukan Penawaran"* untuk dikirimkan ke calon pelanggan.
3. **Klien / Pihak Mitra:** Menyetujui harga dan menandatangani surat pesanan.
4. **Admin:** Mengubah status SPH menjadi *"Disetujui (Approved)"* &rarr; Menerbitkan **Faktur Penjualan** resmi berkop CV. ANDARA dan mengirimkannya ke finance klien.
5. **Klien:** Mentransfer pembayaran ke rekening bank CV. ANDARA.
6. **Operator Kasir:** Membuka menu **Pembayaran Masuk** &rarr; Mencatat transfer bank, mengunggah bukti transfer, dan mengalokasikan dana ke faktur tersebut.
7. **Sistem:** Otomatis menerbitkan dokumen **Kwitansi Sah** ber-terbilang rupiah otomatis, mengubah status faktur menjadi **LUNAS**, dan memperbarui metrik kas pada **Dashboard Eksekutif**.

### 5.2 Alur Proyek Konstruksi Bertahap (Termin DP 30%, Progres 50% Potong DP, Pelunasan 20%)
1. **Admin:** Menerbitkan Faktur 1 (mode `TERMIN_PERCENTAGE` 30%) untuk uang muka.
2. **Operator:** Menerima transfer DP 30%, mengalokasikan ke Faktur 1 (Status: LUNAS), kwitansi DP terbit.
3. **Admin:** Saat progres fisik mencapai 50%, terbitkan Faktur 2 (50%) dan **centang Potong DP Terdahulu**. Sistem otomatis memotong uang muka proporsional agar tidak tertagih ganda.
4. **Operator:** Menerima transfer termin kedua, mengalokasikan dana ke Faktur 2 (Status: LUNAS).
5. **Admin:** Menerbitkan Faktur 3 untuk pelunasan 20% sisa pekerjaan fisik.
6. **Operator:** Melunasi Faktur 3. Seluruh proyek selesai tuntas tanpa selisih pembukuan.

### 5.3 Alur Kelebihan Pembayaran & Investasi Ulang Deposit (*Split Funding*)
1. **Operator:** Menemukan klien mentransfer Rp 40 jt untuk faktur Rp 38,5 jt. Operator mengalokasikan Rp 38,5 jt ke faktur (LUNAS), sisa Rp 1,5 jt otomatis masuk ke saldo deposit pelanggan via `DEPOSIT_IN`.
2. **Admin:** Di bulan berikutnya menerbitkan faktur proyek baru senilai Rp 10 jt untuk klien yang sama.
3. **Operator:** Menerima transfer baru Rp 8,5 jt dari klien. Pada form pembayaran, Operator memasukkan transfer baru Rp 8,5 jt ditambah centang potong saldo deposit Rp 1,5 jt (*Split Funding*). Faktur baru langsung LUNAS dan saldo deposit terpotong via `DEPOSIT_USED`.

---

# BAB 6: PANDUAN PEMECAHAN MASALAH (TROUBLESHOOTING & FAQ)

| Kendala Operasional | Akar Penyebab | Langkah Solusi Konkret |
| :--- | :--- | :--- |
| Tombol *"Buat Faktur"* tidak muncul pada dokumen SPH | Status penawaran SPH masih berada dalam status `DRAFT` atau `DIAJUKAN`. | Klik tombol hijau **"Setujui SPH (Approve)"** terlebih dahulu agar status berubah menjadi `APPROVED`. |
| Tombol *"Simpan Pembayaran"* terkunci / berwarna abu-abu | Anda sedang masuk menggunakan akun dengan role `admin`. | Logout dari sistem, lalu login menggunakan akun `operator` (password: `operator123`). |
| Tagihan termin kedua terlalu besar / DP tidak terpotong | Staf lupa mencentang opsi *"Potong DP Terdahulu"* saat membuat invoice. | Buka edit faktur, centang opsi "Potong DP Terdahulu", lalu pilih nomor faktur DP sebelumnya. |
| Klien transfer Rp 40 jt untuk tagihan Rp 38,5 jt, ke mana selisih Rp 1,5 jt? | Sistem mendeteksi overpayment dan memindahkannya ke saldo titipan klien. | Buka menu **Deposit Customer**, saldo Rp 1,5 juta otomatis tercatat aman di akun klien tersebut. |
| Nomor dokumen meloncat saat terjadi pembatalan transaksi | Sistem menggunakan sequence locking anti-duplikasi nomor surat. | Kondisi ini wajar (*by design*), nomor yang sudah pernah diterbitkan tidak boleh dipakai ulang demi audit trail. |

---

*Buku Panduan Penggunaan Sistem ini diterbitkan secara resmi oleh Tim Pengembang untuk CV. ANDARA sebagai kelengkapan Berita Acara Serah Terima (BAST). Seluruh hak cipta dilindungi undang-undang.*
