# Rencana Kerja: Penyusunan Buku Panduan Pengguna Komprehensif CV. ANDARA Standar Minibank (55+ Halaman)

Dokumen ini adalah rencana implementasi komprehensif (*Implementation Plan*) untuk menyusun ulang dan menyempurnakan **Buku Panduan Pengguna (*User Manual & Handover Guide*) Sistem Manajemen Operasional & Transaksi CV. ANDARA** agar mencapai standar kualitas, kedalaman, visual, dan kelengkapan setara dokumen pembanding resmi **`panduan-minibank-lengkap.pdf` (54 Halaman)**.

---

## 1. Analisis Perbandingan: Panduan Minibank vs Panduan CV. ANDARA Saat Ini

Berdasarkan telaah mendalam terhadap berkas `c:\Users\HALLO\Downloads\panduan-minibank-lengkap.pdf` (54 halaman) dibandingkan dengan manual CV. ANDARA saat ini (26 halaman), ditemukan 6 perbedaan substansial:

| Parameter Evaluasi | Dokumen Pembanding (`panduan-minibank-lengkap.pdf`) | Kondisi Manual CV. ANDARA Saat Ini | Standar Sasaran Rencana Baru CV. ANDARA |
| :--- | :--- | :--- | :--- |
| **1. Volume & Ketebalan** | **54 Halaman Utuh (A4 Cetak)** | 26 Halaman | **52 – 60 Halaman Utuh (High-DPI A4)** |
| **2. Paradigma Struktur** | **Berbasis Peran & Skenario Riil (*Role-Based Scenario-Driven*)**:<br>• Bab 1: Arsitektur & RBAC<br>• Bab 2: Customer Service (6 Skenario)<br>• Bab 3: Teller (5 Skenario)<br>• Bab 4: Supervisor (6 Skenario)<br>• Bab 5: Administrator (4 Skenario)<br>• Bab 6: Cross-Role End-to-End (3 Skenario) | **Berbasis Modul Statis (*Module-Centric*)**:<br>Bab 1 s/d 12 dipecah per nama menu/tabel, studi kasus diletakkan terpisah di lampiran belakang ringkas. | **Mengadopsi Penuh Paradigma Role-Based & Skenario Riil**:<br>• Bab 1: Arsitektur, Filosofi & RBAC CV. ANDARA<br>• Bab 2: Panduan Operasional Peran ADMIN (12-14 Skenario)<br>• Bab 3: Panduan Operasional Peran OPERATOR (9 Skenario)<br>• Bab 4: Panduan Pimpinan/Manajemen (4 Skenario)<br>• Bab 5: Skenario Terpadu End-to-End (3 Skenario)<br>• Bab 6: Troubleshooting & FAQ |
| **3. Tata Letak Tangkapan Layar (*Screenshot Layout*)** | **Besar, Terbaca, Full-Width / Half-Width Bersih**:<br>Setiap langkah memiliki 1 gambar tangkapan layar antarmuka nyata yang dibingkai rapi dengan nomor gambar formal (`Gambar 2.3: ...`). | **Terkadang Terlalu Padat (*Cramped*)**:<br>Gambar disandingkan dalam 2 kolom kecil (`.zoom-grid`) sehingga teks di dalam formulir menjadi kecil dan sulit dibaca jika dicetak fisik. | **Tata Letak Bernapas (*Breathing Layout*)**:<br>Setiap tahap interaksi menampilkan tangkapan layar utama lebar (lebar 90-100% halaman), dengan bingkai browser mockup, bayangan halus, dan callout penunjuk terfokus. |
| **4. Kedalaman Detail Skenario** | **Sangat Mendalam & Bertahap**:<br>Contoh transaksi transfer dipecah menjadi *3-Step Transfer Flow* dengan 1 gambar per tahap. Dilengkapi rincian formulir isian per bagian. | Masih menggabungkan beberapa langkah dalam satu paragraf ringkas. | **Pemisahan Alur Multi-Tahap Nyata**:<br>Alur Termin DP & Potong DP dipecah menjadi tahapan mandiri; Alur Alokasi Multi-Faktur & Excess Deposit disajikan langkah per langkah. |
| **5. Elemen Visual & Identitas Perusahaan** | Menggunakan logo resmi institusi, KOP running header & running footer formal di setiap halaman (`Halaman X dari 54`). | Memiliki footer namun belum menyematkan logo resmi CV. ANDARA dari berkas `LOGO ANDARA.pdf`. | **Integrasi Logo Resmi CV. ANDARA ("DRR" Emblem)** di cover depan, running header halaman dalam, lembar kwitansi cetak, dan lembar pengesahan BAST. |
| **6. Alur Lintas Peran (*Cross-Role Workflow*)** | **Bab 6 Mengikat Seluruh Peran**:<br>Menyajikan simulasi utuh dari nasabah datang ke CS $\rightarrow$ disetujui SPV $\rightarrow$ setor uang di Teller $\rightarrow$ cetak buku $\rightarrow$ diperiksa Admin. | Belum memiliki bab khusus yang mengalirkan interaksi antar-peran secara harmonis. | **Bab 5: Skenario Lengkap End-to-End**:<br>Simulasi nyata dari Tim Lapangan (Survei) $\rightarrow$ Admin (SPH & Faktur) $\rightarrow$ Klien (Setuju) $\rightarrow$ Operator (Catat Kas & Alokasi) $\rightarrow$ Kwitansi Terbit $\rightarrow$ Dashboard Terupdate. |

---

## 2. Struktur Dokumen Manual Standar Minibank (55+ Halaman)

- Cover Depan Formal (Logo CV. ANDARA, Badge BAST, Metadata, Tanpa Tanggal Statis)
- Lembar Pengesahan Dokumen & Hak Cipta
- Daftar Isi Lengkap
- Bab 1: Pengenalan dan Arsitektur Sistem CV. ANDARA
- Bab 2: Panduan Operasional Peran ADMIN (Operasional Proyek & Penagihan - 14 Skenario)
- Bab 3: Panduan Operasional Peran OPERATOR (Kasir & Finansial - 9 Skenario)
- Bab 4: Panduan Manajemen & Pimpinan (Executive Monitoring & Audit - 4 Skenario)
- Bab 5: Skenario Lengkap End-to-End (Cross-Role Living Workflows - 3 Skenario Besar)
- Bab 6: Panduan Pemecahan Masalah (Troubleshooting & FAQ)
- Cover Belakang Formal
