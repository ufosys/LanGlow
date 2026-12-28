'use strict';
const $ = id => document.getElementById(id);
const root = document.documentElement;
let state = {on:false, mode:'white', brightness:100, temp:50, hex:'#9955ff'};
let moods = [], revision = 0, pending = 0, reading = false, ready = false;
let timer, messageTimer, queue = Promise.resolve();
let failedPolls = 0, pollHandle;
let confirmedState;

const themes = ['Midnight Glass', 'AMOLED Black', 'Frosted Light'];
function applyTheme(name) {
  const index = themes.includes(name) ? themes.indexOf(name) : 0;
  root.dataset.theme = ['midnight', 'amoled', 'frost'][index];
  $('theme').title = $('theme').ariaLabel =
    themes[index] + ' · Switch to ' + themes[(index + 1) % themes.length];
  document.querySelector('meta[name="theme-color"]').content =
    getComputedStyle(root).getPropertyValue('--surface').trim();
  $('theme').onclick = () => {
    const next = themes[(index + 1) % themes.length];
    applyTheme(next);
    try { localStorage.setItem('glow.theme', next); } catch {}
    toast(next);
  };
}
let savedTheme;
try { savedTheme = localStorage.getItem('glow.theme'); } catch {}
applyTheme(savedTheme);

function toast(message) {
  $('toast').textContent = message;
  $('toast').showPopover();
  clearTimeout(messageTimer);
  messageTimer = setTimeout(() => $('toast').hidePopover(), 3500);
}

async function api(path, body) {
  const response = await fetch('/api/' + path, {
    ...(body ? {method:'POST', headers:{'Content-Type':'application/json'}, body:JSON.stringify(body)} : {}),
    // Leave room for a locked command, discovery and a final reconnect.
    signal:AbortSignal.timeout(65000)
  });
  const data = await response.json();
  if (!response.ok) throw Error(typeof data.detail === 'string' ? data.detail : 'Request failed');
  return data;
}

function statusText(value) {
  $('status').textContent = value;
  $('status').dataset.state = value;
}

// The bulb owns the timer. A local deadline keeps the display ticking between polls.
let deadline = 0, tickHandle;
function tick() {
  clearTimeout(tickHandle);
  const ms = deadline - Date.now();
  const seconds = Math.ceil(ms / 1000);
  if (seconds <= 0) {
    $('remaining').textContent = 'Off';
    $('countdown').classList.remove('active');
    if (deadline) {
      deadline = 0;
      sync();
    }
    return;
  }
  const parts = [Math.floor(seconds / 60) % 60, seconds % 60];
  if (seconds >= 3600) parts.unshift(Math.floor(seconds / 3600));
  $('remaining').textContent = parts.map(n => String(n).padStart(2,'0')).join(':');
  $('countdown').classList.add('active');
  tickHandle = setTimeout(tick, ms - (seconds - 1) * 1000);
}

function setDuration(minutes) {
  revision++;
  statusText('Syncing');
  send('timer', {minutes});
  $('countdown').open = false;
  $('duration').hidden = true;
  $('custom').ariaExpanded = 'false';
}
for (const chip of document.querySelectorAll('[data-minutes]')) {
  chip.onclick = () => setDuration(Number(chip.dataset.minutes));
}
$('custom').onclick = () => {
  $('duration').hidden = !$('duration').hidden;
  $('custom').ariaExpanded = String(!$('duration').hidden);
  if (!$('duration').hidden) $('minutes').focus();
};
$('duration').onsubmit = e => {
  e.preventDefault();
  setDuration($('minutes').valueAsNumber);
};

function light(s) {
  if (s.mode === 'color') return s.hex;
  const t = s.temp / 100;
  return `rgb(${Math.round(255-77*t)},${Math.round(166+50*t)},${Math.round(83+172*t)})`;
}

