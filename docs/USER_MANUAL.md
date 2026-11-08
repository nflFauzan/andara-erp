# BUKU PANDUAN PENGGUNA (USER MANUAL & HANDOVER GUIDE)
## SISTEM MANAJEMEN OPERASIONAL & TRANSAKSI CV. ANDARA
**Versi:** 1.0 Final — **Tahun Rilis:** 2026  
**Dokumen Serah Terima Resmi (BAST):** Panduan Operasional Staf & Manajemen  
**Alamat Sistem Produksi:** [https://cvandaraerp.web.id](https://cvandaraerp.web.id)  
**Tanggal Dokumen:** ................................... 2026

---

# LEMBAR PENGESAHAN DOKUMEN

Buku Panduan Pengguna ini disusun sebagai bagian tak terpisahkan dari Berita Acara Serah Terima (BAST) pekerjaan pengembangan perangkat lunak **Sistem Manajemen Operasional & Transaksi CV. ANDARA**. Dokumen ini menjadi rujukan baku operasional (*Standard Operating Procedure / SOP*) bagi seluruh jajaran manajemen, staf operator keuangan, dan administrator lapangan.

| Pihak Pengembang | Pihak Pemilik Sistem / Klien |
| :--- | :--- |
| **Tim Pengembang Perangkat Lunak** | **Manajemen CV. ANDARA** |
| Tanda Tangan: ____________________ | Tanda Tangan: ____________________ |
| Tanggal: ................................... 2026 | Tanggal: ................................... 2026 |

---

# KARTU KREDENSIAL LOGIN RESMI (*DEFAULT ACCESS CARDS*)

Sistem CV. ANDARA dilengkapi dua akun bawaan resmi sesuai dengan pemisahan tugas (*separation of duties*). Simpan dan gunakan kredensial ini dengan bijak:

| Peran (Role) | Nama Pengguna (*Username*) | Kata Sandi (*Password*) | Lingkup Wewenang & Batasan Akses |
| :--- | :--- | :--- | :--- |
| **OPERATOR** | `operator` | `operator123` | **Hak Akses Penuh Finansial & Kasir:**<br>Berwenang mencatat penerimaan kas/bank, mengunggah bukti transfer, mengalokasikan pembayaran ke faktur, mencairkan atau memotong saldo deposit pelanggan, dan mengelola seluruh transaksi operasional. |
| **ADMIN** | `admin` | `admin123` | **Hak Akses Operasional Lapangan (Non-Kasir):**<br>Berwenang mengelola data customer, membuat proyek kegiatan, katalog item pekerjaan, surat penawaran harga (SPH), dan menerbitkan faktur penjualan.<br>**Batasan Ketat:** Terkunci dalam mode *Read-Only* dari transaksi kas masuk, pencatatan pembayaran, dan pemotongan saldo deposit. |

---

# DAFTAR ISI

- [Peta Besar Alur Bisnis CV. ANDARA (Dari Proyek Menjadi Kas Lunas)](#peta-besar-alur-bisnis-cv-andara)
- [Bab 1: Pendahuluan, Hak Akses & Autentikasi Pengguna](#bab-1-pendahuluan-hak-akses--autentikasi-pengguna)
- [Bab 2: Navigasi Antarmuka & Dashboard Eksekutif](#bab-2-navigasi-antarmuka--dashboard-eksekutif)
- [Bab 3: Manajemen Master Data Customer (Pelanggan)](#bab-3-manajemen-master-data-customer-pelanggan)
- [Bab 4: Manajemen Kegiatan/Proyek & Katalog Item Pekerjaan](#bab-4-manajemen-kegiatanproyek--katalog-item-pekerjaan)
- [Bab 5: Pembuatan & Pengelolaan Surat Penawaran Harga (SPH)](#bab-5-pembuatan--pengelolaan-surat-penawaran-harga-sph)
- [Bab 6: Pembuatan Faktur Penjualan (Invoice) & Penagihan Bertahap](#bab-6-pembuatan-faktur-penjualan-invoice--penagihan-bertahap)
- [Bab 7: Pencatatan Pembayaran Masuk & Alokasi Pelunasan Faktur](#bab-7-pencatatan-pembayaran-masuk--alokasi-pelunasan-faktur)
- [Bab 8: Pengelolaan Deposit Pelanggan & Buku Kas (Ledger)](#bab-8-pengelolaan-deposit-pelanggan--buku-kas-ledger)
- [Bab 9: Penerbitan & Cetak Kwitansi Resmi](#bab-9-penerbitan--cetak-kwitansi-resmi)
- [Bab 10: Rekapitulasi Laporan Keuangan Eksekutif & Ekspor Excel](#bab-10-rekapitulasi-laporan-keuangan-eksekutif--ekspor-excel)
- [Bab 11: Konfigurasi Format Penomoran Dokumen Otomatis](#bab-11-konfigurasi-format-penomoran-dokumen-otomatis)
- [Bab 12: Panduan Pemecahan Masalah (Troubleshooting & FAQ)](#bab-12-panduan-pemecahan-masalah-troubleshooting--faq)
- [Lampiran Khusus: Panduan Praktis 8 Studi Kasus Transaksi Riil Lapangan](#lampiran-khusus-panduan-praktis-8-studi-kasus-transaksi-riil-lapangan)

---

# PETA BESAR ALUR BISNIS CV. ANDARA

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

### Filosofi Rantai Transaksi:
1. **Mengapa Kegiatan dibuat sebelum SPH?** Tim lapangan melakukan survei fisik dan menginventarisasi kebutuhan material/jasa (Kegiatan & Item). Setelah angka riil terkumpul, barulah marketing/keuangan menerbitkan Surat Penawaran Harga (SPH) resmi kepada calon pelanggan.
2. **Mengapa SPH harus Disetujui sebelum jadi Faktur?** Untuk menjamin keabsahan hukum penagihan. Faktur tidak boleh diterbitkan sebelum kesepakatan harga disetujui (*Approved*) oleh pelanggan.
3. **Mengapa 1 SPH bisa dipecah menjadi beberapa Faktur?** Proyek bernilai besar di CV. ANDARA seringkali menggunakan skema pembayaran bertahap (Uang Muka / DP, Termin Progres Fisik, dan Pelunasan).
4. **Mengapa kelebihan bayar masuk ke Deposit?** Sesuai standar tata kelola keuangan, uang berlebih transfer klien adalah titipan sah yang tercatat di buku kas CV. ANDARA. Saldo ini dapat digunakan untuk melunasi tagihan proyek berikutnya atau dikembalikan (*refund*).

---

# Bab 1: Pendahuluan, Hak Akses & Autentikasi Pengguna

### 1.1 Pita Alur Kerja 3 Detik (Autentikasi Pengguna)
$$\text{[ 1. Buka cvandaraerp.web.id ]} \longrightarrow \text{[ 2. Masukkan Username & Password ]} \longrightarrow \text{[ 3. Klik Masuk ]} \longrightarrow \text{[ 4. Menuju Dashboard ]}$$

---

### 1.2 "Ini Untuk Apa & Kenapa Ada?"
Layar Login adalah pintu gerbang keamanan sistem. Tujuannya adalah memastikan setiap staf yang masuk memiliki identitas yang jelas dan menjalankan transaksi sesuai batas wewenangnya (Operator Kasir vs Admin Lapangan).

---

### 1.3 Anatomi Layar Login & Tangkapan Layar Terfokus

![Layar Login CV. ANDARA](manual/assets/screenshots/01_login_page.png)  
*Gambar 1.1: Layar Autentikasi Utama CV. ANDARA*

![Zoom Kartu Login](manual/assets/screenshots/zoom_01_login_credentials_card.png)  
*Gambar 1.2: Pembesaran Fokus Kartu Kredensial & Tombol Masuk*

**Urutan Interaksi Visual:**
- **Pin ① (Nama Pengguna):** Masukkan username terdaftar (`operator` atau `admin`).
- **Pin ② (Kata Sandi):** Masukkan password terdaftar (`operator123` atau `admin123`).
- **Pin ③ (Ikon Mata):** Klik jika ingin memeriksa ketikan kata sandi agar tidak keliru.
- **Pin ④ (Tombol Masuk):** Klik untuk memvalidasi sesi dan masuk ke sistem.

---

### 1.4 Kamus Formulir Login: "Ini Diisi Apa?"

| Kolom Input | Status | Contoh Isian | Dampak / Aturan Pengisian |
| :--- | :--- | :--- | :--- |
| **Nama Pengguna** | Wajib | `operator` | Harus tepat, case-sensitive. Jangan gunakan spasi. |
| **Kata Sandi** | Wajib | `operator123` | Minimal 6 karakter. Diacak aman dengan hash bcrypt di server. |

---

### 1.5 Matriks Tombol: "Kalau Diklik Bakal Gimana?"

| Tombol Aksi | Prasyarat Klik | Efek di Layar (Visual) | Efek di Sistem / Database |
| :--- | :--- | :--- | :--- |
| **`Masuk ke Sistem`** | Username & Password terisi | Muncul indikator putar *loading*, lalu layar berpindah ke Dashboard Utama | Sesi login terenkripsi dibentuk di browser, token keamanan tersimpan |
| **`Lihat Kata Sandi`** (Ikon Mata) | Password sudah diketik | Titik-titik sandi berubah menjadi teks terbaca | Tidak mengubah data apa pun di server |
| **`Toggle Tema`** (Kanan Atas) | Kapan saja | Warna antarmuka berganti antara mode gelap (*dark*) dan terang (*light*) | Preferensi tema tersimpan di memori browser lokal |

---

### 1.6 Tabel Troubleshooting Cepat: "Jika X Terjadi, Lakukan Y"

| Masalah yang Sering Terjadi | Penyebab Masalah | Solusi Konkret yang Harus Dilakukan |
| :--- | :--- | :--- |
| Muncul pesan merah: *"Nama pengguna atau kata sandi salah"* | Huruf besar/kecil tidak sesuai atau ada salah ketik huruf. | Pastikan Caps Lock mati, ketik ulang `operator` dan `operator123` dengan teliti. |
| Layar berputar lama / tidak merespons | Koneksi internet terputus atau server sedang restart. | Cek koneksi internet Anda, lalu refresh halaman browser dengan menekan tombol `F5`. |
| Sesi tiba-tiba keluar sendiri ke halaman login | Anda tidak aktif dalam waktu lama (*session timeout*). | Masukkan kembali username dan password Anda untuk memperbarui sesi kerja yang aman. |

---

# Bab 2: Navigasi Antarmuka & Dashboard Eksekutif

### 2.1 Pita Alur Kerja 3 Detik (Monitoring Finansial)
$$\text{[ 1. Buka Dashboard ]} \longrightarrow \text{[ 2. Cek Total Piutang ]} \longrightarrow \text{[ 3. Pantau Kas Masuk ]} \longrightarrow \text{[ 4. Evaluasi Omzet Bulanan ]}$$

---

### 2.2 "Ini Untuk Apa & Kenapa Ada?"
Dashboard adalah layar kontrol pimpinan dan staf keuangan untuk mengetahui kondisi kesehatan bisnis CV. ANDARA dalam sekali lirik, tanpa harus menghitung tumpukan kertas secara manual.

---

### 2.3 Anatomi Antarmuka & Pembesaran Kartu KPI

![Dashboard Utama Operator](manual/assets/screenshots/03_dashboard_operator.png)  
*Gambar 2.1: Tampilan Dashboard Eksekutif Pengguna Role Operator*

![Zoom Kartu KPI Dashboard](manual/assets/screenshots/zoom_02_dashboard_kpi_cards.png)  
*Gambar 2.2: Pembesaran Fokus 4 Kartu Indikator Finansial Utama*

**Penjelasan 4 Kartu Indikator Utama:**
- **Pin ① (Total Omzet Penjualan):** Total nilai proyek yang telah resmi ditagihkan melalui Faktur.
- **Pin ② (Total Kas/Bank Diterima):** Total rupiah riil yang sudah berhasil ditarik dan masuk ke kas perusahaan.
- **Pin ③ (Total Sisa Piutang / Outstanding):** Sisa tagihan yang masih berada di tangan klien dan wajib ditagih.
- **Pin ④ (Saldo Deposit Pelanggan):** Total dana titipan / kelebihan bayar milik klien yang mengendap di kas CV. ANDARA.

---

### 2.4 Matriks Perbandingan Menu: Operator vs Admin

| Menu di Sidebar Navigasi | Akun OPERATOR | Akun ADMIN | Keterangan Aturan Sistem |
| :--- | :---: | :---: | :--- |
| **Data Pelanggan & Katalog** | Akses Penuh | Akses Penuh | Bebas kelola mitra dan daftar tarif |
| **Kegiatan & Item Pekerjaan** | Akses Penuh | Akses Penuh | Bebas input rencana kerja fisik |
| **Penawaran Harga (SPH)** | Akses Penuh | Akses Penuh | Buat penawaran dan cetak dokumen |
| **Faktur Penjualan (Invoice)** | Akses Penuh | Akses Penuh | Terbitkan faktur termin dan penagihan |
| **Pembayaran Masuk** | **Akses Penuh** | **Terkunci (Read-Only)** | **Admin dilarang memutasi transaksi kas** |
| **Deposit Customer** | **Akses Penuh** | **Terkunci (Read-Only)** | **Admin dilarang memotong saldo deposit** |
| **Kwitansi Resmi & Rekap** | Akses Penuh | Akses Penuh | Admin dapat melihat dan mencetak laporan |

---

# Bab 3: Manajemen Master Data Customer (Pelanggan)

### 3.1 Pita Alur Kerja 3 Detik (Customer Baru)
$$\text{[ 1. Menu Pelanggan ]} \longrightarrow \text{[ 2. Klik + Tambah ]} \longrightarrow \text{[ 3. Isi Identitas & PIC ]} \longrightarrow \text{[ 4. Simpan Data ]}$$

---

### 3.2 "Ini Untuk Apa & Kenapa Ada?"
Modul Customer menyimpan identitas legal seluruh mitra kerja, korporasi swasta, dan instansi pemerintah. Setiap dokumen SPH, Faktur, dan Kwitansi mengambil data dari modul ini sehingga alamat dan nama kontak tercetak otomatis dan konsisten.

---

### 3.3 Formulir Pendaftaran Customer Baru & Pembesaran Layar

![Daftar Pelanggan](manual/assets/screenshots/05_customer_list.png)  
*Gambar 3.1: Tabel Master Pelanggan Lengkap dengan Pemantauan Saldo Deposit*

![Zoom Modal Tambah Customer](manual/assets/screenshots/zoom_03_customer_modal_inputs.png)  
*Gambar 3.2: Pembesaran Formulir Modal Tambah Customer Baru*

**Urutan Pengisian Formulir (Pin Merah):**
- **Pin ① (Nama Perusahaan/Instansi):** Masukkan nama resmi badan usaha (contoh: *PT. Mahakarya Citra Sejahtera*).
- **Pin ② (Kontak PIC & Telepon):** Masukkan nama penanggung jawab lapangan dan nomor WhatsApp aktif.
- **Pin ③ (Alamat Lengkap):** Masukkan alamat kantor yang akan tercetak di lembar faktur.
- **Pin ④ (Nomor NPWP):** Masukkan NPWP untuk keperluan penerbitan bukti potong pajak.
- **Pin ⑤ (Tombol Simpan Customer):** Klik untuk menyimpan data mitra ke database.

---

### 3.4 Kamus Formulir Customer: "Ini Diisi Apa?"

| Kolom Input | Status | Contoh Isian | Dampak / Konsekuensi Pengisian |
| :--- | :--- | :--- | :--- |
| **Nama Customer** | Wajib | PT. Mahakarya Citra Sejahtera | Nama ini tercetak di KOP penawaran dan lembar faktur resmi. |
| **Nama Kontak PIC** | Wajib | Bambang Wijaya | Nama staf rekanan untuk konfirmasi penagihan dan surat jalan. |
| **Nomor Telepon / WA** | Wajib | 021-5551234 / 08123456789 | Nomor kontak darurat untuk notifikasi jatuh tempo invoice. |
| **Alamat Kantor** | Wajib | Gedung Mahakarya Lt. 12, Jakarta | Alamat tujuan fisik pengiriman surat tagihan. |
| **Nomor NPWP** | Opsional | 01.234.567.8-012.000 | Jika diisi, mempermudah rekonsiliasi faktur pajak. |

---

### 3.5 Tabel Troubleshooting Cepat: Modul Pelanggan

| Masalah yang Sering Terjadi | Penyebab Masalah | Solusi Konkret yang Harus Dilakukan |
| :--- | :--- | :--- |
| Tombol *"Simpan Customer"* tidak bisa diklik | Kolom wajib (Nama, PIC, atau Telepon) masih kosong. | Periksa kolom bertanda bintang merah (*), pastikan seluruhnya sudah terisi. |
| Nama customer tidak muncul saat membuat SPH | Customer berstatus non-aktif (*inactive*). | Buka menu Data Pelanggan, ubah filter status menjadi "Semua", lalu aktifkan kembali tombol toggle status customer tersebut. |

---

# Bab 4: Manajemen Kegiatan/Proyek & Katalog Item Pekerjaan

### 4.1 Pita Alur Kerja 3 Detik (Kegiatan & Rincian Item)
$$\text{[ 1. Buat Kegiatan ]} \longrightarrow \text{[ 2. Tambah Rincian Item ]} \longrightarrow \text{[ 3. Isi Volume & Satuan ]} \longrightarrow \text{[ 4. Subtotal Otomatis Terhitung ]}$$

---

### 4.2 "Ini Untuk Apa & Kenapa Ada?"
Kegiatan adalah wadah inventarisasi fisik pekerjaan proyek. Di sini tim teknis memasukkan ukuran volume fisik di lapangan (misal: panjang partisi, luas pengecatan, titik instalasi) dan harga satuan.

---

### 4.3 Anatomi Layar Kegiatan & Pembesaran Kalkulasi Volume

![Daftar Kegiatan Proyek](manual/assets/screenshots/08_kegiatan_list.png)  
*Gambar 4.1: Daftar Seluruh Kegiatan Proyek yang Sedang Berjalan*

![Zoom Rincian Volume dan Subtotal](manual/assets/screenshots/zoom_04_kegiatan_volume_calc.png)  
*Gambar 4.2: Pembesaran Tabel Item Pekerjaan dan Perhitungan Subtotal Otomatis*

$$\text{Subtotal Item} = \text{Volume} \times \text{Harga Satuan}$$

---

### 4.4 Matriks Tombol: "Kalau Diklik Bakal Gimana?"

| Tombol Aksi | Prasyarat Klik | Efek di Layar (Visual) | Efek di Database & Modul Lain |
| :--- | :--- | :--- | :--- |
| **`+ Tambah Item Pekerjaan`** | Masuk ke detail kegiatan | Muncul modal baris item baru | Menyiapkan slot item di database |
| **`Pilih dari Katalog`** | Modal item terbuka | Muncul daftar bahan & tarif standar CV. ANDARA | Mengisi nama item, satuan, dan standar harga secara otomatis |
| **`Simpan Item`** | Volume & harga terisi $> 0$ | Baris item masuk ke tabel, subtotal langsung terhitung | Mengunci kalkulasi di database backend |

---

# Bab 5: Pembuatan & Pengelolaan Surat Penawaran Harga (SPH)

### 5.1 Pita Alur Kerja 3 Detik (Siklus Dokumen SPH)
$$\text{[ 1. Buat SPH Baru ]} \longrightarrow \text{[ 2. Centang Item Pekerjaan ]} \longrightarrow \text{[ 3. Simpan Draft ]} \longrightarrow \text{[ 4. Ajukan ke Klien ]} \longrightarrow \text{[ 5. Disetujui (Approved) ]}$$

---

### 5.2 "Ini Untuk Apa & Kenapa Ada?"
SPH adalah dokumen penawaran harga resmi berkop CV. ANDARA yang diajukan kepada calon pelanggan. Penawaran ini ditarik langsung dari Kegiatan agar data rincian pekerjaan tidak perlu diketik ulang dua kali (*efisiensi kerja dan pencegahan salah ketik*).

---

### 5.3 Formulir Pembuatan SPH & Pembesaran Opsi Item

![Daftar Dokumen SPH](manual/assets/screenshots/11_sph_list.png)  
*Gambar 5.1: Daftar Dokumen SPH dengan Status (Draft, Disetujui, Addendum)*

![Zoom Pemilihan Item SPH](manual/assets/screenshots/zoom_05_sph_item_selection.png)  
*Gambar 5.2: Pembesaran Form Pemilihan Item Pekerjaan dan Penentuan Diskon*

![Zoom Tombol Aksi SPH](manual/assets/screenshots/zoom_06_sph_status_actions.png)  
*Gambar 5.3: Pembesaran Bilah Tombol Aksi: Ajukan, Setujui, dan Cetak PDF*

---

### 5.4 Matriks Tombol SPH: "Kalau Diklik Bakal Gimana?"

| Tombol Aksi | Prasyarat Klik | Efek Langsung di Layar | Efek di Database & Status Sistem |
| :--- | :--- | :--- | :--- |
| **`Simpan Draft`** | Customer & Kegiatan dipilih | Halaman kembali ke daftar SPH dengan badge abu-abu `DRAFT` | Dokumen tersimpan sebagai draft; belum bisa ditagihkan ke Faktur |
| **`Ajukan Penawaran`** | SPH berstatus `DRAFT` | Badge status berubah menjadi kuning `DIAJUKAN (SENT)` | Data penawaran terkunci; tercatat tanggal pengajuan resmi |
| **`Setujui SPH (Approve)`**| Klien menyepakati penawaran | Badge berubah menjadi hijau `DISETUJUI`, tombol "Buat Faktur" muncul | Status menjadi `APPROVED`. Item pekerjaan resmi berstatus *Billable* |
| **`Cetak SPH (PDF)`** | Dokumen SPH tersimpan | Membuka lembar cetak A4 bersih KOP CV. ANDARA | Siap dicetak fisik atau disimpan PDF untuk dikirim via WA/Email |

---

### 5.5 Tabel Troubleshooting Cepat: Modul SPH

| Masalah yang Sering Terjadi | Penyebab Masalah | Solusi Konkret yang Harus Dilakukan |
| :--- | :--- | :--- |
| Kenapa tombol *"Buat Faktur"* tidak muncul di SPH? | Status penawaran masih `DRAFT` atau `DIAJUKAN`. | Klik tombol hijau **"Setujui SPH"** terlebih dahulu agar status berubah menjadi `APPROVED`. |
| Klien minta perubahan volume setelah SPH disetujui | SPH yang disetujui tidak boleh diedit sembarangan demi histori audit. | Terbitkan **SPH Addendum** melalui tombol "Tambah Addendum" untuk memuat pekerjaan tambah/kurang. |

---

# Bab 6: Pembuatan Faktur Penjualan (Invoice) & Penagihan Bertahap

### 6.1 Pita Alur Kerja 3 Detik (Penagihan Faktur)
$$\text{[ 1. Buat Faktur ]} \longrightarrow \text{[ 2. Pilih Mode Penagihan (Termin / Volume) ]} \longrightarrow \text{[ 3. Centang Potong DP (Jika Termin 2) ]} \longrightarrow \text{[ 4. Terbitkan Faktur ]}$$

---

### 6.2 "Ini Untuk Apa & Kenapa Ada?"
Faktur Penjualan adalah surat tagihan pembayaran berkekuatan hukum. Faktur diterbitkan dari SPH yang telah disetujui, mendukung penagihan termin (uang muka DP, termin progres, dan pelunasan) serta retensi proyek konstruksi 5%.

---

### 6.3 Formulir Faktur & Pembesaran Opsi Termin DP

![Daftar Faktur Penjualan](manual/assets/screenshots/15_invoice_list.png)  
*Gambar 6.1: Daftar Faktur Penjualan dengan Tagihan, Terbayar, dan Sisa Piutang*

![Zoom Toggle Termin dan Potong DP](manual/assets/screenshots/zoom_07_invoice_termin_toggle.png)  
*Gambar 6.2: Pembesaran Opsi Mode Penagihan Termin dan Centang Potong DP Terdahulu*

> [!WARNING]
> **Aturan Emas Anti-Penagihan Ganda (Anti-Double Billing):**
> Saat menagih Termin 2 (Progres 50%), wajib mencentang opsi **"Potong DP Terdahulu"**. Sistem akan otomatis memuat faktur DP yang sudah terbit sebelumnya dan menambahkan baris pemotongan (*deduction*), sehingga uang muka tidak pernah tertagih ganda kepada klien.

---

### 6.4 Matriks Tombol Faktur: "Kalau Diklik Bakal Gimana?"

| Tombol Aksi | Prasyarat Klik | Efek Langsung di Layar | Efek di Database & Modul Kas |
| :--- | :--- | :--- | :--- |
| **`Centang Potong DP`** | Mode termin persentase | Muncul dropdown Faktur DP terdahulu dan menambahkan baris minus | Tagihan bruto dipotong nilai DP, nilai tagihan neto otomatis disesuaikan |
| **`Simpan & Terbitkan`** | Data termin/item valid | Faktur resmi terbit dengan nomor unik (misal: `INV-AND/2026/10/0003`) | Tercatat di laporan piutang (*outstanding*), status awal: `BELUM BAYAR` |
| **`Cetak Invoice (PDF)`**| Faktur sudah terbit | Membuka lembar tagihan resmi dengan rekening bank & QR Code | Siap dikirimkan ke bagian finance klien untuk diproses pembayarannya |

---

### 6.5 Tabel Troubleshooting Cepat: Modul Faktur

| Masalah yang Sering Terjadi | Penyebab Masalah | Solusi Konkret yang Harus Dilakukan |
| :--- | :--- | :--- |
| Nilai tagihan termin kedua terlalu besar / DP tidak terpotong | Staf lupa mencentang opsi "Potong DP Terdahulu". | Buka edit faktur, centang opsi "Potong DP Terdahulu", lalu pilih nomor faktur DP terdahulunya. |
| Status faktur tetap *"Belum Bayar"* padahal klien sudah transfer | Uang masuk belum dicatat dan dialokasikan di menu Pembayaran Masuk. | Buka menu **Pembayaran Masuk**, catat transfer bank tersebut, lalu alokasikan dana ke faktur ini. |

---

# Bab 7: Pencatatan Pembayaran Masuk & Alokasi Pelunasan Faktur

### 7.1 Pita Alur Kerja 3 Detik (Kas Masuk & Alokasi)
$$\text{[ 1. Catat Pembayaran ]} \longrightarrow \text{[ 2. Masukkan Nominal Bank ]} \longrightarrow \text{[ 3. Alokasikan ke Faktur ]} \longrightarrow \text{[ 4. Konfirmasi (Kwitansi Terbit Otomatis) ]}$$

---

### 7.2 "Ini Untuk Apa & Kenapa Ada?"
Menu Pembayaran adalah tempat mencatat uang fisik atau transfer bank riil yang masuk ke rekening CV. ANDARA. Setiap uang masuk langsung dialokasikan untuk melunasi tagihan faktur.
- **Wewenang Eksklusif: Hanya dapat dijalankan oleh Role OPERATOR.**

---

### 7.3 Formulir Pembayaran & Pembesaran Alokasi Multi-Faktur

![Daftar Pembayaran Masuk](manual/assets/screenshots/19_payment_list.png)  
*Gambar 7.1: Riwayat Transaksi Kas dan Transfer Bank yang Terkonfirmasi*

![Zoom Alokasi Pembayaran dan Excess](manual/assets/screenshots/zoom_08_payment_allocation_excess.png)  
*Gambar 7.2: Pembesaran Tabel Alokasi Settlement Multi-Faktur dan Kotak Kelebihan Bayar Masuk Deposit*

> [!IMPORTANT]
> **Aturan Invarian Finansial Sistem:**
> $$\sum \text{Alokasi Pembayaran ke Faktur} \le \text{Nominal Pembayaran Diterima}$$
> Sistem secara otomatis mencegah over-alokasi (*alokasi melebihi uang yang diterima*). Jika pelanggan mentransfer lebih dari total tagihan faktur, kelebihan uang tersebut **otomatis masuk ke Saldo Deposit Customer**.

---

### 7.4 Matriks Tombol Pembayaran: "Kalau Diklik Bakal Gimana?"

| Tombol Aksi | Prasyarat Klik | Efek Langsung di Layar | Efek di Database & Keuangan |
| :--- | :--- | :--- | :--- |
| **`Sumber Dana: Kas/Bank`**| Login Operator | Form transfer bank & unggah bukti aktif | Dana dicatat sebagai uang baru masuk kas |
| **`Sumber Dana: Potong Deposit`**| Klien punya saldo deposit $> 0$ | Form pemakaian deposit aktif, saldo terpotong | Tidak ada uang tunai baru; saldo deposit klien terdebit via `DEPOSIT_USED` |
| **`Konfirmasi Pembayaran`**| Nominal & alokasi valid | Notifikasi hijau sukses, dokumen Kwitansi terbit otomatis | Faktur berubah jadi `LUNAS`, sisa dana masuk deposit (`DEPOSIT_IN`), kas bertambah |

---

### 7.5 Tabel Troubleshooting Cepat: Modul Pembayaran

| Masalah yang Sering Terjadi | Penyebab Masalah | Solusi Konkret yang Harus Dilakukan |
| :--- | :--- | :--- |
| Tombol *"Simpan Pembayaran"* terkunci / abu-abu | Anda sedang login menggunakan akun ber-role `admin`. | Logout dari sistem, lalu login menggunakan akun `operator` (password: `operator123`). |
| Klien transfer Rp 40 juta untuk tagihan Rp 38,5 juta, ke mana sisa Rp 1,5 jutanya? | Sistem mendeteksi overpayment dan memindahkannya ke saldo titipan klien. | Buka menu **Deposit Customer**, saldo Rp 1,5 juta otomatis tercatat aman di akun klien tersebut. |

---

# Bab 8: Pengelolaan Deposit Pelanggan & Buku Kas (Ledger)

### 8.1 Pita Alur Kerja 3 Detik (Mutasi Buku Kas Deposit)
$$\text{[ 1. Buka Deposit Customer ]} \longrightarrow \text{[ 2. Cek Saldo Aktif ]} \longrightarrow \text{[ 3. Lihat Histori Mutasi ]} \longrightarrow \text{[ 4. Gunakan untuk Faktur Baru ]}$$

---

### 8.2 "Ini Untuk Apa & Kenapa Ada?"
Buku Kas Deposit mencatat dana titipan pelanggan secara transparan. Saldo deposit adalah kewajiban perusahaan yang siap dipakai untuk memotong tagihan proyek di masa depan atau di-refund bila proyek telah selesai.

$$\text{Saldo Deposit} = \sum \text{DEPOSIT\_IN} - \sum \text{DEPOSIT\_USED} - \sum \text{DEPOSIT\_REFUND}$$

---

### 8.3 Anatomi Layar Deposit & Pembesaran Mutasi Buku Kas

![Zoom Buku Kas Deposit](manual/assets/screenshots/zoom_09_deposit_ledger_types.png)  
*Gambar 8.1: Pembesaran Riwayat Mutasi Buku Kas Deposit (DEPOSIT_IN, DEPOSIT_USED, DEPOSIT_REFUND)*

**3 Jenis Mutasi Buku Kas:**
1. **`DEPOSIT_IN`:** Uang masuk dari kelebihan pembayaran faktur atau setoran awal klien.
2. **`DEPOSIT_USED`:** Pemakaian saldo deposit untuk memotong tagihan faktur baru (*Split Funding*).
3. **`DEPOSIT_REFUND`:** Pengembalian dana sisa deposit kepada rekening pelanggan.

---

### 8.4 Cara Membayar Faktur dengan Saldo Deposit (*Split Funding*)
1. Buka menu **Pembayaran Masuk** $\rightarrow$ Klik **"+ Catat Pembayaran"**.
2. Pilih Customer yang memiliki deposit.
3. Klik tombol **"Potong Deposit"** (atau kombinasi transfer kas baru + potong deposit).
4. Masukkan nominal pemakaian deposit $\rightarrow$ Alokasikan ke faktur baru tersebut $\rightarrow$ Simpan.
5. Faktur otomatis **LUNAS**, dan saldo deposit terpotong tercatat di buku kas dengan bukti `DEPOSIT_USED`.

---

# Bab 9: Penerbitan & Cetak Kwitansi Resmi

### 9.1 Pita Alur Kerja 3 Detik (Penerbitan Kwitansi)
$$\text{[ 1. Pembayaran Tervalidasi ]} \longrightarrow \text{[ 2. Kwitansi Terbit Otomatis ]} \longrightarrow \text{[ 3. Terbilang Rupiah Otomatis ]} \longrightarrow \text{[ 4. Cetak Lembar Sah ]}$$

---

### 9.2 "Ini Untuk Apa & Kenapa Ada?"
Kwitansi adalah bukti tanda terima pembayaran resmi yang sah di mata hukum dan perpajakan, yang diserahkan CV. ANDARA kepada pihak pembayar.

---

### 9.3 Format Cetak Kwitansi Resmi & Pembesaran Terbilang

![Zoom Cetak Kwitansi](manual/assets/screenshots/zoom_10_receipt_terbilang_box.png)  
*Gambar 9.1: Pembesaran Lembar Kwitansi dengan Nominal Terbilang Rupiah Otomatis & Kolom Tanda Tangan*

**Kelengkapan Lembar Kwitansi:**
- Nomor unik bukti tanda terima (misal: `REC-AND/2026/10/0001`).
- Nama pembayar (*Telah terima dari*).
- Jumlah uang angka dan kalimat terbilang bahasa Indonesia otomatis.
- Rincian pelunasan faktur proyek yang bersangkutan.
- Kolom tanda tangan penerima kas, stempel digital, dan ruang bea meterai.

---

# Bab 10: Rekapitulasi Laporan Keuangan Eksekutif & Ekspor Excel

### 10.1 Pita Alur Kerja 3 Detik (Laporan & Ekspor Excel)
$$\text{[ 1. Buka Rekap Keuangan ]} \longrightarrow \text{[ 2. Tentukan Rentang Tanggal ]} \longrightarrow \text{[ 3. Evaluasi Metrik ]} \longrightarrow \text{[ 4. Klik Ekspor Excel (.xlsx) ]}$$

---

### 10.2 "Ini Untuk Apa & Kenapa Ada?"
Laporan Rekapitulasi mengagregasi seluruh transaksi penjualan, kas masuk, piutang tertunggak (*aging receivables*), dan saldo deposit mengendap dalam rentang tanggal yang fleksibel untuk arsip pembukuan dan perpajakan internal.

---

### 10.3 Prosedur Ekspor Data ke Excel (.xlsx)
1. Masuk ke menu **Rekap Keuangan** pada sidebar navigasi.
2. Atur **Tanggal Mulai** dan **Tanggal Akhir** periode pembukuan.
3. Pilih filter **Customer** jika ingin mencetak rekapitulasi spesifik satu mitra.
4. Klik tombol hijau **"Ekspor Excel (.xlsx)"** di sudut kanan atas. Berkas spreadsheet akan otomatis terunduh ke komputer Anda.

---

# Bab 11: Konfigurasi Format Penomoran Dokumen Otomatis

### 11.1 Pita Alur Kerja 3 Detik (Format Penomoran)
$$\text{[ 1. Menu Format Nomor ]} \longrightarrow \text{[ 2. Pilih Dokumen (SPH/Faktur/Kwitansi) ]} \longrightarrow \text{[ 3. Atur Pola Variabel ]} \longrightarrow \text{[ 4. Simpan Pengaturan ]}$$

---

### 11.2 "Ini Untuk Apa & Kenapa Ada?"
Generator penomoran otomatis menjamin seluruh nomor surat dan transaksi penagihan selalu rapi, terstruktur, dan tidak pernah terduplikasi meskipun dibuat bersamaan oleh banyak staf (*anti-race condition / concurrency lock*).

---

### 11.3 Formulir Pengaturan Penomoran & Pembesaran Variabel

![Zoom Editor Penomoran](manual/assets/screenshots/zoom_11_numbering_tag_editor.png)  
*Gambar 11.1: Pembesaran Editor Pola Variabel Penomoran Dokumen Otomatis*

### Daftar Variabel Pola Penomoran yang Didukung:

| Variabel Tag | Contoh Hasil Render | Penjelasan Fungsi Variabel |
| :--- | :--- | :--- |
| `{PREFIX}` | `INV-AND` / `Q-AND` | Singkatan kode jenis dokumen resmi CV. ANDARA. |
| `{YYYY}` | `2026` | Tahun 4 digit saat transaksi diterbitkan. |
| `{YY}` | `26` | Tahun 2 digit. |
| `{MM}` | `10` | Bulan 2 digit (01 sampai 12). |
| `{ROMAN_MM}` | `X` | Bulan berjalan dalam format angka Romawi (I s/d XII). |
| `{COUNTER:4}` | `0001`, `0002` | Nomor urut 4 digit dengan penambahan angka nol di depan. |

---

# Bab 12: Panduan Pemecahan Masalah (Troubleshooting & FAQ)

### 12.1 Status Server & Pemantauan Kesehatan Sistem
Jika aplikasi terasa lambat atau ada data yang tidak muncul, buka menu **Status Koneksi Server** (`/status`). Pastikan seluruh lampu indikator berwarna hijau:
- **Database PostgreSQL:** `CONNECTED`
- **REST API Spring Boot:** `ONLINE`
- **Cloudflare R2 Storage:** `ACTIVE`

---

### 12.2 Penegakan Aturan Finansial (Pembatasan Role Admin)

![Zoom Banner Pembatasan Admin](manual/assets/screenshots/zoom_12_admin_disabled_payment.png)  
*Gambar 12.1: Banner Peringatan Kepatuhan Regulasi Finansial saat Admin Membuka Modul Pembayaran*

> [!CAUTION]
> **Penegakan Regulasi Keamanan (AGENTS.md Bagian 11):**  
> Demi kepatuhan audit keuangan CV. ANDARA, staf ber-role ADMIN **dilarang keras memutasi kas pembayaran atau memotong deposit**. Jika upaya mutasi dilakukan melalui jalur API luar, server Spring Boot akan langsung memblokir dengan status keamanan `403 Forbidden`.

---

# Lampiran Khusus: Panduan Praktis 8 Studi Kasus Transaksi Riil Lapangan

Berikut adalah rangkuman solusi cepat untuk 8 situasi transaksi yang paling sering dihadapi di lapangan:

### 1. Kasus 1 SPH $\rightarrow$ Banyak Faktur (DP 30%, Progres 50% Potong DP, Pelunasan 20%)
* **Langkah:** Faktur 1 diterbitkan untuk DP 30% via mode `TERMIN_PERCENTAGE`. Saat proyek fisik mencapai 50%, terbitkan Faktur 2 (50%) dan **centang opsi Potong DP Terdahulu**. Sistem otomatis memotong uang muka proporsional agar uang tidak tertagih ganda. Faktur 3 diterbitkan untuk pelunasan 20%.

### 2. Kasus Banyak SPH $\rightarrow$ 1 Faktur (Konsolidasi Multi-SPH Gabungan)
* **Langkah:** Klien memesan beberapa pekerjaan terpisah (3 nomor SPH) dan meminta 1 lembar faktur gabungan. Buka form Faktur $\rightarrow$ pilih Customer $\rightarrow$ centang item billable dari ketiga SPH tersebut. Terbit 1 invoice tagihan tunggal yang rapi.

### 3. Kasus 1 Pembayaran Transfer $\rightarrow$ Melunasi Banyak Faktur Sekaligus
* **Langkah:** Klien mentransfer 1 kali dana Rp 50 jt untuk 3 faktur terpisah (Rp 10 jt, Rp 15 jt, Rp 25 jt). Operator mencatat 1 pembayaran kas/bank Rp 50 jt $\rightarrow$ isi kolom alokasi pada masing-masing faktur. Ketiga faktur berubah menjadi **LUNAS** secara bersamaan.

### 4. Kasus 1 Faktur $\rightarrow$ Banyak Kali Pembayaran (Cicilan Parsial)
* **Langkah:** Tagihan Rp 60 jt dicicil 3 kali (Rp 20 jt, Rp 25 jt, Rp 15 jt). Pembayaran 1 mengubah status menjadi `SEBAGIAN DIBAYAR` (sisa Rp 40 jt). Pembayaran 2 sisa Rp 15 jt. Pembayaran 3 melunasi faktur menjadi `LUNAS`. Kwitansi sah terbit tersendiri per tahap cicilan.

### 5. Kasus Pembayaran Lebih (Overpayment) $\rightarrow$ Otomatis Masuk Saldo Deposit
* **Langkah:** Tagihan Rp 38,5 jt ditransfer bulat Rp 40 jt. Operator memasukkan nominal riil bank Rp 40 jt dan alokasikan Rp 38,5 jt ke faktur. Faktur langsung LUNAS, dan selisih lebih Rp 1,5 jt otomatis masuk ke saldo deposit pelanggan dengan mutasi `DEPOSIT_IN`.

### 6. Kasus Pembayaran Kombinasi (Transfer Bank + Potong Saldo Deposit)
* **Langkah:** Tagihan Rp 12 jt dibayar dengan kombinasi: transfer baru Rp 10 jt + potong saldo deposit mengendap Rp 2 jt. Di form pembayaran, masukkan transfer bank Rp 10 jt dan centang opsi potong deposit Rp 2 jt. Faktur langsung LUNAS dan deposit terpotong via `DEPOSIT_USED`.

### 7. Kasus Retensi Konstruksi (Masa Pemeliharaan 5% Ditagihkan Terpisah)
* **Langkah:** Pada faktur pelunasan fisik, masukkan retensi 5%. Nilai tagihan fisik menjadi 95% (dibayar lunas klien). Setelah masa pemeliharaan 3 bulan usai, operator klik *Terbitkan Faktur Retensi* untuk menagih sisa 5% tersebut.

### 8. Kasus Pekerjaan Tambah/Kurang Lapangan (Addendum SPH)
* **Langkah:** Terbitkan dokumen SPH Addendum berelasi untuk menampung pekerjaan tambahan di lapangan tanpa mengubah histori penawaran awal. Saat penagihan faktur, item dari SPH awal dan SPH Addendum dapat ditagihkan bersama-sama.

---

*Buku Panduan Pengguna ini disusun secara resmi oleh Tim Pengembang untuk CV. ANDARA. Seluruh hak cipta dilindungi undang-undang.*
