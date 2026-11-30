/* ============================================================
   校园信息统一管理系统 —— 前端
   纯原生 JS，没有构建步骤，改完刷新就生效
   ============================================================ */

const API = {
  token: localStorage.getItem('scs_token') || '',

  async call(method, path, body) {
    const headers = { 'Content-Type': 'application/json' };
    if (this.token) headers['X-Auth-Token'] = this.token;
    const res = await fetch(path, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body)
    });
    let json;
    try {
      json = await res.json();
    } catch (e) {
      throw new Error('服务端返回的不是 JSON，状态码 ' + res.status);
    }
    if (!res.ok || json.success === false) {
      const err = new Error(json.message || ('请求失败 ' + res.status));
      err.status = res.status;
      throw err;
    }
    return json.data;
  },

  get(p) { return this.call('GET', p); },
  post(p, b) { return this.call('POST', p, b || {}); },
  put(p, b) { return this.call('PUT', p, b || {}); },
  del(p) { return this.call('DELETE', p); },

  setToken(t) {
    this.token = t || '';
    if (t) localStorage.setItem('scs_token', t);
    else localStorage.removeItem('scs_token');
  }
};

const state = {
  me: null,
  colleges: [],
  students: [],
  total: 0,
  page: 1,
  size: 20,
  keyword: '',
  colId: null,
  scoreRange: '',
  sortBy: 'stuId',
  order: 'asc',
  stats: null
};

const $ = (id) => document.getElementById(id);
const el = (tag, cls, text) => {
  const n = document.createElement(tag);
  if (cls) n.className = cls;
  if (text !== undefined) n.textContent = text;
  return n;
};

function toast(msg, bad) {
  const t = $('toast');
  t.textContent = msg;
  t.className = 'toast' + (bad ? ' bad' : '');
  t.hidden = false;
  clearTimeout(toast._timer);
  toast._timer = setTimeout(() => { t.hidden = true; }, 2600);
}

function showMsg(node, msg, ok) {
  node.textContent = msg;
  node.className = 'form-msg' + (ok ? ' ok' : '');
  node.hidden = !msg;
}

/* ==================== 登录 / 注册 ==================== */

document.querySelectorAll('[data-auth-tab]').forEach(btn => {
  btn.addEventListener('click', () => {
    document.querySelectorAll('[data-auth-tab]').forEach(b => b.classList.remove('active'));
    btn.classList.add('active');
    const isLogin = btn.dataset.authTab === 'login';
    $('loginForm').hidden = !isLogin;
    $('registerForm').hidden = isLogin;
  });
});

$('loginForm').addEventListener('submit', async (e) => {
  e.preventDefault();
  const err = $('loginError');
  showMsg(err, '');
  try {
    const data = await API.post('/api/auth/login', {
      account: $('loginAccount').value.trim(),
      password: $('loginPassword').value
    });
    API.setToken(data.token);
    state.me = data;
    await enterApp();
  } catch (ex) {
    showMsg(err, ex.message);
  }
});

$('registerForm').addEventListener('submit', async (e) => {
  e.preventDefault();
  const msg = $('registerMsg');
  showMsg(msg, '');
  try {
    const d = await API.post('/api/auth/register', {
      stuId: $('regStuId').value.trim(),
      mobile: $('regMobile').value.trim(),
      confirmMobile: $('regMobile2').value.trim()
    });
    showMsg(msg, d.message + '，现在用学号登录。', true);
    $('regStuId').value = '';
    $('regMobile').value = '';
    $('regMobile2').value = '';
    setTimeout(() => {
      document.querySelector('[data-auth-tab="login"]').click();
    }, 900);
  } catch (ex) {
    showMsg(msg, ex.message);
  }
});

/* ==================== 进入系统 ==================== */

async function enterApp() {
  $('authView').hidden = true;
  $('appView').hidden = false;
  const who = $('whoami');
  who.textContent = '';
  if (state.me.role === 'ADMIN') {
    who.textContent = '管理员';
  } else {
    who.appendChild(document.createTextNode(state.me.displayName));
    who.appendChild(el('span', 'who-id', state.me.stuId));
  }

  if (state.me.role === 'ADMIN') {
    $('adminMain').hidden = false;
    $('studentMain').hidden = true;
    await loadColleges();
    await loadStats();
    await loadStudents();
  } else {
    $('adminMain').hidden = true;
    $('studentMain').hidden = false;
    await loadStudentSelf();
  }
  checkHealth();
}