function render() {
  const s = state, rgb = s.mode === 'color';
  root.classList.toggle('on', s.on);
  root.classList.toggle('rgb', rgb);
  root.style.setProperty('--light', light(s));
  root.style.setProperty('--strength', .12 + s.brightness / 400);
  $('power').ariaPressed = String(s.on);
  $('power').disabled = !ready;
  $('powerText').textContent = ready ? (s.on ? 'On' : 'Off') : '—';
  $('white').ariaPressed = String(s.mode === 'white');
  $('color').ariaPressed = String(rgb);
  $('palette').hidden = !rgb;
  $('temperature').hidden = rgb;
  $('brightness').value = s.brightness;
  $('brightness').style.setProperty('--fill', (s.brightness-1)*100/99 + '%');
  $('percent').value = s.brightness + '%';
  $('temp').value = s.temp;
  $('kelvin').value = (2700 + s.temp*38) + 'K';
  $('picker').value = s.hex;
  $('code').value = s.hex.toUpperCase();
  for (const dot of document.querySelectorAll('.dot')) dot.ariaPressed = String(dot.value === s.hex);
  moods.forEach((m,i) => {
    const matches = m.mode === s.mode && m.brightness === s.brightness &&
      (rgb ? m.hex.toLowerCase() === s.hex : m.temp === s.temp);
    $('presets').children[i].ariaPressed = String(matches && s.on);
  });
}

function schedulePoll() {
  clearTimeout(pollHandle);
  if (!document.hidden) pollHandle = setTimeout(sync, 9000);
}

async function sync(report=false) {
  if (document.hidden || reading || pending || timer) return;
  clearTimeout(pollHandle);
  const before = revision;
  reading = true;
  try {
    const data = await api('status');
    if (before !== revision) return;
    failedPolls = 0;
    confirmedState = data;
    state = {...data};
    deadline = data.countdown_seconds ? Date.now() + data.countdown_seconds * 1000 : 0;
    tick();
    ready = true;
    render();
    statusText('Online');
  } catch (e) {
    if (before !== revision || document.hidden) return;
    failedPolls++;
    statusText('Offline');
    if (report || failedPolls === 2) toast(e.message);
  } finally {
    reading = false;
    if (before !== revision && !pending && !timer) sync();
    else if (!pending && !timer) schedulePoll();
  }
}

// Serialize writes and ignore status replies that predate a local edit.
function send(path, body) {
  clearTimeout(pollHandle);
  pending++;
  queue = queue.then(async () => {
    let succeeded = false;
    try {
      await api(path, body);
      succeeded = true;
      failedPolls = 0;
      if (path === 'timer') {
        deadline = body.minutes ? Date.now() + body.minutes * 60000 : 0;
        tick();
      }
    }
    catch (e) {
      // Undo the optimistic preview only if no newer edit is waiting.
      if (confirmedState && pending === 1 && !timer) {
        state = {...confirmedState};
        render();
      }
      statusText('Offline');
      toast(e.message);
    }
    finally {
      pending--;
      if (!pending && !timer) {
        if (succeeded) sync();
        else schedulePoll();
      }
    }
  });
}

function change(patch, delay=0, path=null) {
  clearTimeout(timer);
  timer = null;
  revision++;
  Object.assign(state, {on:true}, patch);
  render();
  statusText('Syncing');
  const commit = () => {
    timer = null;
    if (path) send(path, {});
    else if (state.mode === 'color') send('color', {hex:state.hex, brightness:state.brightness});
    else send('white', {temp:state.temp, brightness:state.brightness});
  };
  if (delay) timer = setTimeout(commit, delay);
  else commit();
}

$('power').onclick = () => {
  if (timer) change({});
  revision++;
  state.on = !state.on;
  render();
  statusText('Syncing');
  send('power', {on:state.on});
};
for (const mode of ['white','color']) $(mode).onclick = () => change({mode});
$('brightness').oninput = e => change({brightness:+e.target.value},120);
$('temp').oninput = e => change({mode:'white',temp:+e.target.value},120);
$('picker').oninput = e => change({hex:e.target.value},120);
for (const hex of ['#ff3856','#ff9124','#ffdf36','#32ee99','#00edff','#407aff','#922bff']) {
  const dot = document.createElement('button');
  dot.className = 'dot';
  dot.value = dot.title = hex;
  dot.ariaLabel = 'Set color ' + hex;
  dot.style.setProperty('--c',hex);
  dot.onclick = () => change({hex});
  $('swatches').append(dot);
}

