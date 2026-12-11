// What performance.html and concurrency.html share: the data on the perf-data branch, the scenarios, the formatting,
// the tables and the charts (Apache ECharts).
const REPO = 'blue-noah/git-commit-sentinel-bitbucket';
const HOOKS = ['none', 'messages', 'files', 'both'];
const NAMES = { none: 'No hook', messages: 'Commit messages hook', files: 'Files hook', both: 'Both hooks' };
const COLORS = { none: '#257de0', messages: '#f47230', files: '#00b894', both: '#f2a600' };
const TEXT = '#191919', MUTED = '#666666', GRID = '#e5e5e5';
const charts = [];

// The file of the perf-data branch, or the URL in ?data= (to try a page locally).
const dataUrl = file => new URLSearchParams(location.search).get('data')
  ?? `https://raw.githubusercontent.com/${REPO}/perf-data/${file}`;

async function loadRuns(url) {
  const response = await fetch(url, { cache: 'no-cache' });
  return response.ok ? (await response.text()).split('\n').filter(l => l.trim()).map(l => JSON.parse(l)) : [];
}

const $ = id => document.getElementById(id);
const median = xs => {
  if (!xs?.length) return null;
  const s = [...xs].sort((a, b) => a - b), m = s.length >> 1;
  return s.length % 2 ? s[m] : (s[m - 1] + s[m]) / 2;
};
const sec = v => v == null ? '–' : `${v < 10 ? v.toFixed(2) : v.toFixed(1)} s`;
const count = (n, word) => `${n.toLocaleString('en')} ${word}${n === 1 ? '' : 's'}`;
const day = date => new Date(date).toLocaleDateString('en', { day: 'numeric', month: 'short', year: 'numeric' });
const runLabel = run => `${run.date.slice(5, 10)} ${run.commit.slice(0, 7)}`;
const el = (tag, cls, text) => {
  const e = document.createElement(tag);
  if (cls) e.className = cls;
  if (text != null) e.textContent = text;
  return e;
};
const link = (href, text) => Object.assign(el('a', 'underline', text), { href });
const small = text => [el('br'), el('span', 'text-neutral-500 text-xs', text)];
const row = (cells, head) => {
  const tr = el('tr', head ? 'text-left text-neutral-500 border-b border-neutral-200' : 'border-b border-neutral-100');
  cells.forEach((c, i) => {
    const td = el(head ? 'th' : 'td', `py-2 pr-4 align-top font-normal ${i ? 'text-right whitespace-nowrap' : ''}`);
    td.append(...[c].flat());
    tr.append(td);
  });
  return tr;
};
// The time a hook adds to the push without any hook, and the ratio between the two.
const versus = (v, base) => {
  if (v == null || base == null) return [];
  const d = v - base;
  return small(`${d < 0 ? '−' : '+'}${sec(Math.abs(d))} · ×${(v / base).toFixed(1)}`);
};
const chart = (id, option) => {
  const c = echarts.getInstanceByDom($(id)) ?? echarts.init($(id));
  c.setOption({ animation: false, textStyle: { color: TEXT, fontFamily: 'inherit' }, ...option }, true);
  if (!charts.includes(c)) charts.push(c);
  return c;
};
const axis = { axisLine: { lineStyle: { color: GRID } }, axisTick: { show: false }, axisLabel: { color: MUTED } };
const valueAxis = (type, formatter) => ({ type, axisLabel: { color: MUTED, formatter }, splitLine: { lineStyle: { color: GRID } } });

// One line per scenario over the categories, values from value(scenario, index), named at their ends.
function lines(id, categories, value, yAxis, valueFormatter = sec) {
  const recent = categories.length > 30 ? categories.length - 30 : 0;
  return chart(id, {
    grid: { left: 8, right: 140, top: 36, bottom: 8, containLabel: true },
    legend: { top: 0, left: 0, icon: 'roundRect', textStyle: { color: TEXT } },
    tooltip: { trigger: 'axis', valueFormatter },
    xAxis: { type: 'category', data: categories, ...axis },
    yAxis,
    dataZoom: recent ? [{ type: 'inside', startValue: recent }] : [],
    labelLayout: { moveOverlap: 'shiftY' },
    series: HOOKS.map(h => ({
      name: NAMES[h], type: 'line', color: COLORS[h], lineStyle: { width: 2 }, symbolSize: 8,
      showSymbol: categories.length <= 40, connectNulls: true, emphasis: { focus: 'series' },
      endLabel: { show: true, formatter: '{a}', color: TEXT },
      data: categories.map((_, i) => value(h, i)),
    })),
  });
}

// The latest run against the median of up to 10 runs before it, per scenario.
function trend(table, runs, value) {
  table.replaceChildren(row(['', 'Latest', 'Previous runs (median of up to 10)', 'Change'], true));
  const last = runs[runs.length - 1], previous = runs.slice(-11, -1);
  for (const h of HOOKS) {
    const now = value(last, h);
    const before = median(previous.map(r => value(r, h)).filter(v => v != null));
    const change = now == null || before == null
      ? '–' : `${now >= before ? '+' : '−'}${Math.abs((now / before - 1) * 100).toFixed(0)} %`;
    table.append(row([NAMES[h], sec(now), sec(before), change]));
  }
}

// Buttons in one row, one per option; show(option) on click and for the default.
function selector(container, options, label, show, selected) {
  let current;
  const pick = option => {
    current?.classList.remove('bg-neutral-900', 'text-white');
    current = [...container.children].find(b => b.dataset.option === option);
    current.classList.add('bg-neutral-900', 'text-white');
    show(option);
  };
  for (const option of options) {
    const b = el('button', 'px-2 py-1 border border-neutral-300 rounded hover:border-neutral-900', label(option));
    b.dataset.option = option;
    b.onclick = () => pick(option);
    container.append(b);
  }
  pick(selected);
}

function meta(runs, ...details) {
  const latest = runs[runs.length - 1];
  $('meta').replaceChildren(
    `${count(runs.length, 'run')} on main. Latest: ${day(latest.date)}, commit `,
    link(`https://github.com/${REPO}/commit/${latest.commit}`, latest.commit.slice(0, 7)),
    `, Bitbucket ${latest.bitbucket}, ${latest.cpu}`, ...details, ' (',
    link(`https://github.com/${REPO}/actions/runs/${latest.run}`, 'CI run'), ').');
}

function start(file, render) {
  $('data-link').href = dataUrl(file);
  window.addEventListener('resize', () => charts.forEach(c => c.resize()));
  loadRuns(dataUrl(file))
    .then(runs => runs.length
      ? render(runs)
      : $('meta').textContent = 'No run on main yet: the first one appears here a few minutes after the next commit to main.')
    .catch(e => { $('meta').textContent = `Could not load the data: ${e.message}`; });
}
