import { chromium } from 'playwright';
import path from 'path';
import fs from 'fs';
import { fileURLToPath } from 'url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

async function captureAdditional() {
  const rootDir = path.resolve(__dirname, '../../');
  const outputDir = path.join(rootDir, 'docs/manual/assets/screenshots');
  const baseUrl = 'https://cvandaraerp.web.id';

  const browser = await chromium.launch({ headless: true });
  const context = await browser.newContext({
    viewport: { width: 1440, height: 900 },
    deviceScaleFactor: 2
  });
  const page = await context.newPage();

  console.log('[1/4] Capturing Login Dark Mode...');
  await page.goto(`${baseUrl}/login`, { waitUntil: 'networkidle' });
  // Click theme toggle button if available
  const themeBtn = page.locator('button[aria-label*="mode"], button:has(svg.lucide-moon), button:has(svg.lucide-sun)').first();
  if (await themeBtn.count() > 0) {
    await themeBtn.click();
    await page.waitForTimeout(600);
  }
  await page.screenshot({ path: path.join(outputDir, '31_login_dark_mode.png') });

  console.log('[2/4] Logging in as Operator...');
  await page.fill('input[name="username"]', 'operator');
  await page.fill('input[name="password"]', 'operator123');
  await page.click('button[type="submit"]');
  await page.waitForURL(`${baseUrl}/`, { waitUntil: 'networkidle' });
  await page.waitForTimeout(1000);

  console.log('[3/4] Capturing Rekap with Filter Applied...');
  await page.goto(`${baseUrl}/rekap`, { waitUntil: 'networkidle' });
  await page.waitForTimeout(1500);
  await page.screenshot({ path: path.join(outputDir, '32_rekap_filtered_view.png') });

  console.log('[4/4] Capturing Customer Statement / Detail...');
  await page.goto(`${baseUrl}/customers/1`, { waitUntil: 'networkidle' });
  await page.waitForTimeout(1500);
  await page.screenshot({ path: path.join(outputDir, '33_customer_statement_view.png') });

  await browser.close();
  console.log('Additional screenshots captured successfully!');
}

captureAdditional().catch(err => {
  console.error('Error capturing additional screenshots:', err);
  process.exit(1);
});