async function checkHealth() {
  const badge = $('dbBadge');
  try {
    const h = await API.get('/api/health');
    badge.textContent = h.db.startsWith('ok') ? '数据库已连接' : '数据库异常';
    badge.className = 'chip ' + (h.db.startsWith('ok') ? 'ok' : 'bad');
    badge.title = h.db + '\n' + h.config + '\n在线会话 ' + h.online;
  } catch (e) {
    badge.textContent = '数据库异常';
    badge.className = 'chip bad';
    badge.title = e.message;
  }
}

$('btnLogout').addEventListener('click', async () => {
  try { await API.post('/api/auth/logout'); } catch (e) { /* 忽略 */ }
  API.setToken('');
  state.me = null;
  $('appView').hidden = true;
  $('authView').hidden = false;
  $('loginPassword').value = '';
});

/* ==================== 改密码 ==================== */

$('btnPassword').addEventListener('click', () => {
  openModal('修改密码', [
    { name: 'oldPassword', label: '原密码', type: 'password', full: true },
    { name: 'newPassword', label: '新密码', type: 'password', full: true },
    { name: 'newPassword2', label: '再输一次', type: 'password', full: true }
  ], async (v) => {
    if (v.newPassword !== v.newPassword2) throw new Error('两次新密码不一样');
    const d = await API.post('/api/auth/password', {
      oldPassword: v.oldPassword, newPassword: v.newPassword
    });
    toast(d.message);
  });
});

/* ==================== 学院 ==================== */

async function loadColleges() {
  const d = await API.get('/api/colleges');
  state.colleges = d.list;
  renderColleges();
}

function renderColleges() {
  const ul = $('collegeList');
  ul.innerHTML = '';

  const all = el('li', 'college-item' + (state.colId === null ? ' active' : ''));
  all.appendChild(el('span', 'college-name', '全部学生'));
  all.appendChild(el('span', 'college-count',
    state.stats && state.stats.total !== undefined ? state.stats.total : ''));
  all.addEventListener('click', () => { state.colId = null; state.page = 1; loadStudents(); renderColleges(); });
  ul.appendChild(all);

  const orphan = state.stats && state.stats.unassigned ? state.stats.unassigned : 0;
  if (orphan > 0) {
    const li = el('li', 'college-item' + (state.colId === 0 ? ' active' : ''));
    li.appendChild(el('span', 'college-name', '未分配学院'));
    li.appendChild(el('span', 'college-count', orphan));
    li.addEventListener('click', () => { state.colId = 0; state.page = 1; loadStudents(); renderColleges(); });
    ul.appendChild(li);
  }

  state.colleges.forEach(c => {
    const li = el('li', 'college-item' + (state.colId === c.colId ? ' active' : ''));
    const name = el('span', 'college-name', c.colName);
    name.title = c.colName + '　院长：' + c.colMaster;
    li.appendChild(name);

    const count = el('span', 'college-count', c.studentCount);
    li.appendChild(count);

    const ops = el('span', 'mini-ops');
    const edit = el('button', 'mini-btn', '改');
    edit.addEventListener('click', (ev) => { ev.stopPropagation(); editCollege(c); });
    const del = el('button', 'mini-btn', '删');
    del.addEventListener('click', (ev) => { ev.stopPropagation(); deleteCollege(c); });
    ops.appendChild(edit);
    ops.appendChild(del);
    li.appendChild(ops);

    li.addEventListener('click', () => {
      state.colId = c.colId; state.page = 1; loadStudents(); renderColleges();
    });
    ul.appendChild(li);
  });
}

$('btnAddCollege').addEventListener('click', () => {
  openModal('新增学院', [
    { name: 'colName', label: '学院名称', full: true },
    { name: 'colMaster', label: '院长', full: true }
  ], async (v) => {
    await API.post('/api/colleges', v);
    await loadColleges();
    await loadStats();
    toast('学院已新增');
  });
});

