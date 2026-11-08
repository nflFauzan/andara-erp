import { chromium } from 'playwright';
import path from 'path';
import fs from 'fs';
import { fileURLToPath } from 'url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

async function captureZoomedScreenshots() {
  const rootDir = path.resolve(__dirname, '../../');
  const outputDir = path.join(rootDir, 'docs/manual/assets/screenshots');

  if (!fs.existsSync(outputDir)) {
    fs.mkdirSync(outputDir, { recursive: true });
  }

  console.log('========================================================');
  console.log('  CAPTURE ZOOM-IN & ELEMEN SCREENSHOTS VIA PLAYWRIGHT');
  console.log('========================================================\n');

  const browser = await chromium.launch({ headless: true });
  const context = await browser.newContext({
    viewport: { width: 1440, height: 900 },
    deviceScaleFactor: 2
  });
  const page = await context.newPage();

  const baseUrl = 'https://cvandaraerp.web.id';

  // 1. LOGIN SCREENSHOTS
  console.log('[1/12] Login Form Zoom...');
  await page.goto(`${baseUrl}/login`, { waitUntil: 'networkidle' });
  const loginCard = page.locator('.glass-panel');
  if (await loginCard.count() > 0) {
    await loginCard.first().screenshot({
      path: path.join(outputDir, 'zoom_01_login_credentials_card.png')
    });
  }

  // Login as operator
  await page.fill('input[name="username"]', 'operator');
  await page.fill('input[name="password"]', 'operator123');
  await page.click('button[type="submit"]');
  await page.waitForURL(`${baseUrl}/`, { waitUntil: 'networkidle' });
  await page.waitForTimeout(2000);

  // 2. DASHBOARD KPI CARDS ZOOM
  console.log('[2/12] Dashboard KPI Cards Zoom...');
  const kpiGrid = page.locator('.grid.grid-cols-1.sm\\:grid-cols-2.lg\\:grid-cols-4').first();
  if (await kpiGrid.count() > 0) {
    await kpiGrid.screenshot({
      path: path.join(outputDir, 'zoom_02_dashboard_kpi_cards.png')
    });
  }

  // 3. CUSTOMER MODAL ZOOM
  console.log('[3/12] Customer Modal Zoom...');
  await page.goto(`${baseUrl}/customers`, { waitUntil: 'networkidle' });
  await page.waitForTimeout(1500);
  const tambahCustomerBtn = page.locator('button:has-text("Tambah Customer")').first();
  if (await tambahCustomerBtn.count() > 0) {
    await tambahCustomerBtn.click();
    await page.waitForTimeout(1000);
    const modalForm = page.locator('.fixed.inset-0 form, .fixed.inset-0 .neu-card').first();
    if (await modalForm.count() > 0) {
      await modalForm.screenshot({
        path: path.join(outputDir, 'zoom_03_customer_modal_inputs.png')
      });
      console.log('  -> zoom_03_customer_modal_inputs.png captured!');
      // Close modal
      const closeBtn = page.locator('button:has-text("Batal"), .fixed.inset-0 button svg.lucide-x').first();
      if (await closeBtn.count() > 0) await closeBtn.click();
    }
  }

  // 4. KEGIATAN ITEMS TABLE ZOOM
  console.log('[4/12] Kegiatan Item Details Zoom...');
  await page.goto(`${baseUrl}/kegiatan`, { waitUntil: 'networkidle' });
  await page.waitForTimeout(1500);
  const kegiatanRow = page.locator('table tbody tr').first();
  if (await kegiatanRow.count() > 0) {
    const detailLink = kegiatanRow.locator('a, button').first();
    if (await detailLink.count() > 0) {
      await detailLink.click();
      await page.waitForTimeout(1500);
      const itemsSection = page.locator('main').first();
      if (await itemsSection.count() > 0) {
        await itemsSection.screenshot({
          path: path.join(outputDir, 'zoom_04_kegiatan_volume_calc.png')
        });
        console.log('  -> zoom_04_kegiatan_volume_calc.png captured!');
      }
    }
  }

  // 5. SPH CREATION & TERMS ZOOM
  console.log('[5/12] SPH Creation Terms & Items Zoom...');
  await page.goto(`${baseUrl}/penawaran/create`, { waitUntil: 'networkidle' });
  await page.waitForTimeout(1500);
  const sphCustomerSelect = page.locator('select, combobox').first();
  if (await sphCustomerSelect.count() > 0) {
    await sphCustomerSelect.selectOption({ index: 1 });
    await page.waitForTimeout(1000);
  }
  const sphFormCard = page.locator('main').first();
  if (await sphFormCard.count() > 0) {
    await sphFormCard.screenshot({
      path: path.join(outputDir, 'zoom_05_sph_item_selection.png')
    });
  }

  // SPH DETAIL STATUS & ACTIONS ZOOM
  console.log('[6/12] SPH Detail Actions Zoom...');
  await page.goto(`${baseUrl}/penawaran/3`, { waitUntil: 'networkidle' });
  await page.waitForTimeout(1500);
  const sphActionHeader = page.locator('div:has-text("Q-AND")').locator('..').first();
  if (await sphActionHeader.count() > 0) {
    await sphActionHeader.screenshot({
      path: path.join(outputDir, 'zoom_06_sph_status_actions.png')
    });
  }

  // 7. INVOICE CREATION & TERMIN DP ZOOM
  console.log('[7/12] Invoice Termin & DP Deduction Zoom...');
  await page.goto(`${baseUrl}/faktur/create`, { waitUntil: 'networkidle' });
  await page.waitForTimeout(1500);
  const invForm = page.locator('main').first();
  if (await invForm.count() > 0) {
    await invForm.screenshot({
      path: path.join(outputDir, 'zoom_07_invoice_termin_toggle.png')
    });
  }

  // 8. PAYMENT ALLOCATION & EXCESS ZOOM
  console.log('[8/12] Payment Allocation Table & Excess Deposit Zoom...');
  await page.goto(`${baseUrl}/pembayaran/create`, { waitUntil: 'networkidle' });
  await page.waitForTimeout(1500);
  const custSelect = page.locator('select').first();
  if (await custSelect.count() > 0) {
    await custSelect.selectOption('3');
    await page.waitForTimeout(1000);
  }
  const nominalInput = page.locator('input[type="number"]').first();
  if (await nominalInput.count() > 0) {
    await nominalInput.fill('250000000');
    await page.waitForTimeout(1000);
  }
  const allocTable = page.locator('main').first();
  if (await allocTable.count() > 0) {
    await allocTable.screenshot({
      path: path.join(outputDir, 'zoom_08_payment_allocation_excess.png')
    });
  }

  // 9. DEPOSIT MUTATION TABLE ZOOM
  console.log('[9/12] Deposit Mutation Ledger Zoom...');
  await page.goto(`${baseUrl}/deposits`, { waitUntil: 'networkidle' });
  await page.waitForTimeout(1500);
  const depositTable = page.locator('table').first();
  if (await depositTable.count() > 0) {
    await depositTable.screenshot({
      path: path.join(outputDir, 'zoom_09_deposit_ledger_types.png')
    });
  }

  // 10. RECEIPT PRINT PREVIEW ZOOM
  console.log('[10/12] Receipt Print Preview Zoom...');
  await page.goto(`${baseUrl}/kwitansi/2`, { waitUntil: 'networkidle' });
  await page.waitForTimeout(1500);
  const receiptCard = page.locator('main').first();
  if (await receiptCard.count() > 0) {
    await receiptCard.screenshot({
      path: path.join(outputDir, 'zoom_10_receipt_terbilang_box.png')
    });
  }

  // 11. NUMBERING PATTERN EDITOR ZOOM
  console.log('[11/12] Numbering Settings Zoom...');
  await page.goto(`${baseUrl}/numbering`, { waitUntil: 'networkidle' });
  await page.waitForTimeout(1500);
  const numberingGrid = page.locator('main').first();
  if (await numberingGrid.count() > 0) {
    await numberingGrid.screenshot({
      path: path.join(outputDir, 'zoom_11_numbering_tag_editor.png')
    });
  }

  // 12. ADMIN RESTRICTED PAYMENT BANNER ZOOM
  console.log('[12/12] Admin Restriction Banner Zoom...');
  await page.evaluate(async () => {
    await fetch('/api/auth/logout', { method: 'POST' });
    localStorage.clear();
    sessionStorage.clear();
  });
  await page.goto(`${baseUrl}/login`, { waitUntil: 'networkidle' });
  await page.fill('input[name="username"]', 'admin');
  await page.fill('input[name="password"]', 'admin123');
  await page.click('button[type="submit"]');
  await page.waitForURL(`${baseUrl}/`, { waitUntil: 'networkidle' });
  await page.waitForTimeout(1500);
  await page.goto(`${baseUrl}/pembayaran`, { waitUntil: 'networkidle' });
  await page.waitForTimeout(1500);

  const adminBanner = page.locator('div:has-text("Catatan Akses Admin")').first();
  if (await adminBanner.count() > 0) {
    await adminBanner.screenshot({
      path: path.join(outputDir, 'zoom_12_admin_disabled_payment.png')
    });
  }

  await browser.close();
  console.log('\n========================================================');
  console.log('  BERHASIL MENGAMBIL SELURUH ZOOM-IN SCREENSHOTS!');
  console.log('========================================================\n');
}

captureZoomedScreenshots().catch(err => {
  console.error('\n[ERROR] Pengambilan zoom screenshot gagal:', err);
  process.exit(1);
});

