// 手机视口截图：验证响应式布局
const puppeteer = require('F:/ai-projects/deepseek-film/node_modules/puppeteer-core');
const fs = require('fs');
const path = require('path');

const BASE = process.argv[2] || 'http://47.109.105.254';
const OUT = 'F:/ai-projects/school-control-system/docs/shots';

function findChrome() {
  const cands = [
    'C:/Program Files/Google/Chrome/Application/chrome.exe',
    'C:/Program Files (x86)/Google/Chrome/Application/chrome.exe',
    'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
    'C:/Program Files/Microsoft/Edge/Application/msedge.exe'
  ];
  for (const c of cands) if (fs.existsSync(c)) return c;
  throw new Error('没有浏览器');
}

const sleep = ms => new Promise(r => setTimeout(r, ms));

(async () => {
  fs.mkdirSync(OUT, { recursive: true });
  const browser = await puppeteer.launch({
    executablePath: findChrome(),
    headless: 'new',
    args: ['--no-sandbox', '--lang=zh-CN']
  });
  const page = await browser.newPage();

  // iPhone 14 尺寸
  await page.setViewport({ width: 390, height: 844, deviceScaleFactor: 2, isMobile: true, hasTouch: true });
  await page.setUserAgent('Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1');

  const errors = [];
  page.on('pageerror', e => errors.push(e.message));

  await page.goto(BASE, { waitUntil: 'networkidle0' });
  await sleep(500);
  await page.screenshot({ path: path.join(OUT, 'mobile-01-login.png') });

  // 登录管理员
  await page.type('#loginAccount', 'admin');
  await page.type('#loginPassword', 'admin123');
  await page.click('#loginForm button[type="submit"]');
  await page.waitForSelector('#adminMain:not([hidden])', { timeout: 15000 });
  await page.waitForSelector('#studentBody tr td', { timeout: 15000 });
  await sleep(800);
  await page.screenshot({ path: path.join(OUT, 'mobile-02-admin.png') });

  // 检查页面是否有横向溢出
  const overflow = await page.evaluate(() => {
    const de = document.documentElement;
    return {
      scrollWidth: de.scrollWidth,
      clientWidth: de.clientWidth,
      bodyScrollWidth: document.body.scrollWidth,
      innerWidth: window.innerWidth
    };
  });
  console.log('横向溢出检查: ' + JSON.stringify(overflow));

  // 滚到表格位置再截一张
  await page.evaluate(() => document.querySelector('.panel').scrollIntoView({ block: 'start' }));
  await sleep(400);
  await page.screenshot({ path: path.join(OUT, 'mobile-03-table.png') });

  // 学生端
  await page.evaluate(() => localStorage.clear());
  await page.goto(BASE, { waitUntil: 'networkidle0' });
  await page.type('#loginAccount', '2023210219');
  await page.type('#loginPassword', '18068397291');
  await page.click('#loginForm button[type="submit"]');
  await page.waitForSelector('#studentMain:not([hidden])', { timeout: 15000 });
  await sleep(800);
  await page.screenshot({ path: path.join(OUT, 'mobile-04-student.png') });

  const overflow2 = await page.evaluate(() => ({
    scrollWidth: document.documentElement.scrollWidth,
    clientWidth: document.documentElement.clientWidth
  }));
  console.log('学生页横向溢出: ' + JSON.stringify(overflow2));

  await browser.close();
  console.log('JS 报错: ' + (errors.length ? errors.join(' | ') : '无'));
  console.log('OK');
})().catch(e => {
  console.error('FAIL ' + e.message);
  process.exit(1);
});