function editCollege(c) {
  openModal('修改学院：' + c.colName, [
    { name: 'colName', label: '学院名称', value: c.colName, full: true },
    { name: 'colMaster', label: '院长', value: c.colMaster, full: true }
  ], async (v) => {
    await API.put('/api/colleges/' + c.colId, v);
    await loadColleges();
    await loadStats();
    toast('学院已修改');
  });
}

function deleteCollege(c) {
  if (c.studentCount > 0) {
    // 这就是原来两套系统打架的地方，现在直接把原因说清楚
    openModal('不能删除「' + c.colName + '」', [
      { name: '_info', label: '原因', type: 'info', full: true,
        value: '这个学院下面还有 ' + c.studentCount + ' 名学生。' +
               '删掉学院会让这些学生失去归属，所以系统拒绝删除。' +
               '要删的话，先把学生转到其他学院。' }
    ], async () => {
      const moved = await API.post('/api/colleges/' + c.colId + '/move-students', { toColId: null });
      toast(moved.message);
      await loadColleges();
      await loadStats();
      await loadStudents();
    }, '把学生全部改成「未分配」');
    return;
  }
  if (!confirm('确定删除学院「' + c.colName + '」吗？此操作不可撤销。')) return;
  API.del('/api/colleges/' + c.colId)
    .then(async () => {
      toast('学院已删除');
      if (state.colId === c.colId) state.colId = null;
      await loadColleges();
      await loadStats();
      await loadStudents();
    })
    .catch(e => toast(e.message, true));
}

/* ==================== 统计 ==================== */

async function loadStats() {
  state.stats = await API.get('/api/stats');
  const s = state.stats;
  const row = $('statRow');
  row.innerHTML = '';
  const items = [
    ['学生总数', s.total, '人'],
    ['学院数量', s.colleges, '个'],
    ['平均成绩', s.avgScore, '分'],
    ['未分配学院', s.unassigned, '人']
  ];
  items.forEach(([label, value, unit]) => {
    const box = el('div', 'stat');
    box.appendChild(el('div', 'stat-label', label));
    const v = el('div', 'stat-value');
    v.appendChild(document.createTextNode(value));
    if (unit) v.appendChild(el('span', 'stat-unit', unit));
    box.appendChild(v);
    row.appendChild(box);
  });
  renderColleges();
}

/* ==================== 学生列表 ==================== */

function buildQuery() {
  const q = new URLSearchParams();
  q.set('page', state.page);
  q.set('size', state.size);
  q.set('sortBy', state.sortBy);
  q.set('order', state.order);
  if (state.keyword) q.set('keyword', state.keyword);
  if (state.colId !== null) q.set('colId', state.colId);
  if (state.scoreRange) {
    const [a, b] = state.scoreRange.split('-');
    q.set('minScore', a);
    q.set('maxScore', b);
  }
  return q.toString();
}

async function loadStudents() {
  setTableState('loading');
  try {
    const d = await API.get('/api/students?' + buildQuery());
    state.students = d.list;
    state.total = d.total;
    renderStudents();
    renderColleges();
    $('pageInfo').textContent = state.total === 0
      ? '没有记录'
      : '第 ' + state.page + ' 页，共 ' + state.total + ' 条';
    $('btnPrev').disabled = state.page <= 1;
    $('btnNext').disabled = state.page * state.size >= state.total;
  } catch (e) {
    setTableState('error', e.message);
    $('pageInfo').textContent = '读取失败';
    $('btnPrev').disabled = true;
    $('btnNext').disabled = true;
  }
}

