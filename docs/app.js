(() => {
  'use strict';

  // --- Shared color contrast helpers (WCAG 2.2 relative luminance against #000000) ---
  function normalizeHex(raw) {
    const m = /^#?([0-9a-fA-F]{6})$/.exec((raw || '').trim());
    return m ? `#${m[1].toUpperCase()}` : null;
  }

  function hexToRgb(hex) {
    const clean = hex.replace('#', '');
    return {
      r: parseInt(clean.slice(0, 2), 16),
      g: parseInt(clean.slice(2, 4), 16),
      b: parseInt(clean.slice(4, 6), 16)
    };
  }

  function rgbToHsl(r, g, b) {
    const rn = r / 255;
    const gn = g / 255;
    const bn = b / 255;
    const max = Math.max(rn, gn, bn);
    const min = Math.min(rn, gn, bn);
    let h = 0;
    let s = 0;
    const l = (max + min) / 2;
    if (max !== min) {
      const d = max - min;
      s = l > 0.5 ? d / (2 - max - min) : d / (max + min);
      switch (max) {
        case rn: h = (gn - bn) / d + (gn < bn ? 6 : 0); break;
        case gn: h = (bn - rn) / d + 2; break;
        default: h = (rn - gn) / d + 4; break;
      }
      h /= 6;
    }
    return {
      h: Math.round(h * 360),
      s: Math.round(s * 100),
      l: Math.round(l * 100)
    };
  }

  function oledContrastRatio(hex) {
    const { r, g, b } = hexToRgb(hex);
    const lin = (c) => {
      const s = c / 255;
      return s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
    };
    const lum = 0.2126 * lin(r) + 0.7152 * lin(g) + 0.0722 * lin(b);
    return (lum + 0.05) / 0.05;
  }

  // --- 1. Copy SHA-256 checksum (or verification command in Phase 1) ---
  const copyShaBtn = document.getElementById('copyShaBtn');
  const shaEl = document.getElementById('apkSha256');
  if (copyShaBtn && shaEl) {
    copyShaBtn.addEventListener('click', async () => {
      const rawText = shaEl.textContent.trim();
      const isHash = /^[0-9a-f]{64}$/i.test(rawText);
      const payload = isHash ? rawText : (copyShaBtn.dataset.copyFallback || rawText);
      const orig = copyShaBtn.textContent;
      try {
        await navigator.clipboard.writeText(payload);
        copyShaBtn.textContent = 'Скопировано';
        setTimeout(() => (copyShaBtn.textContent = orig), 1800);
      } catch (_) {
        copyShaBtn.textContent = 'Выдели и скопируй';
      }
    });
  }

  // --- 2. Interactive Real Waydroid Screenshot Stage ---
  const stageImg = document.getElementById('stageImage');
  const stageTitle = document.getElementById('stageTitle');
  const stageDesc = document.getElementById('stageDesc');
  const stageTabs = Array.from(document.querySelectorAll('.stage-tab'));

  function activateStageTab(tab) {
    stageTabs.forEach((btn) => {
      const active = btn === tab;
      btn.classList.toggle('is-active', active);
      btn.setAttribute('aria-selected', String(active));
    });
    if (stageImg) {
      stageImg.src = tab.dataset.src || '';
      stageImg.alt = tab.dataset.title || 'Black Launcher v6.0.0 скриншот';
    }
    if (stageTitle) stageTitle.textContent = tab.dataset.title || '';
    if (stageDesc) stageDesc.textContent = tab.dataset.desc || '';
  }

  stageTabs.forEach((tab, idx) => {
    tab.addEventListener('click', () => activateStageTab(tab));
    tab.addEventListener('keydown', (e) => {
      if (e.key === 'ArrowRight') {
        e.preventDefault();
        const next = stageTabs[(idx + 1) % stageTabs.length];
        next.focus();
        activateStageTab(next);
      } else if (e.key === 'ArrowLeft') {
        e.preventDefault();
        const prev = stageTabs[(idx - 1 + stageTabs.length) % stageTabs.length];
        prev.focus();
        activateStageTab(prev);
      }
    });
  });

  // --- 3. Interactive Live Phone Atelier v6.0.0 ---
  const atelierPhone = document.getElementById('atelierPhone');
  const atelierHint = document.getElementById('atelierHint');
  const surfaceSpecText = document.getElementById('surfaceSpecText');
  const ambientSpecText = document.getElementById('ambientSpecText');
  const accentContrastBadge = document.getElementById('accentContrastBadge');
  const toggleMonarchLock = document.getElementById('toggleMonarchLock');
  const toggleDevHud = document.getElementById('toggleDevHud');
  const devHudPill = document.getElementById('devHudPill');

  const SURFACE_DESCRIPTIONS = {
    oled: 'Pure OLED · 0 буфера обоев',
    smoked: 'Smoked Glass · обои + Specular Top Rim',
    liquid: 'Liquid Frosted · GPU RenderEffect + Specular Rim'
  };

  const AMBIENT_DESCRIPTIONS = {
    none: 'Чистый OLED (#000000) · 0% idle CPU',
    stardust: 'Звёздная пыль · параллакс при свайпе',
    dots: 'Швейцарская сетка точек · 0 Bitmap',
    monarch: 'Контуры Monarch · процедурный Canvas'
  };

  let monarchLocked = true;

  function setAtelierHint(msg) {
    if (atelierHint) atelierHint.textContent = msg;
  }

  // 3a. Surface switcher
  const surfaceBtns = Array.from(document.querySelectorAll('[data-surface]'));
  surfaceBtns.forEach((btn) => {
    btn.addEventListener('click', () => {
      const surface = btn.dataset.surface || 'oled';
      surfaceBtns.forEach((b) => {
        const active = b === btn;
        b.classList.toggle('is-active', active);
        b.setAttribute('aria-pressed', String(active));
      });
      if (atelierPhone) {
        atelierPhone.classList.remove('surface-oled', 'surface-smoked', 'surface-liquid');
        atelierPhone.classList.add(`surface-${surface}`);
      }
      if (surfaceSpecText) {
        surfaceSpecText.textContent = SURFACE_DESCRIPTIONS[surface] || surface;
      }
      setAtelierHint(`Поверхность переключена: ${SURFACE_DESCRIPTIONS[surface]}.`);
    });
  });

  // 3b. Ambient OLED Canvas switcher + Monarch 20dp lock + Live FPS/RAM HUD
  const ambientBtns = Array.from(document.querySelectorAll('[data-ambient]'));
  ambientBtns.forEach((btn) => {
    btn.addEventListener('click', () => {
      const style = btn.dataset.ambient || 'none';
      ambientBtns.forEach((b) => {
        const active = b === btn;
        b.classList.toggle('is-active', active);
        b.setAttribute('aria-pressed', String(active));
      });
      if (atelierPhone) {
        atelierPhone.classList.remove('ambient-none', 'ambient-stardust', 'ambient-dots', 'ambient-monarch');
        atelierPhone.classList.add(`ambient-${style}`);
      }
      if (ambientSpecText) {
        ambientSpecText.textContent = AMBIENT_DESCRIPTIONS[style] || style;
      }
      setAtelierHint(`AmbientOledCanvasView: ${AMBIENT_DESCRIPTIONS[style]} (перерисовка только на onPageScrolled).`);
    });
  });

  const bentoSpanBadge = document.getElementById('bentoSpanBadge');
  let currentAppSpan = '2x2';

  function updateBentoMetaBadge() {
    if (!bentoSpanBadge) return;
    const label = currentAppSpan.replace('x', '×');
    bentoSpanBadge.textContent = monarchLocked ? `${label} · 20dp` : `${label} · Auto`;
  }

  if (toggleMonarchLock && atelierPhone) {
    toggleMonarchLock.addEventListener('click', () => {
      monarchLocked = !monarchLocked;
      atelierPhone.classList.toggle('monarch-locked', monarchLocked);
      toggleMonarchLock.classList.toggle('is-active', monarchLocked);
      toggleMonarchLock.setAttribute('aria-pressed', String(monarchLocked));
      toggleMonarchLock.textContent = monarchLocked ? 'Monarch 20dp углы: Вкл' : 'Monarch 20dp углы: Выкл';
      updateBentoMetaBadge();
      setAtelierHint(
        monarchLocked
          ? 'Monarch G2 20dp Corner Lock включён: все крупные карточки 2×1 и 2×2 держат единый радиус 20dp без растяжения углов.'
          : 'Monarch Corner Lock выключен: углы карточек масштабируются пропорционально размеру.'
      );
    });
  }

  if (toggleDevHud && devHudPill) {
    toggleDevHud.addEventListener('click', () => {
      const enabled = devHudPill.hidden;
      devHudPill.hidden = !enabled;
      toggleDevHud.classList.toggle('is-active', enabled);
      toggleDevHud.setAttribute('aria-pressed', String(enabled));
      toggleDevHud.textContent = enabled ? 'Live FPS/RAM HUD: Вкл' : 'Live FPS/RAM HUD: Выкл';
      setAtelierHint(
        enabled
          ? 'DevFpsHudView активен: 60 FPS · 6.0 МБ (Choreographer автоматически отключается в onPause и при скрытии).'
          : 'DevFpsHudView скрыт: 0 фоновых вызовов Choreographer.FrameCallback.'
      );
    });
  }

  // 3c. Accent palette switcher
  const swatchBtns = Array.from(document.querySelectorAll('[data-accent]'));
  swatchBtns.forEach((btn) => {
    btn.addEventListener('click', () => {
      const hex = btn.dataset.accent || '#38BDF8';
      const name = btn.dataset.accentName || 'Accent';
      const isAdaptive = btn.dataset.adaptive === 'true';
      swatchBtns.forEach((b) => {
        const active = b === btn;
        b.classList.toggle('is-active', active);
        b.setAttribute('aria-pressed', String(active));
      });
      if (atelierPhone) {
        atelierPhone.style.setProperty('--atelier-accent', hex);
        atelierPhone.classList.toggle('is-adaptive-bg', isAdaptive);
      }
      const ratio = oledContrastRatio(hex).toFixed(1);
      if (accentContrastBadge) {
        accentContrastBadge.textContent = isAdaptive
          ? `${hex} · WallpaperColors OLED ${ratio}:1`
          : `${hex} · контраст ${ratio}:1 на OLED`;
      }
      setAtelierHint(
        isAdaptive
          ? `Adaptive Wallpaper Accent (${hex}): цвет извлечён из системных обоев с OLED-контрастом ${ratio}:1.`
          : `Акцент обновлён на ${name} (${hex}, контраст ${ratio}:1 на чистом OLED).`
      );
    });
  });

  // 3d. Mode switcher (Grid / Focus / Drawer) with parallax shift
  const modeBtns = Array.from(document.querySelectorAll('[data-mode]'));
  const modeViews = Array.from(document.querySelectorAll('[data-mode-view]'));
  const MODE_HINTS = {
    grid: 'Bento-сетка v6: переключайте размер 1×1 / 2×1 / 2×2 или запускайте приложения в 1 тап прямо из папки «Работа» 2×2.',
    focus: 'Фокус v6: переключайте расписание («Авто · Работа · Вечер · Все») и позицию строки поиска (Снизу / Сверху).',
    drawer: 'Drawer v6: нажмите «✦ Спросить ИИ» или поисковик без разрешения INTERNET, введите #00E5FF или потяните волну букв.'
  };
  const MODE_PARALLAX = {
    grid: '0px',
    focus: '-7px',
    drawer: '-14px'
  };

  function switchAtelierMode(mode) {
    modeBtns.forEach((b) => {
      const active = b.dataset.mode === mode;
      b.classList.toggle('is-active', active);
      b.setAttribute('aria-selected', String(active));
    });
    modeViews.forEach((v) => {
      v.classList.toggle('is-active', v.dataset.modeView === mode);
    });
    if (atelierPhone) {
      atelierPhone.style.setProperty('--parallax-x', MODE_PARALLAX[mode] || '0px');
    }
    setAtelierHint(MODE_HINTS[mode] || '');
  }

  modeBtns.forEach((btn) => {
    btn.addEventListener('click', () => switchAtelierMode(btn.dataset.mode || 'grid'));
  });

  // 3e. Grid Mode v6: 2D Resizable Bento Cards + Live 2x2 Interactive Folder + Cover Folders
  const bentoAppCard = document.getElementById('bentoAppCard');
  const bentoFolderCard = document.getElementById('bentoFolderCard');
  const bentoPresetBtns = Array.from(document.querySelectorAll('[data-bento-preset]'));
  const cycleAppSpanBtn = document.getElementById('cycleAppSpanBtn');
  const bentoAppLaunch = document.getElementById('bentoAppLaunch');
  const gridMockToast = document.getElementById('gridMockToast');

  let currentFolderSpan = '2x2';

  function applySpanClass(el, span) {
    if (!el) return;
    el.classList.remove('span-1x1', 'span-2x1', 'span-2x2');
    el.classList.add(`span-${span}`);
    el.dataset.span = span;
  }

  function updateFolderTitle(span) {
    const titleEl = bentoFolderCard?.querySelector('.bento-folder-title');
    if (!titleEl) return;
    titleEl.textContent = span === '1x1' ? 'Работа' : `Работа · ${span.replace('x', '×')}`;
  }

  function setBentoPreset(span) {
    currentAppSpan = span;
    currentFolderSpan = span;
    applySpanClass(bentoAppCard, span);
    applySpanClass(bentoFolderCard, span);
    updateBentoMetaBadge();
    updateFolderTitle(span);
    bentoPresetBtns.forEach((btn) => {
      const active = btn.dataset.bentoPreset === span;
      btn.classList.toggle('is-active', active);
      btn.setAttribute('aria-pressed', String(active));
    });
    const human = span.replace('x', '×');
    const msg =
      span === '2x2'
        ? '2×2 Bento: Telegram показывает ярлыки действий, а папка «Работа» запускает все 4 приложения в 1 тап!'
        : span === '2x1'
        ? '2×1 Bento: компактные горизонтальные карточки с живым превью уведомлений и мини-рядом папки.'
        : '1×1 Классика: стандартная плотная сетка иконок и папок.';
    if (gridMockToast) gridMockToast.textContent = msg;
    setAtelierHint(`GridCollisionHelper (${human}): ${msg}`);
  }

  bentoPresetBtns.forEach((btn) => {
    btn.addEventListener('click', () => setBentoPreset(btn.dataset.bentoPreset || '2x2'));
  });

  if (cycleAppSpanBtn) {
    const order = ['2x2', '1x1', '2x1'];
    cycleAppSpanBtn.addEventListener('click', (e) => {
      e.stopPropagation();
      const next = order[(order.indexOf(currentAppSpan) + 1) % order.length];
      currentAppSpan = next;
      applySpanClass(bentoAppCard, next);
      updateBentoMetaBadge();
      bentoPresetBtns.forEach((btn) => {
        const active = btn.dataset.bentoPreset === next && currentFolderSpan === next;
        btn.classList.toggle('is-active', active);
        btn.setAttribute('aria-pressed', String(active));
      });
      const msg = `4-Way Resize: карточка Telegram изменена до ${next.replace('x', '×')} без пересечений сетки.`;
      if (gridMockToast) gridMockToast.textContent = msg;
      setAtelierHint(msg);
    });
  }

  if (bentoAppLaunch) {
    const triggerApp = () => {
      const msg = `Запуск Telegram (${currentAppSpan.replace('x', '×')} Bento · 75% кэша иконок остаётся горячим в RAM)`;
      if (gridMockToast) gridMockToast.textContent = msg;
      setAtelierHint(msg);
    };
    bentoAppLaunch.addEventListener('click', triggerApp);
    bentoAppLaunch.addEventListener('keydown', (e) => {
      if (e.key === 'Enter' || e.key === ' ') {
        e.preventDefault();
        triggerApp();
      }
    });
  }

  document.querySelectorAll('[data-shortcut]').forEach((chip) => {
    chip.addEventListener('click', (e) => {
      e.stopPropagation();
      const sc = chip.dataset.shortcut || 'Ярлык';
      const msg = `LauncherApps Shortcut из Bento 2×2: «${sc}»`;
      if (gridMockToast) gridMockToast.textContent = msg;
      setAtelierHint(msg);
    });
  });

  const COVER_FOLDERS = {
    work: {
      title: 'Папка «Работа» (все 6 приложений)',
      apps: ['Заметки', 'Почта', 'GitHub', 'Терминал', 'Календарь', 'Документы']
    },
    media: {
      title: 'Папка «Медиа» (Cover)',
      apps: ['Музыка', 'Подкасты', 'Галерея', 'Видео']
    }
  };
  const coverSheet = document.getElementById('coverSheet');
  const coverSheetTitle = document.getElementById('coverSheetTitle');
  const coverSheetApps = document.getElementById('coverSheetApps');
  const coverSheetClose = document.getElementById('coverSheetClose');

  function openCoverFolder(folderId) {
    const folder = COVER_FOLDERS[folderId];
    if (!folder || !coverSheet || !coverSheetTitle || !coverSheetApps) return;
    coverSheetTitle.textContent = folder.title;
    coverSheetApps.innerHTML = '';
    folder.apps.forEach((appName) => {
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'cover-sub-btn';
      btn.innerHTML = `<strong>${appName.slice(0, 2).toUpperCase()}</strong><span>${appName}</span>`;
      btn.addEventListener('click', () => {
        coverSheet.hidden = true;
        const msg = `Запуск «${appName}» из раскрытой папки`;
        if (gridMockToast) gridMockToast.textContent = msg;
        setAtelierHint(msg);
      });
      coverSheetApps.appendChild(btn);
    });
    coverSheet.hidden = false;
    const msg = `Открыта полная шторка: ${folder.title}.`;
    if (gridMockToast) gridMockToast.textContent = msg;
    setAtelierHint(msg);
  }

  document.querySelectorAll('[data-quad-app]').forEach((btn) => {
    btn.addEventListener('click', (e) => {
      e.stopPropagation();
      if (currentFolderSpan === '1x1') {
        openCoverFolder('work');
        return;
      }
      const appName = btn.dataset.quadApp || 'Приложение';
      const msg = `1-тап запуск «${appName}» прямо из живой папки «Работа» (${currentFolderSpan.replace('x', '×')}) без диалога!`;
      if (gridMockToast) gridMockToast.textContent = msg;
      setAtelierHint(msg);
    });
  });

  document.querySelectorAll('[data-cover-primary]').forEach((tile) => {
    let downY = null;
    tile.addEventListener('pointerdown', (e) => { downY = e.clientY; });
    tile.addEventListener('pointerup', (e) => {
      if (downY !== null && downY - e.clientY > 24) {
        openCoverFolder(tile.dataset.coverId);
        downY = null;
        return;
      }
      downY = null;
    });
    tile.addEventListener('click', () => {
      const primary = tile.dataset.coverPrimary;
      const msg = `Cover-папка «Медиа»: одиночный тап мгновенно запустил «${primary}»`;
      if (gridMockToast) gridMockToast.textContent = msg;
      setAtelierHint(msg);
    });
  });

  document.querySelectorAll('[data-open-folder]').forEach((btn) => {
    btn.addEventListener('click', (e) => {
      e.stopPropagation();
      openCoverFolder(btn.dataset.openFolder);
    });
  });

  if (coverSheetClose && coverSheet) {
    coverSheetClose.addEventListener('click', () => {
      coverSheet.hidden = true;
    });
  }

  document.querySelectorAll('[data-simple-app]').forEach((btn) => {
    btn.addEventListener('click', () => {
      const app = btn.dataset.simpleApp;
      const msg = `Запуск «${app}» (O(1) запись SQLite incrementLaunchCount)`;
      if (gridMockToast) gridMockToast.textContent = msg;
      setAtelierHint(msg);
    });
  });

  // 3f. Focus Mode v6: Scheduled Focus Profiles + QSB Top/Bottom/Hidden + 4-Card Widget Stack
  const FOCUS_FAVORITES = [
    {
      name: 'Telegram',
      glyph: 'TG',
      badge: '2',
      bucket: 'work',
      notif: 'Алексей: Миграция SQLite v4 → v5 прошла чисто'
    },
    {
      name: 'Почта',
      glyph: 'ML',
      badge: '1',
      bucket: 'work',
      notif: 'GitHub CI: Privacy & APK Size Gate PASS'
    },
    {
      name: 'Терминал',
      glyph: '>_',
      badge: '',
      bucket: 'work',
      notif: '#работа · SSH и локальные скрипты'
    },
    {
      name: 'Плеер',
      glyph: '♫',
      badge: '',
      bucket: 'evening',
      notif: 'Сейчас играет · Synth OLED Mix'
    },
    {
      name: 'Подкасты',
      glyph: '◎',
      badge: '1',
      bucket: 'evening',
      notif: 'Новый выпуск · Инженерия Android Views'
    },
    {
      name: 'Книги',
      glyph: '▤',
      badge: '',
      bucket: 'evening',
      notif: '#вечер · Страница 148 из 310'
    }
  ];

  const SCHEDULE_META = {
    auto: {
      subtitle: 'Пятница · Авто: Работа (09–18)',
      toast: 'Авто-расписание (будни 09:00–18:00): активен профиль «Работа».'
    },
    work: {
      subtitle: 'Профиль Фокуса: Работа и учёба',
      toast: 'Профиль «Работа»: скрыты развлекательные приложения, оставлены рабочие инструменты.'
    },
    evening: {
      subtitle: 'Профиль Фокуса: Вечер и отдых',
      toast: 'Профиль «Вечер» (поддержка ночных окон 22:00–07:00): музыка, подкасты и чтение.'
    },
    all: {
      subtitle: 'Профиль Фокуса: Все избранные',
      toast: 'Показан объединённый список избранных приложений.'
    }
  };

  const focusFavList = document.getElementById('focusFavList');
  const focusScheduleSubtitle = document.getElementById('focusScheduleSubtitle');
  const focusMockToast = document.getElementById('focusMockToast');
  const schedChips = Array.from(document.querySelectorAll('[data-schedule]'));

  function renderFocusFavorites(mode) {
    if (!focusFavList) return;
    const effective = mode === 'auto' ? 'work' : mode;
    const visible =
      effective === 'all'
        ? FOCUS_FAVORITES.slice(0, 4)
        : FOCUS_FAVORITES.filter((item) => item.bucket === effective);

    focusFavList.innerHTML = '';
    visible.forEach((item) => {
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'fav-pill';
      const badgeHtml = item.badge ? `<span class="fav-badge">${item.badge}</span>` : '';
      btn.innerHTML = `
        <span class="fav-icon">${item.glyph}</span>
        <span class="fav-body">
          <span class="fav-top">
            <span class="fav-name">${item.name}</span>
            ${badgeHtml}
          </span>
          <span class="fav-inline-notif">${item.notif}</span>
        </span>
      `;
      btn.addEventListener('click', () => {
        btn.classList.add('is-springing');
        setTimeout(() => btn.classList.remove('is-springing'), 140);
        const msg = `${item.name} · «${item.notif}»`;
        if (focusMockToast) focusMockToast.textContent = msg;
        setAtelierHint(msg);
      });
      focusFavList.appendChild(btn);
    });

    const meta = SCHEDULE_META[mode] || SCHEDULE_META.auto;
    if (focusScheduleSubtitle) focusScheduleSubtitle.textContent = meta.subtitle;
    if (focusMockToast) focusMockToast.textContent = meta.toast;
  }

  schedChips.forEach((chip) => {
    chip.addEventListener('click', () => {
      const mode = chip.dataset.schedule || 'auto';
      schedChips.forEach((c) => {
        const active = c === chip;
        c.classList.toggle('is-active', active);
        c.setAttribute('aria-pressed', String(active));
      });
      renderFocusFavorites(mode);
      setAtelierHint(`FocusScheduleResolver: ${SCHEDULE_META[mode]?.toast || mode}`);
    });
  });

  renderFocusFavorites('auto');

  // Focus QSB Position Toggle (Bottom / Top / Hidden)
  const qsbPosToggle = document.getElementById('qsbPosToggle');
  const focusQsbTop = document.getElementById('focusQsbTop');
  const focusQsbBottom = document.getElementById('focusQsbBottom');
  const QSB_MODES = [
    { key: 'bottom', label: 'Поиск: Снизу', hint: 'Строка поиска внизу (под большой палец для управления одной рукой).' },
    { key: 'top', label: 'Поиск: Сверху', hint: 'Строка поиска закреплена под часами Фокус-экрана.' },
    { key: 'hidden', label: 'Поиск: Скрыт', hint: 'Строка поиска скрыта для максимального минимализма OLED.' }
  ];
  let qsbModeIdx = 0;

  if (qsbPosToggle && focusQsbTop && focusQsbBottom) {
    qsbPosToggle.addEventListener('click', () => {
      qsbModeIdx = (qsbModeIdx + 1) % QSB_MODES.length;
      const m = QSB_MODES[qsbModeIdx];
      qsbPosToggle.textContent = m.label;
      focusQsbBottom.hidden = m.key !== 'bottom';
      focusQsbTop.hidden = m.key !== 'top';
      if (focusMockToast) focusMockToast.textContent = m.hint;
      setAtelierHint(m.hint);
    });

    [focusQsbBottom, focusQsbTop].forEach((bar) => {
      bar.addEventListener('click', () => {
        switchAtelierMode('drawer');
        const omni = document.getElementById('atelierOmnibox');
        if (omni) omni.focus();
      });
    });
  }

  // Focus Widget Stack (Swipeable + Buttons + Dots)
  const fwsCards = Array.from(document.querySelectorAll('.fws-card'));
  const fwsDots = Array.from(document.querySelectorAll('.fws-dot'));
  const fwsLabel = document.getElementById('fwsLabel');
  const fwsPrev = document.getElementById('fwsPrev');
  const fwsNext = document.getElementById('fwsNext');
  const fwsShell = document.getElementById('fwsShell');
  let fwsIndex = 0;

  function showFwsCard(idx) {
    fwsIndex = (idx + fwsCards.length) % fwsCards.length;
    fwsCards.forEach((card, i) => card.classList.toggle('is-active', i === fwsIndex));
    fwsDots.forEach((dot, i) => {
      const active = i === fwsIndex;
      dot.classList.toggle('is-active', active);
      dot.setAttribute('aria-selected', String(active));
    });
    const activeName = fwsCards[fwsIndex]?.dataset.cardName || 'Stack';
    if (fwsLabel) fwsLabel.textContent = `Widget Stack · ${activeName}`;
  }

  if (fwsPrev) fwsPrev.addEventListener('click', () => showFwsCard(fwsIndex - 1));
  if (fwsNext) fwsNext.addEventListener('click', () => showFwsCard(fwsIndex + 1));
  fwsDots.forEach((dot) => {
    dot.addEventListener('click', () => showFwsCard(parseInt(dot.dataset.dot || '0', 10)));
  });

  if (fwsShell) {
    let startX = null;
    fwsShell.addEventListener('pointerdown', (e) => {
      if (e.target.closest('button')) return;
      startX = e.clientX;
    });
    fwsShell.addEventListener('pointerup', (e) => {
      if (startX === null) return;
      const dx = e.clientX - startX;
      startX = null;
      if (Math.abs(dx) > 36) {
        showFwsCard(dx < 0 ? fwsIndex + 1 : fwsIndex - 1);
      }
    });
  }

  // Mock Pomodoro inside Focus Widget Stack
  const mockPomoTime = document.getElementById('mockPomoTime');
  const mockPomoState = document.getElementById('mockPomoState');
  const mockPomoBtn = document.getElementById('mockPomoBtn');
  let mockPomoSec = 25 * 60;
  let mockPomoTimer = null;

  if (mockPomoBtn && mockPomoTime && mockPomoState) {
    mockPomoBtn.addEventListener('click', () => {
      if (mockPomoTimer) {
        clearInterval(mockPomoTimer);
        mockPomoTimer = null;
        mockPomoBtn.textContent = 'Старт';
        mockPomoState.textContent = 'На паузе';
        return;
      }
      mockPomoBtn.textContent = 'Пауза';
      mockPomoState.textContent = 'Фокус-сессия активна';
      mockPomoTimer = setInterval(() => {
        if (mockPomoSec > 0) mockPomoSec--;
        const mm = String(Math.floor(mockPomoSec / 60)).padStart(2, '0');
        const ss = String(mockPomoSec % 60).padStart(2, '0');
        mockPomoTime.textContent = `${mm}:${ss}`;
      }, 1000);
    });
  }

  const mockAddNoteShortcut = document.getElementById('mockAddNoteShortcut');
  if (mockAddNoteShortcut) {
    mockAddNoteShortcut.addEventListener('click', () => {
      switchAtelierMode('drawer');
      const omni = document.getElementById('atelierOmnibox');
      if (omni) {
        omni.value = '+ проверить Bento-папку 2×2';
        omni.dispatchEvent(new Event('input'));
        omni.focus();
      }
    });
  }

  // 3g. Drawer Mode v6: Zero-Internet AI Handoff + #App Tags + Power Omnibox + Wave Alphabet Rail
  const MOCK_APPS = [
    { name: 'Аудиоплеер', letter: 'А', tags: ['медиа'] },
    { name: 'Браузер', letter: 'Б', tags: ['связь', 'инструменты'] },
    { name: 'Видео', letter: 'В', tags: ['медиа'] },
    { name: 'Галерея', letter: 'Г', tags: ['медиа'] },
    { name: 'Диктофон', letter: 'Д', tags: ['работа', 'инструменты'] },
    { name: 'Заметки', letter: 'З', tags: ['работа'] },
    { name: 'Календарь', letter: 'К', tags: ['работа'] },
    { name: 'Калькулятор', letter: 'К', tags: ['инструменты'] },
    { name: 'Мессенджер TG', letter: 'М', tags: ['связь'] },
    { name: 'Настройки', letter: 'Н', tags: ['инструменты'] },
    { name: 'Почта', letter: 'П', tags: ['работа', 'связь'] },
    { name: 'Студия ИИ', letter: 'С', tags: ['инструменты', 'работа'] },
    { name: 'Терминал', letter: 'Т', tags: ['работа', 'инструменты'] },
    { name: 'Файлы', letter: 'Ф', tags: ['инструменты'] }
  ];
  const WAVE_LETTERS = ['А', 'Б', 'В', 'Г', 'Д', 'З', 'К', 'М', 'Н', 'П', 'С', 'Т', 'Ф'];

  const SEARCH_PROVIDERS = [
    { name: 'DuckDuckGo', url: 'https://duckduckgo.com/?q=' },
    { name: 'Google', url: 'https://www.google.com/search?q=' },
    { name: 'Brave', url: 'https://search.brave.com/search?q=' },
    { name: 'Yandex', url: 'https://ya.ru/search/?text=' }
  ];
  const AI_TARGETS = ['ChatGPT', 'Claude', 'Gemini', 'DeepSeek', 'Perplexity'];

  const atelierOmnibox = document.getElementById('atelierOmnibox');
  const drawerAppList = document.getElementById('drawerAppList');
  const omniResultCard = document.getElementById('omniResultCard');
  const mockScratchpadList = document.getElementById('mockScratchpadList');
  const waveRail = document.getElementById('waveRail');
  const waveLens = document.getElementById('waveLens');
  const handoffAiBtn = document.getElementById('handoffAiBtn');
  const handoffWebBtn = document.getElementById('handoffWebBtn');
  const tagChips = Array.from(document.querySelectorAll('.dtag-chip'));

  let activeDrawerTag = 'all';
  let activeWaveLetter = null;
  let providerIdx = 0;
  let aiTargetIdx = 0;

  function appendMockScratchpad(noteText) {
    if (!mockScratchpadList || !noteText) return;
    const li = document.createElement('li');
    li.textContent = noteText;
    mockScratchpadList.prepend(li);
    setAtelierHint(`Заметка «${noteText}» добавлена в Focus Widget Stack → Быстрый блокнот.`);
  }

  function showHandoffSimulation(kind) {
    if (!omniResultCard) return;
    const query = (atelierOmnibox?.value || '').trim() || 'План релиза Android без доступа к сети';
    if (atelierOmnibox && !atelierOmnibox.value.trim()) {
      atelierOmnibox.value = query;
    }
    omniResultCard.innerHTML = '';

    if (kind === 'ai') {
      const target = AI_TARGETS[aiTargetIdx];
      aiTargetIdx = (aiTargetIdx + 1) % AI_TARGETS.length;
      const title = document.createElement('div');
      title.innerHTML = `<strong>✦ ИИ-мост → ${target} (0 разрешений INTERNET)</strong>`;
      const sub1 = document.createElement('div');
      sub1.className = 'fws-sub';
      sub1.textContent = `Запрос: «${query}»`;
      const sub2 = document.createElement('div');
      sub2.className = 'fws-sub';
      sub2.innerHTML = 'Передача через системный <code>Intent.ACTION_SEND</code> (или буфер + <code>ACTION_VIEW</code>) · clearSearchOnLaunch.';
      omniResultCard.appendChild(title);
      omniResultCard.appendChild(sub1);
      omniResultCard.appendChild(sub2);
      omniResultCard.hidden = false;
      setAtelierHint(`SearchHandoffHelper: запрос передан в ${target} через системный Intent без единого сетевого сокета в лаунчере.`);
    } else {
      const prov = SEARCH_PROVIDERS[providerIdx];
      providerIdx = (providerIdx + 1) % SEARCH_PROVIDERS.length;
      if (handoffWebBtn) handoffWebBtn.textContent = `${SEARCH_PROVIDERS[providerIdx].name} ▾`;
      const title = document.createElement('div');
      title.innerHTML = `<strong>Браузерный поиск → ${prov.name} (ACTION_VIEW)</strong>`;
      const sub = document.createElement('div');
      sub.className = 'fws-sub';
      sub.textContent = `${prov.url}${encodeURIComponent(query).slice(0, 34)}…`;
      omniResultCard.appendChild(title);
      omniResultCard.appendChild(sub);
      omniResultCard.hidden = false;
      setAtelierHint(`SearchHandoffHelper: открыт системный браузер (${prov.name}). Следующий провайдер: ${SEARCH_PROVIDERS[providerIdx].name}.`);
    }
  }

  if (handoffAiBtn) {
    handoffAiBtn.addEventListener('click', () => showHandoffSimulation('ai'));
  }
  if (handoffWebBtn) {
    handoffWebBtn.addEventListener('click', () => showHandoffSimulation('web'));
  }

  function evaluatePowerOmnibox(rawQuery) {
    const q = (rawQuery || '').trim();
    if (!omniResultCard) return null;
    omniResultCard.hidden = true;
    omniResultCard.innerHTML = '';
    if (!q) return null;

    // 1. Hex Color Inspector (#RRGGBB)
    const hexMatch = /^#([0-9a-fA-F]{6})$/.exec(q);
    if (hexMatch) {
      const hex = `#${hexMatch[1].toUpperCase()}`;
      const rgb = hexToRgb(hex);
      const hsl = rgbToHsl(rgb.r, rgb.g, rgb.b);
      const ratio = oledContrastRatio(hex).toFixed(2);
      omniResultCard.innerHTML = `
        <div class="omni-color-row">
          <div class="omni-color-swatch" style="background:${hex}"></div>
          <div>
            <div><strong>Hex Inspector · ${hex}</strong></div>
            <div class="fws-sub">RGB(${rgb.r}, ${rgb.g}, ${rgb.b}) · HSL(${hsl.h}°, ${hsl.s}%, ${hsl.l}%)</div>
            <div class="fws-sub">Контраст на OLED #000: <strong>${ratio}:1</strong></div>
          </div>
        </div>
      `;
      omniResultCard.hidden = false;
      setAtelierHint(`Power Omnibox Hex Inspector: ${hex} (контраст ${ratio}:1 на OLED).`);
      return 'tool';
    }

    // 2. Base Converter (0xff / hex 255 / bin 42 / 0b101010)
    const hexPref = /^0x([0-9a-fA-F]{1,8})$/i.exec(q);
    const binPref = /^0b([01]{1,24})$/i.exec(q);
    const hexCmd = /^hex\s+(\d{1,9})$/i.exec(q);
    const binCmd = /^bin\s+(\d{1,9})$/i.exec(q);
    let baseNum = null;
    if (hexPref) baseNum = parseInt(hexPref[1], 16);
    else if (binPref) baseNum = parseInt(binPref[1], 2);
    else if (hexCmd) baseNum = parseInt(hexCmd[1], 10);
    else if (binCmd) baseNum = parseInt(binCmd[1], 10);

    if (baseNum !== null && Number.isFinite(baseNum)) {
      const hexStr = `0x${baseNum.toString(16).toUpperCase()}`;
      const binStr = `0b${baseNum.toString(2)}`;
      omniResultCard.innerHTML = `
        <div><strong>Конвертер систем счисления</strong></div>
        <div class="fws-sub">DEC: <code>${baseNum}</code> · HEX: <code>${hexStr}</code> · BIN: <code>${binStr}</code></div>
      `;
      omniResultCard.hidden = false;
      setAtelierHint(`Power Omnibox Base Converter: ${baseNum} = ${hexStr} = ${binStr}.`);
      return 'tool';
    }

    // 3. Date Calculator (дата +14 / date +7 / дней до YYYY-MM-DD)
    const dateOffset = /^(?:дата|date)\s*([+-]\s*\d{1,4})$/i.exec(q);
    if (dateOffset) {
      const days = parseInt(dateOffset[1].replace(/\s+/g, ''), 10);
      const target = new Date(Date.now() + days * 86400000);
      const formatted = target.toLocaleDateString('ru-RU', {
        weekday: 'long',
        day: 'numeric',
        month: 'long',
        year: 'numeric'
      });
      omniResultCard.innerHTML = `
        <div><strong>Калькулятор дат (${days >= 0 ? '+' : ''}${days} дн.)</strong></div>
        <div class="fws-sub">${formatted}</div>
      `;
      omniResultCard.hidden = false;
      setAtelierHint(`Power Omnibox Date Calculator: ${formatted}.`);
      return 'tool';
    }

    const daysUntil = /^дней\s+до\s+(20\d{2}-\d{2}-\d{2})$/i.exec(q);
    if (daysUntil) {
      const ms = Date.parse(daysUntil[1]);
      if (Number.isFinite(ms)) {
        const diff = Math.ceil((ms - Date.now()) / 86400000);
        omniResultCard.innerHTML = `
          <div><strong>До ${daysUntil[1]}</strong></div>
          <div class="fws-sub">Осталось: <strong>${diff} дн.</strong></div>
        `;
        omniResultCard.hidden = false;
        return 'tool';
      }
    }

    // 4. Quick Note Append (+ text / заметка: text)
    const noteMatch = /^(?:\+|заметка:)\s*(.+)$/i.exec(q);
    if (noteMatch) {
      const text = noteMatch[1].trim();
      const wrap = document.createElement('div');
      wrap.className = 'fws-pomo-row';
      const info = document.createElement('div');
      info.innerHTML = `<div><strong>Быстрая заметка</strong></div><div class="fws-sub"></div>`;
      info.querySelector('.fws-sub').textContent = text;
      const saveBtn = document.createElement('button');
      saveBtn.type = 'button';
      saveBtn.className = 'fws-btn';
      saveBtn.textContent = 'Сохранить';
      saveBtn.addEventListener('click', () => {
        appendMockScratchpad(text);
        saveBtn.textContent = 'Готово';
        switchAtelierMode('focus');
        showFwsCard(2);
      });
      wrap.appendChild(info);
      wrap.appendChild(saveBtn);
      omniResultCard.appendChild(wrap);
      omniResultCard.hidden = false;
      setAtelierHint(`Нажмите «Сохранить», чтобы добавить «${text}» в блокнот Фокуса.`);
      return 'tool';
    }

    return null;
  }

  function renderDrawerApps() {
    if (!drawerAppList) return;
    const raw = (atelierOmnibox?.value || '').trim();
    const toolType = evaluatePowerOmnibox(raw);
    const qLower = raw.toLowerCase();
    const hashTagQuery = !toolType && qLower.startsWith('#') ? qLower.slice(1) : null;

    const filtered = MOCK_APPS.filter((app) => {
      if (activeDrawerTag !== 'all' && !app.tags.includes(activeDrawerTag)) return false;
      if (hashTagQuery !== null) {
        return app.tags.some((t) => t.startsWith(hashTagQuery));
      }
      if (!toolType && qLower) {
        return (
          app.name.toLowerCase().includes(qLower) ||
          app.tags.some((t) => t.includes(qLower))
        );
      }
      return true;
    });

    drawerAppList.innerHTML = '';
    if (!filtered.length) {
      const empty = document.createElement('div');
      empty.className = 'fws-sub';
      empty.style.padding = '10px 6px';
      empty.textContent = 'Локальных совпадений нет — нажмите «✦ Спросить ИИ» или поисковик выше (0 INTERNET).';
      drawerAppList.appendChild(empty);
      return;
    }

    filtered.forEach((app) => {
      const row = document.createElement('div');
      row.className = 'drawer-app-row';
      if (activeWaveLetter && app.letter === activeWaveLetter) {
        row.classList.add('is-highlighted');
      }
      const nameSpan = document.createElement('span');
      nameSpan.textContent = app.name;
      const tagSpan = document.createElement('span');
      tagSpan.className = 'drawer-app-tag';
      tagSpan.textContent = `#${app.tags[0]}`;
      row.appendChild(nameSpan);
      row.appendChild(tagSpan);
      row.addEventListener('click', () => {
        if (atelierOmnibox && atelierOmnibox.value.trim()) {
          atelierOmnibox.value = '';
          renderDrawerApps();
          setAtelierHint(`Запущено «${app.name}» (clearSearchOnLaunch автоматически очистил строку поиска).`);
        } else {
          setAtelierHint(`Запущено «${app.name}» из App Drawer.`);
        }
      });
      drawerAppList.appendChild(row);
    });
  }

  if (atelierOmnibox) {
    atelierOmnibox.addEventListener('input', () => {
      activeWaveLetter = null;
      renderDrawerApps();
    });
  }

  document.querySelectorAll('.omni-chip').forEach((chip) => {
    chip.addEventListener('click', () => {
      if (!atelierOmnibox) return;
      activeDrawerTag = 'all';
      tagChips.forEach((c) => c.classList.toggle('is-active', c.dataset.tag === 'all'));
      const val = chip.dataset.omni || '';
      atelierOmnibox.value = val;
      activeWaveLetter = null;
      renderDrawerApps();
      if (val === 'Сводка задач на вечер') {
        showHandoffSimulation('ai');
      }
    });
  });

  tagChips.forEach((chip) => {
    chip.addEventListener('click', () => {
      activeDrawerTag = chip.dataset.tag || 'all';
      tagChips.forEach((c) => c.classList.toggle('is-active', c === chip));
      if (atelierOmnibox && atelierOmnibox.value.startsWith('#')) {
        atelierOmnibox.value = '';
      }
      activeWaveLetter = null;
      renderDrawerApps();
      setAtelierHint(
        activeDrawerTag === 'all'
          ? 'Показаны все приложения.'
          : `Фильтр #App Tags: показаны приложения с тегом #${activeDrawerTag}.`
      );
    });
  });

  // Build Niagara Curved Wave Alphabet Rail
  const waveButtons = [];
  if (waveRail) {
    WAVE_LETTERS.forEach((letter, idx) => {
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'wave-letter';
      btn.textContent = letter;
      btn.setAttribute('role', 'option');
      btn.setAttribute('aria-selected', 'false');
      btn.addEventListener('click', () => applyWaveAtIndex(idx, true));
      waveRail.appendChild(btn);
      waveButtons.push(btn);
    });

    function resetWave() {
      waveButtons.forEach((btn) => {
        btn.style.transform = '';
        btn.classList.remove('is-active');
        btn.setAttribute('aria-selected', 'false');
      });
      if (waveLens) waveLens.classList.remove('is-visible');
    }

    function applyWaveAtIndex(centerFloat, keepBrief) {
      const radius = 2.8;
      const closestIdx = Math.max(0, Math.min(waveButtons.length - 1, Math.round(centerFloat)));
      const activeLetter = WAVE_LETTERS[closestIdx];
      activeWaveLetter = activeLetter;

      waveButtons.forEach((btn, i) => {
        const dist = Math.abs(i - centerFloat);
        if (dist < radius) {
          const factor = Math.cos((dist / radius) * (Math.PI / 2));
          const tx = -(factor * 15).toFixed(1);
          const sc = (1 + factor * 0.44).toFixed(2);
          btn.style.transform = `translateX(${tx}px) scale(${sc})`;
        } else {
          btn.style.transform = '';
        }
        const isCurrent = i === closestIdx;
        btn.classList.toggle('is-active', isCurrent);
        btn.setAttribute('aria-selected', String(isCurrent));
      });

      if (waveLens) {
        const pct = ((closestIdx + 0.5) / waveButtons.length) * 100;
        waveLens.style.top = `${pct}%`;
        waveLens.textContent = activeLetter;
        waveLens.classList.add('is-visible');
      }

      renderDrawerApps();
      setAtelierHint(`Волновой алфавит + Scroll-Edge Haptics: переход к букве «${activeLetter}».`);

      if (keepBrief) {
        clearTimeout(waveRail._resetTimer);
        waveRail._resetTimer = setTimeout(resetWave, 900);
      }
    }

    function handleWavePointer(e) {
      const rect = waveRail.getBoundingClientRect();
      if (!rect.height) return;
      const ratio = Math.max(0, Math.min(0.999, (e.clientY - rect.top) / rect.height));
      applyWaveAtIndex(ratio * (waveButtons.length - 1), false);
    }

    waveRail.addEventListener('pointermove', handleWavePointer);
    waveRail.addEventListener('pointerdown', handleWavePointer);
    waveRail.addEventListener('pointerleave', resetWave);
    waveRail.addEventListener('pointerup', () => {
      clearTimeout(waveRail._resetTimer);
      waveRail._resetTimer = setTimeout(resetWave, 450);
    });
  }

  renderDrawerApps();

  // --- 4. Web Neural Extension Studio (1:1 compatible with BlackExtensionPack v1) ---
  const promptEl = document.getElementById('studioPrompt');
  const accentPicker = document.getElementById('accentPicker');
  const accentHexInput = document.getElementById('accentHexInput');
  const pinFocusToggle = document.getElementById('pinFocusToggle');
  const previewCard = document.getElementById('livePreviewCard');
  const previewKindBadge = document.getElementById('previewKindBadge');
  const jsonOutput = document.getElementById('jsonOutput');
  const studioStatus = document.getElementById('studioStatus');

  let currentPack = null;
  let previewTimerId = null;

  const KIND_LABELS = {
    MICRO_WIDGET: 'ИИ-Виджет',
    OMNIBOX_COMMAND: 'Команда поиска',
    AUTOMATION_RULE: 'Авто-сценарий',
    THEME_BLUEPRINT: 'Дизайн-профиль'
  };

  function hasAny(str, words) {
    return words.some((w) => str.includes(w));
  }

  function synthesizeExtension(rawPrompt, fallbackHex, pinFocus) {
    const prompt = (rawPrompt || '').trim() || 'Таймер Помодоро 25 минут';
    const lower = prompt.toLowerCase();
    const hexMatch = /#[0-9a-fA-F]{6}/.exec(prompt);
    const accentHex = normalizeHex(hexMatch ? hexMatch[0] : fallbackHex) || '#38BDF8';
    const nums = (prompt.match(/\b\d{1,5}\b/g) || []).map((n) => parseInt(n, 10));
    const slug = `web_${Math.abs(prompt.split('').reduce((a, c) => ((a << 5) - a + c.charCodeAt(0)) | 0, 7)) % 99999}`;

    if (hasAny(lower, ['тема', 'стиль', 'кибер', 'матрица', 'неон', 'theme', 'void'])) {
      const mat = hasAny(lower, ['стекло', 'блюр', 'liquid', 'glass'])
        ? 'LIQUID_FROSTED_GLASS'
        : hasAny(lower, ['обои', 'smoked'])
        ? 'SMOKED_GLASS'
        : 'PURE_VOID_OLED';
      const clock = hasAny(lower, ['техно', 'моно', 'кибер', 'mono']) ? 'TECH_MONO' : 'VOID_STACKED';
      const corner = hasAny(lower, ['круг']) ? 50 : hasAny(lower, ['квадрат', 'кибер', 'техно']) ? 20 : 26;
      return {
        id: slug,
        title: prompt.replace(/#[0-9a-fA-F]{6}/g, '').trim().slice(0, 38) || 'Авторская тема',
        subtitle: `${mat} · ${clock} · ${accentHex}`,
        kind: 'THEME_BLUEPRINT',
        enabled: true,
        pinnedToFocus: false,
        accentHex,
        config: {
          customAccentHex: accentHex,
          surfaceMaterial: mat,
          clockStyle: clock,
          iconCornerPercent: corner,
          glassBlurRadius: 28,
          dockRadiusDp: corner <= 20 ? 20 : 26
        }
      };
    }

    if (hasAny(lower, ['авто', 'если заряд', 'батаре', 'ночн', 'после 2', 'сценари'])) {
      const isNight = hasAny(lower, ['ноч', 'после', 'вечер', 'время']);
      if (isNight) {
        const startHour = nums.find((n) => n >= 0 && n <= 23) ?? 23;
        const endHour = nums.filter((n) => n >= 0 && n <= 23)[1] ?? 7;
        return {
          id: slug,
          title: 'Ночной стелс',
          subtitle: `С ${startHour}:00 до ${endHour}:00 → Pure OLED + Дзен`,
          kind: 'AUTOMATION_RULE',
          enabled: true,
          pinnedToFocus: false,
          accentHex,
          config: {
            triggerType: 'TIME_WINDOW',
            startHour,
            endHour,
            enableZen: true,
            surfaceMaterial: 'PURE_VOID_OLED'
          }
        };
      }
      const batteryThreshold = nums.find((n) => n >= 5 && n <= 95) ?? 20;
      return {
        id: slug,
        title: `Энерго-Стелс (< ${batteryThreshold}%)`,
        subtitle: `Заряд < ${batteryThreshold}% → Ultra-Light + Pure OLED`,
        kind: 'AUTOMATION_RULE',
        enabled: true,
        pinnedToFocus: false,
        accentHex,
        config: {
          triggerType: 'BATTERY_BELOW',
          batteryThreshold,
          enableZen: true,
          surfaceMaterial: 'PURE_VOID_OLED',
          perfMode: 'ULTRA_LIGHT'
        }
      };
    }

    if (hasAny(lower, ['панель', 'макро', 'хаб', 'тег', 'hub', 'macro'])) {
      const afterColon = prompt.includes(':') ? prompt.split(':').slice(1).join(':') : '';
      const rawLabels = afterColon
        ? afterColon.replace(/#[0-9a-fA-F]{6}/g, '').split(/[,;\n]/).map((s) => s.trim()).filter(Boolean).slice(0, 4)
        : ['Работа', 'GitHub', 'Фонарик', 'Дзен'];
      const buttons = rawLabels.map((lbl) => {
        const l = lbl.toLowerCase();
        if (l.includes('фонар')) return { label: lbl, actionType: 'TOGGLE_TORCH', actionTarget: '' };
        if (l.includes('дзен') || l.includes('zen')) return { label: lbl, actionType: 'TOGGLE_ZEN', actionTarget: '' };
        if (l.includes('github') || l.includes('гитхаб')) {
          return { label: lbl, actionType: 'OPEN_URL', actionTarget: 'https://github.com' };
        }
        return { label: lbl.startsWith('#') ? lbl : `#${lbl}`, actionType: 'OPEN_DRAWER_SEARCH', actionTarget: `#${l.replace(/^#/, '')}` };
      });
      return {
        id: slug,
        title: 'Quick Tag Hub',
        subtitle: `${buttons.length} быстрых действий в 1 тап`,
        kind: 'MICRO_WIDGET',
        enabled: true,
        pinnedToFocus: pinFocus,
        accentHex,
        config: { archetype: 'QUICK_MACRO_PANEL', buttons }
      };
    }

    if (hasAny(lower, ['прогресс дня', 'день с', 'day progress', 'рабочее окно'])) {
      const startHour = nums.find((n) => n >= 0 && n <= 23) ?? 9;
      const endHour = nums.filter((n) => n >= 0 && n <= 23)[1] ?? 18;
      return {
        id: slug,
        title: 'Прогресс дня',
        subtitle: `Активное окно ${startHour}:00–${endHour}:00`,
        kind: 'MICRO_WIDGET',
        enabled: true,
        pinnedToFocus: pinFocus,
        accentHex,
        config: { archetype: 'DAY_PROGRESS', startHour, endHour, showWeek: true }
      };
    }

    if (hasAny(lower, ['команд', 'поиск', 'ндс', 'формул', 'ютуб', 'youtube', 'github', 'гх'])) {
      if (hasAny(lower, ['ндс', 'формул', 'налог'])) {
        const floatMatch = /\d+(?:[.,]\d+)?/.exec(prompt);
        const mult = lower.includes('ндс') ? 1.2 : floatMatch ? parseFloat(floatMatch[0].replace(',', '.')) : 1.2;
        const trig = lower.includes('ндс') ? 'ндс' : 'расчет';
        return {
          id: slug,
          title: `Команда «${trig}»`,
          subtitle: `Введите «${trig} 5000» в поиске App Drawer`,
          kind: 'OMNIBOX_COMMAND',
          enabled: true,
          pinnedToFocus: false,
          accentHex,
          config: {
            trigger: trig,
            actionType: 'CUSTOM_FORMULA',
            multiplier: mult,
            offset: 0,
            unitLabel: lower.includes('ндс') ? '₽ с НДС' : `× ${mult}`
          }
        };
      }
      const isGh = hasAny(lower, ['github', 'гитхаб', 'гх']);
      const isYt = hasAny(lower, ['ютуб', 'youtube']);
      const trigger = isGh ? 'гх' : isYt ? 'ютуб' : 'ии';
      const target = isGh
        ? 'https://github.com/search?q={q}'
        : isYt
        ? 'https://www.youtube.com/results?search_query={q}'
        : 'https://www.perplexity.ai/search?q={q}';
      return {
        id: slug,
        title: `Поиск «${trigger}»`,
        subtitle: `Переход по команде «${trigger} запрос»`,
        kind: 'OMNIBOX_COMMAND',
        enabled: true,
        pinnedToFocus: false,
        accentHex,
        config: { trigger, actionType: 'OPEN_URL_TEMPLATE', target }
      };
    }

    if (hasAny(lower, ['чеклист', 'список', 'задач', 'дел', 'todo'])) {
      const afterColon = prompt.includes(':') ? prompt.split(':').slice(1).join(':') : '';
      const items = afterColon
        ? afterColon.replace(/#[0-9a-fA-F]{6}/g, '').split(/[,;\n]/).map((s) => s.trim()).filter(Boolean).slice(0, 6)
        : ['Код 90 минут', 'Тренировка', 'Чтение 20 мин', 'Вода 8 стак.'];
      return {
        id: slug,
        title: (prompt.split(':')[0] || 'Чеклист дня').replace(/#[0-9a-fA-F]{6}/g, '').trim().slice(0, 36),
        subtitle: `${items.length} пунктов · отметка в 1 тап`,
        kind: 'MICRO_WIDGET',
        enabled: true,
        pinnedToFocus: pinFocus,
        accentHex,
        config: { archetype: 'CHECKLIST_CARD', items }
      };
    }

    if (hasAny(lower, ['счётчик', 'счетчик', 'вода', 'воды', 'стакан', 'привыч', 'трекер', 'habit'])) {
      const goal = nums.find((n) => n >= 1 && n <= 100000) ?? 8;
      const step = nums[1] && nums[1] >= 1 ? nums[1] : 1;
      const unit = hasAny(lower, ['стакан', 'вод']) ? 'стак.' : 'раз';
      return {
        id: slug,
        title: lower.includes('вод') ? 'Гидратация' : 'Трекер цели',
        subtitle: `Цель: ${goal} ${unit} (+${step} за тап)`,
        kind: 'MICRO_WIDGET',
        enabled: true,
        pinnedToFocus: pinFocus,
        accentHex,
        config: { archetype: 'HABIT_COUNTER', goal, step, unit }
      };
    }

    if (hasAny(lower, ['отсчёт', 'отсчет', 'дедлайн', 'новый год', '202'])) {
      const dm = /(20\d{2}-\d{2}-\d{2})/.exec(prompt);
      const targetDate = dm ? dm[1] : '2027-01-01';
      return {
        id: slug,
        title: 'Обратный отсчёт',
        subtitle: `Целевая дата: ${targetDate}`,
        kind: 'MICRO_WIDGET',
        enabled: true,
        pinnedToFocus: pinFocus,
        accentHex,
        config: { archetype: 'COUNTDOWN_DEADLINE', targetDate, eventLabel: 'Обратный отсчёт' }
      };
    }

    const durationMin = Math.min(240, Math.max(1, nums.find((n) => n >= 1 && n <= 240) ?? 25));
    return {
      id: slug,
      title: `Таймер Помодоро ${durationMin} мин`,
      subtitle: `Интервал ${durationMin} мин · перерыв 5 мин`,
      kind: 'MICRO_WIDGET',
      enabled: true,
      pinnedToFocus: pinFocus,
      accentHex,
      config: { archetype: 'POMODORO_TIMER', durationMin, breakMin: 5 }
    };
  }

  function renderStudioPreview(ext) {
    if (previewTimerId) {
      clearInterval(previewTimerId);
      previewTimerId = null;
    }
    if (!previewCard) return;
    const accent = ext.accentHex || '#38BDF8';
    previewCard.style.borderColor = accent;
    if (previewKindBadge) {
      previewKindBadge.textContent = KIND_LABELS[ext.kind] || ext.kind;
    }
    previewCard.innerHTML = '';

    if (ext.kind !== 'MICRO_WIDGET') {
      const box = document.createElement('div');
      box.innerHTML = `
        <div class="lw-row">
          <div>
            <div class="lw-title"></div>
            <div class="lw-sub"></div>
          </div>
          <span class="lw-btn lw-btn-accent" style="background:${accent}">Готов</span>
        </div>
      `;
      box.querySelector('.lw-title').textContent = ext.title;
      box.querySelector('.lw-sub').textContent = ext.subtitle;
      previewCard.appendChild(box);
      return;
    }

    const cfg = ext.config;
    if (cfg.archetype === 'POMODORO_TIMER') {
      const total = cfg.durationMin * 60;
      let rem = total;
      let running = false;

      const wrap = document.createElement('div');
      wrap.innerHTML = `
        <div class="lw-row">
          <div>
            <div class="lw-title"></div>
            <div class="lw-sub" data-status>Готов · ${cfg.durationMin} мин</div>
          </div>
          <div class="lw-actions">
            <span class="lw-mono" data-time style="color:${accent}"></span>
            <button type="button" class="lw-btn lw-btn-accent" data-toggle style="background:${accent}">Старт</button>
            <button type="button" class="lw-btn" data-reset aria-label="Сброс">↺</button>
          </div>
        </div>
        <div class="lw-bar-track"><div class="lw-bar-fill" data-fill style="width:0%;background:${accent}"></div></div>
      `;
      wrap.querySelector('.lw-title').textContent = ext.title;
      const timeEl = wrap.querySelector('[data-time]');
      const statusEl = wrap.querySelector('[data-status]');
      const toggleBtn = wrap.querySelector('[data-toggle]');
      const resetBtn = wrap.querySelector('[data-reset]');
      const fillEl = wrap.querySelector('[data-fill]');

      const paint = () => {
        const mm = String(Math.floor(rem / 60)).padStart(2, '0');
        const ss = String(rem % 60).padStart(2, '0');
        timeEl.textContent = `${mm}:${ss}`;
        fillEl.style.width = `${Math.round((1 - rem / total) * 100)}%`;
        toggleBtn.textContent = running ? 'Пауза' : 'Старт';
        statusEl.textContent = running ? 'Идёт фокус-сессия' : rem < total ? 'На паузе' : `Готов · ${cfg.durationMin} мин`;
      };
      paint();

      toggleBtn.addEventListener('click', () => {
        running = !running;
        if (running) {
          previewTimerId = setInterval(() => {
            if (rem > 0) rem--;
            else {
              running = false;
              clearInterval(previewTimerId);
              previewTimerId = null;
            }
            paint();
          }, 1000);
        } else if (previewTimerId) {
          clearInterval(previewTimerId);
          previewTimerId = null;
        }
        paint();
      });

      resetBtn.addEventListener('click', () => {
        running = false;
        if (previewTimerId) {
          clearInterval(previewTimerId);
          previewTimerId = null;
        }
        rem = total;
        paint();
      });

      previewCard.appendChild(wrap);
      return;
    }

    if (cfg.archetype === 'QUICK_MACRO_PANEL') {
      const wrap = document.createElement('div');
      const titleEl = document.createElement('div');
      titleEl.className = 'lw-title';
      titleEl.textContent = ext.title;
      const subEl = document.createElement('div');
      subEl.className = 'lw-sub';
      subEl.textContent = ext.subtitle;
      const grid = document.createElement('div');
      grid.className = 'lw-macro-grid';
      (cfg.buttons || []).forEach((b) => {
        const btn = document.createElement('button');
        btn.type = 'button';
        btn.className = 'lw-btn';
        btn.style.borderColor = accent;
        btn.textContent = b.label;
        btn.addEventListener('click', () => {
          subEl.textContent = `Действие: ${b.actionType}${b.actionTarget ? ` (${b.actionTarget})` : ''}`;
        });
        grid.appendChild(btn);
      });
      wrap.appendChild(titleEl);
      wrap.appendChild(subEl);
      wrap.appendChild(grid);
      previewCard.appendChild(wrap);
      return;
    }

    if (cfg.archetype === 'HABIT_COUNTER') {
      let count = 2;
      const wrap = document.createElement('div');
      wrap.innerHTML = `
        <div class="lw-row">
          <div>
            <div class="lw-title"></div>
            <div class="lw-sub" data-stat style="color:${accent}"></div>
          </div>
          <div class="lw-actions">
            <button type="button" class="lw-btn" data-minus>−</button>
            <button type="button" class="lw-btn lw-btn-accent" data-plus style="background:${accent}">+${cfg.step}</button>
          </div>
        </div>
        <div class="lw-bar-track"><div class="lw-bar-fill" data-fill style="background:${accent}"></div></div>
      `;
      wrap.querySelector('.lw-title').textContent = ext.title;
      const statEl = wrap.querySelector('[data-stat]');
      const fillEl = wrap.querySelector('[data-fill]');

      const paint = () => {
        statEl.textContent = `${count} / ${cfg.goal} ${cfg.unit}`;
        fillEl.style.width = `${Math.min(100, Math.round((count / cfg.goal) * 100))}%`;
      };
      paint();
      wrap.querySelector('[data-minus]').addEventListener('click', () => {
        count = Math.max(0, count - cfg.step);
        paint();
      });
      wrap.querySelector('[data-plus]').addEventListener('click', () => {
        count += cfg.step;
        paint();
      });
      previewCard.appendChild(wrap);
      return;
    }

    if (cfg.archetype === 'CHECKLIST_CARD') {
      const done = new Set();
      const wrap = document.createElement('div');
      const titleEl = document.createElement('div');
      titleEl.className = 'lw-title';
      const listEl = document.createElement('div');
      listEl.className = 'lw-checklist';

      const paint = () => {
        titleEl.textContent = `${ext.title} (${done.size}/${cfg.items.length})`;
        listEl.innerHTML = '';
        cfg.items.forEach((item, i) => {
          const btn = document.createElement('button');
          btn.type = 'button';
          btn.className = `lw-check-item${done.has(i) ? ' is-done' : ''}`;
          btn.style.color = done.has(i) ? accent : '';
          btn.textContent = `${done.has(i) ? '✓' : '○'}  ${item}`;
          btn.addEventListener('click', () => {
            if (done.has(i)) done.delete(i);
            else done.add(i);
            paint();
          });
          listEl.appendChild(btn);
        });
      };
      paint();
      wrap.appendChild(titleEl);
      wrap.appendChild(listEl);
      previewCard.appendChild(wrap);
      return;
    }

    if (cfg.archetype === 'DAY_PROGRESS') {
      const now = new Date();
      const curH = now.getHours() + now.getMinutes() / 60;
      const span = Math.max(1, cfg.endHour - cfg.startHour);
      const pct = Math.max(0, Math.min(100, Math.round(((curH - cfg.startHour) / span) * 100)));
      const box = document.createElement('div');
      box.innerHTML = `
        <div class="lw-row">
          <div>
            <div class="lw-title"></div>
            <div class="lw-sub"></div>
          </div>
          <span class="lw-mono" style="color:${accent}">${pct}%</span>
        </div>
        <div class="lw-bar-track"><div class="lw-bar-fill" style="width:${pct}%;background:${accent}"></div></div>
      `;
      box.querySelector('.lw-title').textContent = ext.title;
      box.querySelector('.lw-sub').textContent = ext.subtitle;
      previewCard.appendChild(box);
      return;
    }

    // Countdown
    const targetMs = Date.parse(cfg.targetDate || '2027-01-01');
    const days = Number.isFinite(targetMs) ? Math.max(0, Math.floor((targetMs - Date.now()) / 86400000)) : 30;
    const box = document.createElement('div');
    box.innerHTML = `
      <div class="lw-row">
        <div>
          <div class="lw-title"></div>
          <div class="lw-sub"></div>
        </div>
        <span class="lw-mono" style="color:${accent}">${days} дн</span>
      </div>
    `;
    box.querySelector('.lw-title').textContent = ext.title;
    box.querySelector('.lw-sub').textContent = ext.subtitle;
    previewCard.appendChild(box);
  }

  function rebuildStudio() {
    const hex = normalizeHex(accentHexInput?.value) || accentPicker?.value || '#38BDF8';
    const ext = synthesizeExtension(promptEl?.value, hex, Boolean(pinFocusToggle?.checked));
    currentPack = {
      schemaVersion: 1,
      format: 'BlackExtensionPack',
      extensions: [ext]
    };
    if (jsonOutput) {
      jsonOutput.textContent = JSON.stringify(currentPack, null, 2);
    }
    renderStudioPreview(ext);
  }

  if (promptEl) {
    promptEl.value = 'Таймер Помодоро 25 минут с акцентом #38BDF8';
    promptEl.addEventListener('input', () => {
      const found = /#[0-9a-fA-F]{6}/.exec(promptEl.value);
      if (found && accentPicker && accentHexInput) {
        const norm = normalizeHex(found[0]);
        if (norm) {
          accentPicker.value = norm;
          accentHexInput.value = norm;
        }
      }
      rebuildStudio();
    });
  }

  if (accentPicker && accentHexInput) {
    accentPicker.addEventListener('input', () => {
      accentHexInput.value = accentPicker.value.toUpperCase();
      rebuildStudio();
    });
    accentHexInput.addEventListener('input', () => {
      const norm = normalizeHex(accentHexInput.value);
      if (norm) accentPicker.value = norm;
      rebuildStudio();
    });
  }

  if (pinFocusToggle) {
    pinFocusToggle.addEventListener('change', rebuildStudio);
  }

  const presetChips = Array.from(document.querySelectorAll('.preset-chip'));
  presetChips.forEach((chip) => {
    chip.addEventListener('click', () => {
      if (!promptEl) return;
      presetChips.forEach((c) => c.classList.toggle('is-selected', c === chip));
      promptEl.value = chip.dataset.prompt || '';
      const found = /#[0-9a-fA-F]{6}/.exec(promptEl.value);
      if (found && accentPicker && accentHexInput) {
        const norm = normalizeHex(found[0]);
        if (norm) {
          accentPicker.value = norm;
          accentHexInput.value = norm;
        }
      }
      rebuildStudio();
    });
  });

  const copyJsonBtn = document.getElementById('copyJsonBtn');
  if (copyJsonBtn) {
    copyJsonBtn.addEventListener('click', async () => {
      if (!currentPack) return;
      const text = JSON.stringify(currentPack, null, 2);
      try {
        await navigator.clipboard.writeText(text);
        if (studioStatus) studioStatus.textContent = 'JSON скопирован! Откройте Black Launcher → ИИ-Студия → Импорт JSON.';
      } catch (_) {
        if (studioStatus) studioStatus.textContent = 'Скопируйте JSON вручную из окна выше.';
      }
    });
  }

  const downloadJsonBtn = document.getElementById('downloadJsonBtn');
  if (downloadJsonBtn) {
    downloadJsonBtn.addEventListener('click', () => {
      if (!currentPack) return;
      const blob = new Blob([JSON.stringify(currentPack, null, 2)], { type: 'application/json' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `${currentPack.extensions[0].id}.blackext.json`;
      document.body.appendChild(a);
      a.click();
      a.remove();
      URL.revokeObjectURL(url);
      if (studioStatus) studioStatus.textContent = `Файл ${currentPack.extensions[0].id}.blackext.json сохранён.`;
    });
  }

  const copyAiPromptBtn = document.getElementById('copyAiPromptBtn');
  if (copyAiPromptBtn) {
    copyAiPromptBtn.addEventListener('click', async () => {
      const req = (promptEl?.value || '').trim() || 'Создай виджет для фокуса и команду поиска';
      const llmPrompt = [
        'Ты — генератор модулей для Android-лаунчера Black Launcher (формат BlackExtensionPack v1).',
        'Ответь ТОЛЬКО валидным JSON без лишнего текста строго по схеме:',
        '{"schemaVersion":1,"format":"BlackExtensionPack","extensions":[{"id":"slug","title":"Название","subtitle":"Описание","kind":"MICRO_WIDGET|OMNIBOX_COMMAND|AUTOMATION_RULE|THEME_BLUEPRINT","enabled":true,"pinnedToFocus":true,"accentHex":"#38BDF8","config":{}}]}',
        'Типы config: POMODORO_TIMER, HABIT_COUNTER, COUNTDOWN_DEADLINE, DAY_PROGRESS, CHECKLIST_CARD, QUICK_MACRO_PANEL, OPEN_URL_TEMPLATE, CUSTOM_FORMULA, BATTERY_BELOW, TIME_WINDOW, THEME_BLUEPRINT.',
        `Запрос пользователя: ${req}`
      ].join('\n');
      try {
        await navigator.clipboard.writeText(llmPrompt);
        if (studioStatus) studioStatus.textContent = 'Промпт для ChatGPT / Gemini / Claude скопирован! Вставьте ответ нейросети в ИИ-Студию Black Launcher.';
      } catch (_) {
        if (studioStatus) studioStatus.textContent = 'Не удалось получить доступ к буферу обмена.';
      }
    });
  }

  rebuildStudio();
})();
