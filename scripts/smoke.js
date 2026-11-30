// 交互冒烟测试：监听 JS 报错，走一遍主要操作
const puppeteer = require('F:/ai-projects/deepseek-film/node_modules/puppeteer-core');
const fs = require('fs');

const BASE = process.argv[2] || 'http://127.0.0.1:8080';
const errors = [];
const logs = [];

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
  const browser = await puppeteer.launch({
    executablePath: findChrome(),
    headless: 'new',
    args: ['--no-sandbox', '--lang=zh-CN']
  });
  const page = await browser.newPage();
  await page.setViewport({ width: 1440, height: 900 });

  page.on('pageerror', e => errors.push('[pageerror] ' + e.message));
  page.on('console', m => {
    if (m.type() === 'error') logs.push('[console.error] ' + m.text());
  });
  page.on('requestfailed', r => errors.push('[requestfailed] ' + r.url() + ' ' + r.failure().errorText));

  await page.goto(BASE, { waitUntil: 'networkidle0' });

  // 登录失败的情况
  await page.type('#loginAccount', 'admin');
  await page.type('#loginPassword', 'wrongpass');
  await page.click('#loginForm button[type="submit"]');
  await sleep(700);
  const errText = await page.$eval('#loginError', n => n.hidden ? '' : n.textContent);
  console.log('错误密码提示: ' + (errText || '(无)'));
  await page.$eval('#loginPassword', n => n.value = '');

  // 正确登录
  await page.type('#loginPassword', 'admin123');
  await page.click('#loginForm button[type="submit"]');
  await page.waitForSelector('#adminMain:not([hidden])', { timeout: 10000 });
  await page.waitForSelector('#studentBody tr td', { timeout: 10000 });
  await sleep(600);
  console.log('管理员进入，学生行数: ' + (await page.$$('#studentBody tr')).length);

  // 排序
  await page.click('th[data-sort="score"]');
  await sleep(600);
  const firstScore = await page.$eval('#studentBody tr td:nth-child(8)', n => n.textContent);
  console.log('按成绩升序第一行成绩: ' + firstScore);

  // 搜索
  await page.type('#searchInput', '张');
  await sleep(900);
  console.log('搜索“张”结果行数: ' + (await page.$$('#studentBody tr')).length);
  await page.$eval('#searchInput', n => { n.value = ''; n.dispatchEvent(new Event('input')); });
  await sleep(700);

  // 学院筛选
  let items = await page.$$('.college-item');
  await items[3].click();
  await sleep(700);
  console.log('点第三个学院后行数: ' + (await page.$$('#studentBody tr')).length);
  items = await page.$$('.college-item');
  await items[0].click();
  await sleep(600);

  // 打开新增学生弹窗再关掉
  await page.click('#btnAddStudent');
  await sleep(400);
  console.log('新增弹窗字段数: ' + (await page.$$('#modalForm .field')).length);
  await page.click('#modalCancel');
  await sleep(200);

  // 改密码弹窗
  await page.click('#btnPassword');
  await sleep(300);
  await page.click('#modalCancel');

  // 学生端
  await page.evaluate(() => localStorage.clear());
  await page.goto(BASE, { waitUntil: 'networkidle0' });
  await page.type('#loginAccount', '2023210219');
  await page.type('#loginPassword', '18068397291');
  await page.click('#loginForm button[type="submit"]');
  await page.waitForSelector('#studentMain:not([hidden])', { timeout: 10000 });
  await sleep(700);
  const cells = await page.$$eval('#profileGrid .profile-cell', ns => ns.length);
  console.log('学生档案格数: ' + cells);

  // 学生尝试访问管理员接口（应被后端拒绝）
  const forbidden = await page.evaluate(async () => {
    const t = localStorage.getItem('scs_token');
    const r = await fetch('/api/stats', { headers: { 'X-Auth-Token': t } });
    return r.status;
  });
  console.log('学生调 /api/stats 状态码: ' + forbidden);

  await browser.close();
  console.log('---');
  console.log('JS 报错数: ' + errors.length);
  errors.forEach(e => console.log('  ' + e));
  console.log('控制台 error 数: ' + logs.length);
  logs.slice(0, 10).forEach(e => console.log('  ' + e));
})().catch(e => {
  console.error('SMOKE FAIL: ' + e.message);
  process.exit(1);
});