/* 表格的三种非满态。满态由 renderStudents 画。 */
function setTableState(kind, message) {
  const tbody = $('studentBody');
  tbody.innerHTML = '';

  if (kind === 'loading') {
    for (let r = 0; r < 4; r++) {
      const tr = el('tr', 'skeleton-row');
      for (let c = 0; c < 10; c++) {
        const td = document.createElement('td');
        const bar = el('span', 'skel');
        bar.style.width = (c === 3 ? 88 : c === 8 ? 64 : 72) + 'px';
        td.appendChild(bar);
        tr.appendChild(td);
      }
      tbody.appendChild(tr);
    }
    return;
  }

  const tr = el('tr', 'empty-row');
  const td = document.createElement('td');
  td.colSpan = 10;
  if (kind === 'error') {
    td.appendChild(el('p', 'state-title', '档案没读出来'));
    td.appendChild(el('p', 'state-note', message || '服务端没有响应'));
    const retry = el('button', 'btn btn-line btn-xs', '重试');
    retry.type = 'button';
    retry.addEventListener('click', () => loadStudents());
    td.appendChild(retry);
  } else {
    td.appendChild(el('p', 'state-title', '这里还没有学生'));
    td.appendChild(el('p', 'state-note', state.keyword || state.colId !== null
      ? '换个关键词，或者点左边的「全部学生」看全量。'
      : '点右上角的「新增学生」把第一条档案建起来。'));
  }
  tr.appendChild(td);
  tbody.appendChild(tr);
}

function renderStudents() {
  const tbody = $('studentBody');
  tbody.innerHTML = '';
  if (!state.students.length) {
    setTableState('empty');
    return;
  }
  state.students.forEach(s => {
    const tr = document.createElement('tr');

    /* data-label 给手机用：窄屏时每条档案堆成一列，靠这个当字段名 */
    const cell = (label, cls, text) => {
      const td = el('td', cls || '', text);
      td.dataset.label = label;
      return td;
    };

    const idTd = cell('学号');
    idTd.appendChild(el('strong', '', s.stuId));
    tr.appendChild(idTd);

    tr.appendChild(cell('姓名', '', s.stuName));
    tr.appendChild(cell('性别', '', s.gender));
    tr.appendChild(cell('专业', '', s.major));
    tr.appendChild(cell('手机号', '', s.mobile));
    tr.appendChild(cell('辅导员', '', s.mentor));
    tr.appendChild(cell('生源地', '', s.province));
    tr.appendChild(cell('成绩', 'score-cell', s.score));

    const colTd = cell('学院', 'cell-college');
    if (s.colName) {
      colTd.textContent = s.colName;
    } else {
      colTd.appendChild(el('span', 'tag-none', '未分配'));
    }
    tr.appendChild(colTd);

    const opTd = el('td', 'col-actions');
    const ops = el('div', 'row-ops');
    const edit = el('button', 'mini-btn', '编辑');
    edit.type = 'button';
    edit.addEventListener('click', () => editStudent(s));
    const del = el('button', 'mini-btn', '删除');
    del.type = 'button';
    del.addEventListener('click', () => deleteStudent(s));
    ops.appendChild(edit);
    ops.appendChild(del);
    opTd.appendChild(ops);
    tr.appendChild(opTd);

    tbody.appendChild(tr);
  });
}

function collegeOptions(selected) {
  let html = '<option value="">未分配学院</option>';
  state.colleges.forEach(c => {
    html += '<option value="' + c.colId + '"' + (selected === c.colId ? ' selected' : '') + '>' +
      escapeHtml(c.colName) + '</option>';
  });
  return html;
}

function escapeHtml(s) {
  return String(s == null ? '' : s).replace(/[&<>"']/g, m => ({
    '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
  })[m]);
}

$('btnAddStudent').addEventListener('click', () => {
  openModal('新增学生', [
    { name: 'stuId', label: '学号', hint: '建好之后不能改' },
    { name: 'stuName', label: '姓名' },
    { name: 'gender', label: '性别', type: 'select', options: [['男', '男'], ['女', '女']] },
    { name: 'major', label: '专业' },
    { name: 'mobile', label: '手机号', hint: '也是学生登录的初始密码' },
    { name: 'mentor', label: '辅导员' },
    { name: 'province', label: '生源地' },
    { name: 'score', label: '成绩', type: 'number', min: 0, max: 100 },
    { name: 'colId', label: '学院', type: 'college' }
  ], async (v) => {
    v.colId = v.colId === '' ? null : Number(v.colId);
    v.score = Number(v.score);
    await API.post('/api/students', v);
    await loadStudents();
    await loadStats();
    toast('学生已新增');
  });
});