const skies = [
  ['#71384b','#ffb958'],['#275987','#a9edff'],['#391474','#e273ff'],
  ['#58092e','#ff473e'],['#08455e','#00edff']
];
function tile(m,i) {
  const button = document.createElement('button');
  button.className = 'mood';
  button.title = m.name;
  const [sky,sun] = skies[i] || ['#231d37',light(m)];
  button.style.setProperty('--sky',sky);
  button.style.setProperty('--sun',sun);
  const x = [31,80,60,40,90][i%5];
  button.innerHTML = `<svg viewBox="0 0 120 84" preserveAspectRatio="none" aria-hidden="true">
    <circle cx="${x}" cy="28" r="21" fill="#ffffff12"/>
    <circle cx="${x}" cy="28" r="13" fill="#fff9e3" opacity=".86"/>
    <path fill="#16112a" opacity=".39" d="M0 42L21 29 43 44 81 25 120 47V84H0Z"/>
    <path fill="#0c0a20" opacity=".57" d="M0 32L32 48 59 40 79 50 120 33V84H0Z"/>
    <path fill="#09091a" opacity=".65" d="M0 51Q45 44 67 54T120 48V84H0Z"/>
    </svg><span></span>`;
  button.lastChild.textContent = m.name;
  button.onclick = () => change(m,0,'preset/'+m.slug);
  return button;
}
async function loadMoods() {
  try {
    moods = await api('presets');
    $('presets').replaceChildren(...moods.map(tile));
    render();
  } catch (e) { toast(e.message); }
}
$('save').onclick = () => {
  $('name').value = '';
  $('editor').showModal();
  $('name').focus();
};
$('newMood').onsubmit = async e => {
  e.preventDefault();
  const {brightness,mode,temp,hex} = state;
  try {
    await api('presets',{name:$('name').value,brightness,mode,temp,hex});
    $('editor').close();
    await loadMoods();
    toast('Preset saved');
  } catch (err) { toast(err.message); }
};

function link(label,url) {
  const row = document.createElement('div');
  row.className = 'link';
  row.innerHTML = '<div><strong></strong><input readonly></div><button>Copy</button>';
  row.querySelector('strong').textContent = label;
  const field = row.querySelector('input');
  field.value = url;
  field.ariaLabel = label;
  field.onclick = () => field.select();
  row.lastChild.onclick = async () => {
    try {
      if (navigator.clipboard) await navigator.clipboard.writeText(url);
      else {
        field.select();
        if (!document.execCommand('copy')) throw Error();
      }
      toast('Copied');
    } catch {
      field.select();
      toast('Select Copy from the text menu');
    }
  };
  return row;
}
$('phone').onclick = async () => {
  $('network').showModal();
  $('links').textContent = 'Loading…';
  try {
    const info = await api('network-info');
    $('links').replaceChildren(link('Mobile app',info.url),link('Toggle light',info.toggle),
      ...[15,30,60,0].map(m => link(m ? 'Timer · '+m+' min' : 'Cancel timer',info.url+'/api/timer/'+m)),
      ...Object.entries(info.presets).map(([slug,url]) => link(moods.find(m=>m.slug===slug)?.name || slug,url)));
  } catch (e) { $('links').textContent = e.message; }
};
$('rescan').onclick = async () => {
  $('rescan').disabled = true;
  $('rescan').textContent = 'Searching…';
  try { await api('rescan',{}); toast('Bulb located'); sync(true); }
  catch (e) { toast(e.message); }
  finally { $('rescan').disabled = false; $('rescan').textContent = 'Rescan Bulb IP'; }
};
render();
loadMoods();
sync();
document.addEventListener('visibilitychange', () => {
  if (document.hidden) clearTimeout(pollHandle);
  else { sync(); loadMoods(); }
});
