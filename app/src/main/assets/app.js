(() => {
  const PRIZES = [1,5,10,20,50,100,200,300,500,750,1000,2500,5000,10000,15000,20000,30000,50000,100000,300000];
  const STORAGE_KEY = 'affari_tuoi_v31_state';
  const channel = ('BroadcastChannel' in window) ? new BroadcastChannel('affari_tuoi_v31') : null;

  const defaultState = () => ({
    playerName: '',
    playerCount: 2,
    phase: 'SETUP', // SETUP | INTRO | PICK_TEAM | OPEN_PACKS | OFFER | AWAITING_SWAP_PICK | FINALE | ENDED
    packs: [],
    myPackId: null,
    openedCount: 0,
    offer: 0,
    swapUsed: false,
    swapAnim: false,
    banner: 'Inserite i dati e premete Nuova partita.'
  });

  let state = loadState();

  function loadState() {
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      return raw ? { ...defaultState(), ...JSON.parse(raw) } : defaultState();
    } catch { return defaultState(); }
  }

  function shuffle(arr) {
    const a = arr.slice();
    for (let i = a.length - 1; i > 0; i--) {
      const j = Math.floor(Math.random() * (i + 1));
      [a[i], a[j]] = [a[j], a[i]];
    }
    return a;
  }

  function saveState() {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(state));
    channel?.postMessage(state);
    render();
  }

  function startNewGame() {
    const nameEl = document.getElementById('playerName');
    const countEl = document.getElementById('playerCount');
    const name = (nameEl?.value || '').trim() || 'Famiglia';
    const count = Math.max(1, parseInt(countEl?.value || '2', 10) || 2);
    const values = shuffle(PRIZES);

    state = {
      ...defaultState(),
      playerName: name,
      playerCount: count,
      phase: 'INTRO',
      packs: Array.from({ length: 20 }, (_, i) => ({ id: i + 1, value: values[i], opened: false })),
      banner: `Sipario e luci per ${name}! Preparatevi...`
    };
    saveState();

    setTimeout(() => {
      if (state.phase === 'INTRO') {
        state.phase = 'PICK_TEAM';
        state.banner = 'Scegliete il pacco della squadra dal telecomando.';
        saveState();
      }
    }, 2200);
  }

  function onPackClick(id) {
    const pack = state.packs.find(p => p.id === id);
    if (!pack || pack.opened) return;

    if (state.phase === 'PICK_TEAM') {
      state.myPackId = id;
      state.phase = 'OPEN_PACKS';
      state.banner = `Pacco #${id} assegnato alla squadra (resta segreto). Aprite gli altri pacchi!`;
      saveState();
      return;
    }

    if (state.phase === 'AWAITING_SWAP_PICK') {
      if (id === state.myPackId) return;
      state.myPackId = id;
      state.swapUsed = true;
      state.swapAnim = true;
      state.phase = 'OPEN_PACKS';
      state.banner = `Cambio completato! Il nuovo pacco della squadra è il #${id}.`;
      saveState();
      setTimeout(() => { state.swapAnim = false; render(); }, 1400);
      return;
    }

    if (state.phase === 'OPEN_PACKS') {
      if (id === state.myPackId) return;
      pack.opened = true;
      state.openedCount += 1;
      state.banner = `Pacco #${id} aperto: ${pack.value.toLocaleString('it-IT')} €!`;

      const closed = state.packs.filter(p => !p.opened);
      if (closed.length === 2) {
        saveState();
        setTimeout(startFinale, 900);
        return;
      }

      if (state.openedCount % 5 === 0) {
        const avg = closed.reduce((sum, p) => sum + p.value, 0) / closed.length;
        state.offer = Math.round((avg * 0.72) / 50) * 50;
        state.phase = 'OFFER';
        state.banner = `DRIIIN! Il Dottore offre ${state.offer.toLocaleString('it-IT')} €!`;
      }
      saveState();
    }
  }

  function startFinale() {
    state.phase = 'FINALE';
    state.banner = 'Ultimi 2 pacchi al centro del palco... suspense!';
    saveState();

    setTimeout(() => {
      const mine = state.packs.find(p => p.id === state.myPackId);
      if (mine) mine.opened = true;
      state.phase = 'ENDED';
      state.banner = mine ? `FINALE! Il vostro pacco #${mine.id} contiene ${mine.value.toLocaleString('it-IT')} €!` : 'Partita conclusa!';
      saveState();
    }, 2400);
  }

  function bindPhoneEvents() {
    document.getElementById('btnNewGame')?.addEventListener('click', startNewGame);
    document.getElementById('btnAccept')?.addEventListener('click', () => {
      state.phase = 'ENDED';
      state.banner = `AFFARE FATTO! Accettati ${state.offer.toLocaleString('it-IT')} €!`;
      saveState();
    });
    document.getElementById('btnReject')?.addEventListener('click', () => {
      state.phase = 'OPEN_PACKS';
      state.banner = 'Offerta rifiutata! Continuate ad aprire i pacchi.';
      saveState();
    });
    document.getElementById('btnSwap')?.addEventListener('click', () => {
      if (state.swapUsed) {
        state.banner = 'Cambio pacco già utilizzato.';
        saveState();
        return;
      }
      state.phase = 'AWAITING_SWAP_PICK';
      state.banner = 'Cambio accettato: scegliete un altro pacco chiuso dal telecomando.';
      saveState();
    });
  }

  function render() {
    // TV
    const tvStage = document.getElementById('tvStage');
    if (tvStage) {
      tvStage.classList.toggle('open', state.phase !== 'SETUP' && state.phase !== 'INTRO');
      document.getElementById('tvPlayer').textContent = state.playerName || '-';
      document.getElementById('tvCount').textContent = String(state.playerCount || 2);
      document.getElementById('tvPhase').textContent = state.phase;
      document.getElementById('tvBanner').textContent = state.banner;

      const outVals = new Set(state.packs.filter(p => p.opened).map(p => p.value));
      document.getElementById('prizeBoard').innerHTML = PRIZES.map(v =>
        `<div class="prize ${v <= 500 ? 'blue' : 'red'} ${outVals.has(v) ? 'out' : ''}">${v.toLocaleString('it-IT')} €</div>`
      ).join('');

      const remaining = state.packs.filter(p => !p.opened);
      const isFinalTwo = (state.phase === 'FINALE' || state.phase === 'ENDED') && remaining.length <= 1 && state.myPackId && state.offer === 0;
      document.getElementById('packStage').innerHTML = state.packs.map((p, idx) => {
        const angle = Math.PI + (idx / 19) * Math.PI;
        const x = Math.cos(angle) * 240;
        const y = Math.sin(angle) * 120;
        const cls = ['pack'];
        if (p.opened) cls.push('opened');
        if (state.swapAnim && p.id === state.myPackId) cls.push('swap-pulse');
        if (isFinalTwo && p.id === state.myPackId) cls.push('final-mine');
        if (isFinalTwo && !p.opened && p.id !== state.myPackId) cls.push('final-other');
        const txt = p.opened ? `#${p.id}<br>${p.value}€` : `#${p.id}`;
        return `<div class="${cls.join(' ')}" style="transform:translate(${x}px,${y}px)">${txt}</div>`;
      }).join('');
    }

    // Telefono
    const setupBox = document.getElementById('setupBox');
    const gameBox = document.getElementById('gameBox');
    if (setupBox && gameBox) {
      const started = state.phase !== 'SETUP';
      setupBox.classList.toggle('hidden', started);
      gameBox.classList.toggle('hidden', !started);

      document.getElementById('myPackStatus').textContent =
        state.myPackId ? `Pacco squadra: #${state.myPackId} (segreto)` : 'Nessun pacco scelto';
      document.getElementById('phoneHint').textContent =
        state.phase === 'AWAITING_SWAP_PICK' ? 'CAMBIO ATTIVO: scegli un altro pacco chiuso.' : state.banner;

      const docPanel = document.getElementById('doctorPanel');
      docPanel.classList.toggle('hidden', state.phase !== 'OFFER');
      document.getElementById('doctorOfferText').textContent = `Offerta del Dottore: ${state.offer.toLocaleString('it-IT')} €`;

      document.getElementById('phonePacks').innerHTML = state.packs.map(p => {
        const disabled = p.opened ||
          (state.phase === 'OPEN_PACKS' && p.id === state.myPackId) ||
          (state.phase === 'AWAITING_SWAP_PICK' && p.id === state.myPackId) ||
          !['PICK_TEAM', 'OPEN_PACKS', 'AWAITING_SWAP_PICK'].includes(state.phase);
        const tag = p.id === state.myPackId ? ' (TUO)' : '';
        return `<button type="button" ${disabled ? 'disabled' : ''} data-pack="${p.id}">#${p.id}${tag}</button>`;
      }).join('');

      document.querySelectorAll('#phonePacks button').forEach(btn => {
        btn.addEventListener('click', () => onPackClick(Number(btn.dataset.pack)));
      });
    }
  }

  channel?.addEventListener('message', (e) => { state = e.data; render(); });
  window.addEventListener('storage', (e) => {
    if (e.key === STORAGE_KEY && e.newValue) { state = JSON.parse(e.newValue); render(); }
  });

  bindPhoneEvents();
  render();
})();