function editStudent(s) {
  openModal('编辑学生：' + s.stuName, [
    { name: 'stuId', label: '学号', value: s.stuId, readonly: true },
    { name: 'stuName', label: '姓名', value: s.stuName },
    { name: 'gender', label: '性别', type: 'select',
      options: [['男', '男'], ['女', '女']], value: s.gender },
    { name: 'major', label: '专业', value: s.major },
    { name: 'mobile', label: '手机号', value: s.mobile },
    { name: 'mentor', label: '辅导员', value: s.mentor },
    { name: 'province', label: '生源地', value: s.province },
    { name: 'score', label: '成绩', type: 'number', min: 0, max: 100, value: s.score },
    { name: 'colId', label: '学院', type: 'college', value: s.colId }
  ], async (v) => {
    v.colId = v.colId === '' ? null : Number(v.colId);
    v.score = Number(v.score);
    await API.put('/api/students/' + s.stuId, v);
    await loadStudents();
    await loadStats();
    toast('学生信息已更新');
  });
}

function deleteStudent(s) {
  if (!confirm('确定删除学生「' + s.stuName + '（' + s.stuId + '）」吗？\n他的登录账号会一起删除。')) return;
  API.del('/api/students/' + s.stuId)
    .then(async () => {
      toast('学生已删除');
      await loadStudents();
      await loadStats();
    })
    .catch(e => toast(e.message, true));
}

/* 搜索 / 筛选 / 排序 / 翻页 */
let searchTimer = null;
$('searchInput').addEventListener('input', (e) => {
  clearTimeout(searchTimer);
  searchTimer = setTimeout(() => {
    state.keyword = e.target.value.trim();
    state.page = 1;
    loadStudents();
  }, 260);
});

$('scoreFilter').addEventListener('change', (e) => {
  state.scoreRange = e.target.value;
  state.page = 1;
  loadStudents();
});

document.querySelectorAll('th[data-sort]').forEach(th => {
  th.addEventListener('click', () => {
    const key = th.dataset.sort;
    if (state.sortBy === key) {
      state.order = state.order === 'asc' ? 'desc' : 'asc';
    } else {
      state.sortBy = key;
      state.order = 'asc';
    }
    document.querySelectorAll('th[data-sort]').forEach(t => t.classList.remove('sorted', 'asc'));
    th.classList.add('sorted');
    if (state.order === 'asc') th.classList.add('asc');
    state.page = 1;
    loadStudents();
  });
});

$('btnPrev').addEventListener('click', () => {
  if (state.page > 1) { state.page--; loadStudents(); }
});
$('btnNext').addEventListener('click', () => {
  if (state.page * state.size < state.total) { state.page++; loadStudents(); }
});

/* ==================== 学生自己的页面 ==================== */

async function loadStudentSelf() {
  try {
    const d = await API.get('/api/students/' + state.me.stuId);
    const s = d.data;
    const grid = $('profileGrid');
    grid.innerHTML = '';
    const cells = [
      ['学号', s.stuId, true], ['姓名', s.stuName], ['性别', s.gender],
      ['专业', s.major], ['学院', s.colName || '未分配'], ['辅导员', s.mentor],
      ['手机号', s.mobile, true], ['生源地', s.province],
      ['成绩', s.score, true]
    ];
    cells.forEach(([k, v, mono]) => {
      const box = el('div', 'profile-cell');
      box.appendChild(el('div', 'k', k));
      const val = el('div', 'v' + (mono ? ' mono' : '') + (k === '学院' ? ' cool' : ''),
        v == null ? '—' : v);
      box.appendChild(val);
      grid.appendChild(box);
    });
    $('pfName').value = s.stuName || '';
    $('pfMobile').value = s.mobile || '';
    $('pfProvince').value = s.province || '';

    const st = await API.get('/api/stats/me');
    const box = $('studentStats');
    box.innerHTML = '';
    const stats = [
      ['我的成绩', st.score, '分', 'lead'],
      ['全体排名', st.rank, '/ ' + st.total, ''],
      ['所属学院', st.colName || '未分配', '', 'text wide']
    ];
    stats.forEach(([k, v, unit, modifier]) => {
      const b = el('div', 'sstat'
        + (modifier.includes('wide') ? ' wide' : '')
        + (modifier.includes('lead') ? ' lead' : ''));
      b.appendChild(el('div', 'k', k));
      const val = el('div', 'v' + (modifier.includes('text') ? ' text' : ''));
      val.appendChild(document.createTextNode(v));
      if (unit) val.appendChild(el('small', '', ' ' + unit));
      b.appendChild(val);
      box.appendChild(b);
    });
  } catch (e) {
    toast(e.message, true);
  }
}

