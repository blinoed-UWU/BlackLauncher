(() => {
  'use strict';

  // 1. Copy SHA-256 checksum
  const copyShaBtn = document.getElementById('copyShaBtn');
  const shaEl = document.getElementById('apkSha256');
  if (copyShaBtn && shaEl) {
    copyShaBtn.addEventListener('click', async () => {
      try {
        await navigator.clipboard.writeText(shaEl.textContent.trim());
        copyShaBtn.textContent = 'Скопировано';
        setTimeout(() => (copyShaBtn.textContent = 'Скопировать'), 1800);
      } catch (_) {
        copyShaBtn.textContent = 'Выдели и скопируй';
      }
    });
  }

  // 2. Interactive Real Waydroid Screenshot Stage
  const stageImg = document.getElementById('stageImage');
  const stageTitle = document.getElementById('stageTitle');
  const stageDesc = document.getElementById('stageDesc');
  const stageTabs = Array.from(document.querySelectorAll('.stage-tab'));

  function activateTab(tab) {
    stageTabs.forEach((btn) => {
      const active = btn === tab;
      btn.classList.toggle('is-active', active);
      btn.setAttribute('aria-selected', String(active));
    });
    if (stageImg) {
      stageImg.src = tab.dataset.src || '';
      stageImg.alt = tab.dataset.title || 'Black Launcher скриншот';
    }
    if (stageTitle) stageTitle.textContent = tab.dataset.title || '';
    if (stageDesc) stageDesc.textContent = tab.dataset.desc || '';
  }

  stageTabs.forEach((tab, idx) => {
    tab.addEventListener('click', () => activateTab(tab));
    tab.addEventListener('keydown', (e) => {
      if (e.key === 'ArrowRight') {
        e.preventDefault();
        const next = stageTabs[(idx + 1) % stageTabs.length];
        next.focus();
        activateTab(next);
      } else if (e.key === 'ArrowLeft') {
        e.preventDefault();
        const prev = stageTabs[(idx - 1 + stageTabs.length) % stageTabs.length];
        prev.focus();
        activateTab(prev);
      }
    });
  });

  // 3. Web Neural Extension Studio (1:1 compatible with BlackExtensionPack v1 Android parser)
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

  function normalizeHex(raw) {
    const m = /^#?([0-9a-fA-F]{6})$/.exec((raw || '').trim());
    return m ? `#${m[1].toUpperCase()}` : null;
  }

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

    if (hasAny(lower, ['тема', 'стиль', 'киберпанк', 'матрица', 'неон', 'theme'])) {
      const mat = hasAny(lower, ['стекло', 'блюр', 'liquid', 'glass'])
        ? 'LIQUID_FROSTED_GLASS'
        : hasAny(lower, ['обои', 'smoked'])
        ? 'SMOKED_GLASS'
        : 'PURE_VOID_OLED';
      const clock = hasAny(lower, ['техно', 'моно', 'кибер', 'mono']) ? 'TECH_MONO' : 'VOID_STACKED';
      const corner = hasAny(lower, ['круг']) ? 50 : hasAny(lower, ['квадрат', 'кибер', 'техно']) ? 16 : 26;
      return {
        id: slug,
        title: prompt.replace(/#[0-9a-fA-F]{6}/g, '').trim().slice(0, 36) || 'Авторская тема',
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
          dockRadiusDp: corner <= 18 ? 18 : 26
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

    if (hasAny(lower, ['команд', 'поиск', 'ндс', 'формул', 'ютуб', 'youtube', 'github', 'гх', 'перевод'])) {
      if (hasAny(lower, ['ндс', 'формул', 'налог', 'курс'])) {
        const floatMatch = /\d+(?:[.,]\d+)?/.exec(prompt);
        const mult = lower.includes('ндс') ? 1.2 : floatMatch ? parseFloat(floatMatch[0].replace(',', '.')) : 1.2;
        const trig = lower.includes('ндс') ? 'ндс' : 'расчет';
        return {
          id: slug,
          title: `Команда «${trig}»`,
          subtitle: `Введи «${trig} 5000» в поиске App Drawer`,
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
        subtitle: `Быстрый переход по команде «${trigger} запрос»`,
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
        ? afterColon.split(/[,;\n]/).map((s) => s.trim()).filter(Boolean).slice(0, 6)
        : ['Главный фокус дня', 'Вода и разминка', 'Чтение 20 минут'];
      return {
        id: slug,
        title: (prompt.split(':')[0] || 'Чеклист дня').trim().slice(0, 36),
        subtitle: `${items.length} пунктов · отметка в 1 тап`,
        kind: 'MICRO_WIDGET',
        enabled: true,
        pinnedToFocus: pinFocus,
        accentHex,
        config: { archetype: 'CHECKLIST_CARD', items }
      };
    }

    if (hasAny(lower, ['счётчик', 'счетчик', 'вода', 'воды', 'стакан', 'отжиман', 'привыч', 'трекер', 'habit'])) {
      const goal = nums.find((n) => n >= 1 && n <= 100000) ?? 8;
      const step = nums[1] && nums[1] >= 1 ? nums[1] : 1;
      const unit = hasAny(lower, ['стакан', 'вод']) ? 'стак.' : lower.includes('отжиман') ? 'повт.' : 'раз';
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
      const eventLabel = lower.includes('новый год') ? 'До Нового года' : 'Обратный отсчёт';
      return {
        id: slug,
        title: eventLabel,
        subtitle: `Целевая дата: ${targetDate}`,
        kind: 'MICRO_WIDGET',
        enabled: true,
        pinnedToFocus: pinFocus,
        accentHex,
        config: { archetype: 'COUNTDOWN_DEADLINE', targetDate, eventLabel }
      };
    }

    // Default: Pomodoro Focus Timer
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

  function renderPreview(ext) {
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
          <span class="lw-btn lw-btn-accent" style="background:${accent}">Активно</span>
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

    // Countdown / Day Progress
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
    const hex = normalizeHex(accentHexInput?.value) || accentPicker?.value || '#34D399';
    const ext = synthesizeExtension(promptEl?.value, hex, Boolean(pinFocusToggle?.checked));
    currentPack = {
      schemaVersion: 1,
      format: 'BlackExtensionPack',
      extensions: [ext]
    };
    if (jsonOutput) {
      jsonOutput.textContent = JSON.stringify(currentPack, null, 2);
    }
    renderPreview(ext);
  }

  if (promptEl) {
    promptEl.value = 'Таймер Помодоро 35 минут с акцентом #34D399';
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

  document.querySelectorAll('.preset-chip').forEach((chip) => {
    chip.addEventListener('click', () => {
      if (!promptEl) return;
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
        if (studioStatus) studioStatus.textContent = 'JSON скопирован! Открой Black Launcher → ИИ-Студия → Импорт JSON от ИИ.';
      } catch (_) {
        if (studioStatus) studioStatus.textContent = 'Скопируй JSON из окна кода выше.';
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
      if (studioStatus) studioStatus.textContent = 'Файл .blackext.json сохранён на устройство.';
    });
  }

  const copyAiPromptBtn = document.getElementById('copyAiPromptBtn');
  if (copyAiPromptBtn) {
    copyAiPromptBtn.addEventListener('click', async () => {
      const req = (promptEl?.value || '').trim() || 'Создай 2 полезных виджета для фокуса и команду поиска';
      const llmPrompt = [
        'Ты — генератор модулей для Android-лаунчера Black Launcher (формат BlackExtensionPack v1).',
        'Ответь ТОЛЬКО валидным JSON без лишнего текста строго по схеме:',
        '{"schemaVersion":1,"format":"BlackExtensionPack","extensions":[{"id":"slug","title":"Название","subtitle":"Описание","kind":"MICRO_WIDGET|OMNIBOX_COMMAND|AUTOMATION_RULE|THEME_BLUEPRINT","enabled":true,"pinnedToFocus":true,"accentHex":"#38BDF8","config":{}}]}',
        'Типы config: POMODORO_TIMER, HABIT_COUNTER, COUNTDOWN_DEADLINE, DAY_PROGRESS, CHECKLIST_CARD, QUICK_MACRO_PANEL, OPEN_URL_TEMPLATE, CUSTOM_FORMULA, BATTERY_BELOW, TIME_WINDOW, THEME_BLUEPRINT.',
        `Запрос пользователя: ${req}`
      ].join('\n');
      try {
        await navigator.clipboard.writeText(llmPrompt);
        if (studioStatus) studioStatus.textContent = 'Промпт для ChatGPT / Gemini / Claude скопирован! Вставь ответ нейросети в ИИ-Студию Black Launcher.';
      } catch (_) {
        if (studioStatus) studioStatus.textContent = 'Не удалось получить доступ к буферу обмена.';
      }
    });
  }

  rebuildStudio();
})();
