(function () {
  'use strict';

  var doc = document;
  var root = doc.documentElement;

  /* ---------- 主题切换（与 App 内六套主题一致） ---------- */
  var THEME_KEY = 'neotv-site-theme';
  var THEMES = ['rose', 'purple', 'orange', 'emerald', 'gold', 'blue'];
  var DEFAULT_THEME = 'purple';
  var swatches = Array.prototype.slice.call(doc.querySelectorAll('.theme-swatch'));

  function applyTheme(name, persist) {
    if (THEMES.indexOf(name) === -1) name = DEFAULT_THEME;
    doc.body.setAttribute('data-theme', name);
    swatches.forEach(function (btn) {
      var active = btn.getAttribute('data-theme') === name;
      btn.classList.toggle('is-active', active);
      btn.setAttribute('aria-pressed', active ? 'true' : 'false');
    });
    var meta = doc.querySelector('meta[name="theme-color"]');
    if (meta) {
      var bg = getComputedStyle(doc.body).getPropertyValue('--bg').trim();
      if (bg) meta.setAttribute('content', bg);
    }
    if (persist) {
      try {
        localStorage.setItem(THEME_KEY, name);
      } catch (e) { /* 隐私模式等场景忽略 */ }
    }
  }

  var saved = null;
  try {
    saved = localStorage.getItem(THEME_KEY);
  } catch (e) { /* ignore */ }
  applyTheme(saved || DEFAULT_THEME, false);

  swatches.forEach(function (btn) {
    btn.addEventListener('click', function () {
      applyTheme(btn.getAttribute('data-theme'), true);
    });
  });

  /* ---------- 顶部导航滚动态 + 滚动进度条 ---------- */
  var nav = doc.getElementById('nav');
  var progressBar = doc.getElementById('scrollProgress');

  function onScroll() {
    if (nav) nav.classList.toggle('scrolled', window.scrollY > 8);
    if (progressBar) {
      var max = root.scrollHeight - window.innerHeight;
      var p = max > 0 ? Math.min(1, Math.max(0, window.scrollY / max)) : 0;
      progressBar.style.transform = 'scaleX(' + p.toFixed(4) + ')';
    }
  }

  window.addEventListener('scroll', onScroll, { passive: true });
  window.addEventListener('resize', onScroll);
  onScroll();

  /* ---------- 移动端菜单 ---------- */
  var toggle = doc.getElementById('navToggle');
  var links = doc.getElementById('navLinks');

  function closeMenu() {
    if (!toggle || !links) return;
    links.classList.remove('open');
    toggle.setAttribute('aria-expanded', 'false');
    toggle.setAttribute('aria-label', '打开导航菜单');
  }

  if (toggle && links) {
    toggle.addEventListener('click', function () {
      var open = links.classList.toggle('open');
      toggle.setAttribute('aria-expanded', open ? 'true' : 'false');
      toggle.setAttribute('aria-label', open ? '关闭导航菜单' : '打开导航菜单');
    });

    links.addEventListener('click', function (e) {
      if (e.target.closest('a')) closeMenu();
    });

    doc.addEventListener('keydown', function (e) {
      if (e.key === 'Escape') closeMenu();
    });

    doc.addEventListener('click', function (e) {
      if (!links.classList.contains('open')) return;
      if (links.contains(e.target) || toggle.contains(e.target)) return;
      closeMenu();
    });
  }

  /* ---------- 滚动出现动画 + 数字滚动 ---------- */
  var revealEls = Array.prototype.slice.call(doc.querySelectorAll('.reveal'));
  var reduceMotion = !!(window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches);

  function animateCount(el) {
    if (el.dataset.counted) return;
    el.dataset.counted = '1';
    var target = parseInt(el.getAttribute('data-count'), 10);
    if (isNaN(target)) return;
    var textNode = el.firstChild;
    if (!textNode || textNode.nodeType !== 3) return;
    if (reduceMotion) {
      textNode.nodeValue = String(target);
      return;
    }
    var duration = 1100;
    var start = null;
    var done = false;

    function finish() {
      if (done) return;
      done = true;
      textNode.nodeValue = String(target);
    }

    function tick(ts) {
      if (done) return;
      if (start === null) start = ts;
      var p = Math.min(1, (ts - start) / duration);
      var eased = 1 - Math.pow(1 - p, 3);
      textNode.nodeValue = String(Math.round(target * eased));
      if (p < 1) {
        requestAnimationFrame(tick);
      } else {
        finish();
      }
    }

    requestAnimationFrame(tick);
    /* 兜底：即使 rAF 被节流或暂停，也在动画时长后落到最终数值 */
    setTimeout(finish, duration + 150);
  }

  function startCounters(scope) {
    var nums = scope.querySelectorAll ? scope.querySelectorAll('[data-count]') : [];
    Array.prototype.forEach.call(nums, animateCount);
  }

  if ('IntersectionObserver' in window) {
    var io = new IntersectionObserver(function (entries) {
      entries.forEach(function (entry) {
        if (entry.isIntersecting) {
          entry.target.classList.add('is-visible');
          startCounters(entry.target);
          io.unobserve(entry.target);
        }
      });
    }, { threshold: 0.12, rootMargin: '0px 0px -6% 0px' });

    revealEls.forEach(function (el) {
      io.observe(el);
    });
  } else {
    revealEls.forEach(function (el) {
      el.classList.add('is-visible');
    });
    startCounters(doc);
  }

  /* ---------- 鼠标交互特效（仅精确指针设备，且未开启减少动效） ---------- */
  var finePointer = !!(window.matchMedia && window.matchMedia('(hover: hover) and (pointer: fine)').matches);

  if (finePointer && !reduceMotion) {
    /* 卡片跟随高光 */
    Array.prototype.forEach.call(doc.querySelectorAll('.card'), function (card) {
      card.addEventListener('pointermove', function (e) {
        var rect = card.getBoundingClientRect();
        card.style.setProperty('--mx', (e.clientX - rect.left).toFixed(1) + 'px');
        card.style.setProperty('--my', (e.clientY - rect.top).toFixed(1) + 'px');
      });
    });

    /* 首屏：光晕跟随光标 + 电视 3D 微倾 */
    var hero = doc.querySelector('.hero');
    var tvFrame = doc.querySelector('.tv-frame');

    if (hero && tvFrame) {
      /* 光晕平滑追向光标，避免生硬瞬移 */
      var heroTarget = { x: 76, y: 18 };
      var heroCur = { x: 76, y: 18 };
      var heroRaf = null;

      function applyHeroGlow() {
        hero.style.setProperty('--gx', heroCur.x.toFixed(2) + '%');
        hero.style.setProperty('--gy', heroCur.y.toFixed(2) + '%');
      }

      function stepHeroGlow() {
        var dx = heroTarget.x - heroCur.x;
        var dy = heroTarget.y - heroCur.y;
        if (Math.abs(dx) < 0.04 && Math.abs(dy) < 0.04) {
          heroCur.x = heroTarget.x;
          heroCur.y = heroTarget.y;
          applyHeroGlow();
          heroRaf = null;
          return;
        }
        heroCur.x += dx * 0.12;
        heroCur.y += dy * 0.12;
        applyHeroGlow();
        heroRaf = requestAnimationFrame(stepHeroGlow);
      }

      function kickHeroGlow() {
        if (!heroRaf) heroRaf = requestAnimationFrame(stepHeroGlow);
      }

      hero.addEventListener('pointermove', function (e) {
        var rect = hero.getBoundingClientRect();
        var nx = (e.clientX - rect.left) / rect.width - 0.5;
        var ny = (e.clientY - rect.top) / rect.height - 0.5;
        heroTarget.x = (nx + 0.5) * 100;
        heroTarget.y = (ny + 0.5) * 100;
        kickHeroGlow();
        tvFrame.style.setProperty('--ry', (nx * 7).toFixed(2) + 'deg');
        tvFrame.style.setProperty('--rx', (-ny * 5).toFixed(2) + 'deg');
      });

      hero.addEventListener('pointerleave', function () {
        tvFrame.style.setProperty('--ry', '0deg');
        tvFrame.style.setProperty('--rx', '0deg');
        heroTarget.x = 76;
        heroTarget.y = 18;
        kickHeroGlow();
      });
    }
    /* 技术栈 3D 堆栈随光标轻微转动 */
    var stackScene = doc.querySelector('.stack-scene');

    if (stackScene) {
      var stackRaf = null;
      var stackCur = { x: 0, y: 0 };
      var stackTarget = { x: 0, y: 0 };

      function applyStackTilt() {
        stackScene.style.setProperty('--tiltx', stackCur.x.toFixed(2) + 'deg');
        stackScene.style.setProperty('--tilty', stackCur.y.toFixed(2) + 'deg');
      }

      function stepStackTilt() {
        var dx = stackTarget.x - stackCur.x;
        var dy = stackTarget.y - stackCur.y;
        if (Math.abs(dx) < 0.03 && Math.abs(dy) < 0.03) {
          stackCur.x = stackTarget.x;
          stackCur.y = stackTarget.y;
          applyStackTilt();
          stackRaf = null;
          return;
        }
        stackCur.x += dx * 0.14;
        stackCur.y += dy * 0.14;
        applyStackTilt();
        stackRaf = requestAnimationFrame(stepStackTilt);
      }

      function kickStackTilt() {
        if (!stackRaf) stackRaf = requestAnimationFrame(stepStackTilt);
      }

      stackScene.addEventListener('pointermove', function (e) {
        var r = stackScene.getBoundingClientRect();
        var nx = (e.clientX - r.left) / r.width - 0.5;
        var ny = (e.clientY - r.top) / r.height - 0.5;
        stackTarget.x = ny * -9;
        stackTarget.y = nx * 10;
        kickStackTilt();
      });

      stackScene.addEventListener('pointerleave', function () {
        stackTarget.x = 0;
        stackTarget.y = 0;
        kickStackTilt();
      });
    }
  }

  /* ---------- 年份 ---------- */
  var year = doc.getElementById('year');
  if (year) year.textContent = String(new Date().getFullYear());
})();