$('profileForm').addEventListener('submit', async (e) => {
  e.preventDefault();
  try {
    await API.put('/api/students/' + state.me.stuId, {
      stuName: $('pfName').value.trim(),
      mobile: $('pfMobile').value.trim(),
      province: $('pfProvince').value.trim()
    });
    toast('资料已保存');
    await loadStudentSelf();
  } catch (ex) {
    toast(ex.message, true);
  }
});

/* ==================== 弹窗组件 ==================== */

let modalSubmitHandler = null;

function openModal(title, fields, onSubmit, submitText) {
  $('modalTitle').textContent = title;
  const form = $('modalForm');
  form.innerHTML = '';

  fields.forEach(f => {
    const wrap = el('label', 'field' + (f.full ? ' full' : ''));
    wrap.appendChild(el('span', 'field-label', f.label));

    if (f.type === 'info') {
      const p = el('p', 'form-lead', f.value);
      p.style.margin = '0';
      wrap.innerHTML = '';
      wrap.appendChild(el('span', 'field-label', f.label));
      wrap.appendChild(p);
      form.appendChild(wrap);
      return;
    }

    let input;
    if (f.type === 'select') {
      input = document.createElement('select');
      f.options.forEach(([val, text]) => {
        const o = document.createElement('option');
        o.value = val;
        o.textContent = text;
        if (String(f.value) === String(val)) o.selected = true;
        input.appendChild(o);
      });
    } else if (f.type === 'college') {
      input = document.createElement('select');
      input.innerHTML = collegeOptions(f.value);
    } else {
      input = document.createElement('input');
      input.type = f.type || 'text';
      if (f.min !== undefined) input.min = f.min;
      if (f.max !== undefined) input.max = f.max;
      if (f.value !== undefined && f.value !== null) input.value = f.value;
      if (f.readonly) {
        input.readOnly = true;
        input.style.background = 'var(--wash)';
        input.style.color = 'var(--ink-3)';
      }
    }
    input.name = f.name;
    if (f.hint) input.placeholder = f.hint;
    wrap.appendChild(input);
    form.appendChild(wrap);
  });

  showMsg($('modalMsg'), '');
  $('modal').hidden = false;
  $('modalSubmit').textContent = submitText || '确定';
  $('modalSubmit').disabled = false;

  modalSubmitHandler = async () => {
    const values = {};
    fields.forEach(f => {
      if (f.type === 'info') return;
      const node = form.querySelector('[name="' + f.name + '"]');
      values[f.name] = node ? node.value.trim() : '';
    });
    const btn = $('modalSubmit');
    btn.disabled = true;
    try {
      await onSubmit(values);
      closeModal();
    } catch (e) {
      showMsg($('modalMsg'), e.message);
    } finally {
      btn.disabled = false;
    }
  };

  const first = form.querySelector('input:not([readonly]), select');
  if (first) setTimeout(() => first.focus(), 40);
}

function closeModal() {
  $('modal').hidden = true;
  modalSubmitHandler = null;
}

$('modalSubmit').addEventListener('click', () => {
  if (modalSubmitHandler) modalSubmitHandler();
});
$('modalCancel').addEventListener('click', closeModal);
$('modalClose').addEventListener('click', closeModal);
$('modal').addEventListener('click', (e) => {
  if (e.target === $('modal')) closeModal();
});
$('modalForm').addEventListener('submit', (e) => {
  e.preventDefault();
  if (modalSubmitHandler) modalSubmitHandler();
});
document.addEventListener('keydown', (e) => {
  if (e.key === 'Escape' && !$('modal').hidden) closeModal();
});

/* ==================== 启动 ==================== */

(async function boot() {
  if (!API.token) return;
  try {
    state.me = await API.get('/api/auth/me');
    await enterApp();
  } catch (e) {
    API.setToken('');
    state.me = null;
  }
})();
