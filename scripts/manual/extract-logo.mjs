import { chromium } from 'playwright';
import path from 'path';
import fs from 'fs';
import { fileURLToPath } from 'url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

async function extractLogo() {
  const rootDir = path.resolve(__dirname, '../../');
  const outputDir = path.join(rootDir, 'docs/manual/assets');
  if (!fs.existsSync(outputDir)) {
    fs.mkdirSync(outputDir, { recursive: true });
  }

  const browser = await chromium.launch({ headless: true });
  const page = await browser.newPage({
    viewport: { width: 800, height: 800 },
    deviceScaleFactor: 2
  });

  const pdfPath = 'file:///C:/Users/HALLO/Downloads/LOGO%20ANDARA.pdf';
  console.log('Loading PDF logo from:', pdfPath);
  await page.goto(pdfPath, { waitUntil: 'load' });
  await page.waitForTimeout(1500);

  // Take screenshot of the PDF view
  const outputPath = path.join(outputDir, 'logo_andara.png');
  await page.screenshot({ path: outputPath });
  await browser.close();

  console.log('Logo saved to:', outputPath);
}

extractLogo().catch(err => {
  console.error('Error extracting logo:', err);
  process.exit(1);
});
