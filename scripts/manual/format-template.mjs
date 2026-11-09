import fs from 'fs';

const templatePath = 'docs/manual/template/manual-template.html';
let html = fs.readFileSync(templatePath, 'utf8');

const replacements = [
  {
    target: '<div class="scenario-badge" style="margin-top: 14px;">Skenario Operasional Admin 3</div>',
    replace: '</div>\n\n  <div class="page-break">\n    <div class="scenario-badge">Skenario Operasional Admin 3</div>'
  },
  {
    target: '<div class="scenario-badge" style="margin-top: 14px;">Skenario Operasional Admin 5</div>',
    replace: '</div>\n\n  <div class="page-break">\n    <div class="scenario-badge">Skenario Operasional Admin 5</div>'
  },
  {
    target: '<div class="scenario-badge">Skenario Operasional Admin 8</div>',
    replace: '</div>\n\n  <div class="page-break">\n    <div class="scenario-badge">Skenario Operasional Admin 8</div>'
  },
  {
    target: '<div class="scenario-badge" style="margin-top: 14px;">Skenario Operasional Admin 9</div>',
    replace: '</div>\n\n  <div class="page-break">\n    <div class="scenario-badge">Skenario Operasional Admin 9</div>'
  },
  {
    target: '<div class="scenario-badge">Skenario Operasional Admin 11 &amp; 12</div>',
    replace: '</div>\n\n  <div class="page-break">\n    <div class="scenario-badge">Skenario Operasional Admin 11</div>'
  },
  {
    target: '<h2 class="section-title">2.14 Skenario 12: Penagihan Retensi Konstruksi',
    replace: '</div>\n\n  <div class="page-break">\n    <div class="scenario-badge">Skenario Operasional Admin 12</div>\n    <h2 class="section-title">2.14 Skenario 12: Penagihan Retensi Konstruksi'
  },
  {
    target: '<div class="scenario-badge">Skenario Operasional Admin 13 &amp; 14</div>',
    replace: '</div>\n\n  <div class="page-break">\n    <div class="scenario-badge">Skenario Operasional Admin 13</div>'
  },
  {
    target: '<h2 class="section-title">2.16 Skenario 14: Pengawasan Status Sistem',
    replace: '</div>\n\n  <div class="page-break">\n    <div class="scenario-badge">Skenario Operasional Admin 14</div>\n    <h2 class="section-title">2.16 Skenario 14: Pengawasan Status Sistem'
  },
  {
    target: '<h2 class="section-title">3.4 Skenario 2: Alokasi Pelunasan Faktur Tunggal</h2>',
    replace: '</div>\n\n  <div class="page-break">\n    <div class="scenario-badge">Skenario Operasional Operator 2</div>\n    <h2 class="section-title">3.4 Skenario 2: Alokasi Pelunasan Faktur Tunggal</h2>'
  },
  {
    target: '<h2 class="section-title">3.6 Skenario 4: Penanganan Pembayaran Lebih',
    replace: '</div>\n\n  <div class="page-break">\n    <div class="scenario-badge">Skenario Operasional Operator 4</div>\n    <h2 class="section-title">3.6 Skenario 4: Penanganan Pembayaran Lebih'
  },
  {
    target: '<h2 class="section-title">3.8 Skenario 6: Monitoring Buku Kas Deposit',
    replace: '</div>\n\n  <div class="page-break">\n    <div class="scenario-badge">Skenario Operasional Operator 6</div>\n    <h2 class="section-title">3.8 Skenario 6: Monitoring Buku Kas Deposit'
  },
  {
    target: '<h2 class="section-title">3.9 Skenario 7: Pengembalian Sisa Dana Deposit',
    replace: '</div>\n\n  <div class="page-break">\n    <div class="scenario-badge">Skenario Operasional Operator 7</div>\n    <h2 class="section-title">3.9 Skenario 7: Pengembalian Sisa Dana Deposit'
  },
  {
    target: '<h2 class="section-title">3.11 Skenario 9: Rekapitulasi Laporan Keuangan',
    replace: '</div>\n\n  <div class="page-break">\n    <div class="scenario-badge">Skenario Operasional Operator 9</div>\n    <h2 class="section-title">3.11 Skenario 9: Rekapitulasi Laporan Keuangan'
  },
  {
    target: '<h2 class="section-title">4.2 Analisis Piutang Tertunggak',
    replace: '</div>\n\n  <div class="page-break">\n    <h2 class="section-title">4.2 Analisis Piutang Tertunggak'
  },
  {
    target: '<h2 class="section-title">4.3 Pengawasan Integritas Data',
    replace: '</div>\n\n  <div class="page-break">\n    <h2 class="section-title">4.3 Pengawasan Integritas Data'
  },
  {
    target: '<h2 class="section-title">5.2 Alur Proyek Konstruksi Bertahap',
    replace: '</div>\n\n  <div class="page-break">\n    <h2 class="section-title">5.2 Alur Proyek Konstruksi Bertahap'
  },
  {
    target: '<h2 class="section-title">5.3 Alur Kelebihan Bayar Masuk Deposit',
    replace: '</div>\n\n  <div class="page-break">\n    <h2 class="section-title">5.3 Alur Kelebihan Bayar Masuk Deposit'
  },
  {
    target: '<h2 class="section-title">6.2 Prosedur Darurat Gangguan Jaringan',
    replace: '</div>\n\n  <div class="page-break">\n    <h2 class="section-title">6.2 Prosedur Darurat Gangguan Jaringan'
  }
];

let count = 0;
for (const item of replacements) {
  if (html.includes(item.target)) {
    html = html.replace(item.target, item.replace);
    count++;
  }
}

fs.writeFileSync(templatePath, html, 'utf8');
console.log(`Successfully applied ${count} dedicated scenario page-breaks!`);
