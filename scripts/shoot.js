// 截图脚本：登录页 → 管理员工作台 → 学生个人页
const puppeteer = require('F:/ai-projects/deepseek-film/node_modules/puppeteer-core');
const fs = require('fs');
const path = require('path');

const OUT = 'F:/ai-projects/school-control-system/docs/shots';
const BASE = process.argv[2] || 'http://127.0.0.1:8080';
const PREFIX = process.argv[3] || '';

function findChrome() {
  const cands = [
    'C:/Program Files/Google/Chrome/Application/chrome.exe',
    'C:/Program Files (x86)/Google/Chrome/Application/chrome.exe',
    'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
    'C:/Program Files/Microsoft/Edge/Application/msedge.exe'
  ];
  for (const c of cands) if (fs.existsSync(c)) return c;
  throw new Error('没有找到 Chrome / Edge');
}

(async () => {
  fs.mkdirSync(OUT, { recursive: true });
  const browser = await puppeteer.launch({
    executablePath: findChrome(),
    headless: 'new',
    args: ['--no-sandbox', '--disable-dev-shm-usage', '--lang=zh-CN']
  });
  const page = await browser.newPage();
  await page.setViewport({ width: 1440, height: 900, deviceScaleFactor: 1.5 });

  await page.goto(BASE, { waitUntil: 'networkidle0' });
  await new Promise(r => setTimeout(r, 500));
  await page.screenshot({ path: path.join(OUT, PREFIX + '01-login.png') });

  // 注册页
  await page.click('[data-auth-tab="register"]');
  await new Promise(r => setTimeout(r, 300));
  await page.screenshot({ path: path.join(OUT, PREFIX + '02-register.png') });

  // 管理员登录
  await page.click('[data-auth-tab="login"]');
  await page.type('#loginAccount', 'admin');
  await page.type('#loginPassword', 'admin123');
  await page.click('#loginForm button[type="submit"]');
  await page.waitForSelector('#adminMain:not([hidden])', { timeout: 10000 });
  await new Promise(r => setTimeout(r, 1200));
  await page.screenshot({ path: path.join(OUT, PREFIX + '03-admin.png'), fullPage: false });

  // 打开一个编辑弹窗
  const editBtns = await page.$$('.row-ops .mini-btn');
  if (editBtns.length) {
    await editBtns[0].click();
    await new Promise(r => setTimeout(r, 400));
    await page.screenshot({ path: path.join(OUT, PREFIX + '04-edit-modal.png') });
    await page.click('#modalCancel');
  }

  // 学生登录
  await page.evaluate(() => localStorage.clear());
  await page.goto(BASE, { waitUntil: 'networkidle0' });
  await page.type('#loginAccount', '2023210219');
  await page.type('#loginPassword', '18068397291');
  await page.click('#loginForm button[type="submit"]');
  await page.waitForSelector('#studentMain:not([hidden])', { timeout: 10000 });
  await new Promise(r => setTimeout(r, 900));
  await page.screenshot({ path: path.join(OUT, PREFIX + '05-student.png') });

  // 收集控制台报错
  const errors = [];
  page.on('pageerror', e => errors.push(e.message));
  await new Promise(r => setTimeout(r, 300));

  await browser.close();
  console.log('OK 截图完成 -> ' + OUT);
  if (errors.length) console.log('页面错误: ' + errors.join(' | '));
})().catch(e => {
  console.error('FAIL', e.message);
  process.exit(1);
});
