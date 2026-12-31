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

  /* ---------- 顶部导航滚动态 ---------- */
  var nav = doc.getElementById('nav');

  function onScroll() {
    if (!nav) return;
    nav.classList.toggle('scrolled', window.scrollY > 8);
  }

  window.addEventListener('scroll', onScroll, { passive: true });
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

  /* ---------- 滚动出现动画 ---------- */
  var reveals = Array.prototype.slice.call(doc.querySelectorAll('.reveal'));

  if ('IntersectionObserver' in window) {
    var io = new IntersectionObserver(function (entries) {
      entries.forEach(function (entry) {
        if (entry.isIntersecting) {
          entry.target.classList.add('is-visible');
          io.unobserve(entry.target);
        }
      });
    }, { threshold: 0.12, rootMargin: '0px 0px -6% 0px' });

    reveals.forEach(function (el) {
      io.observe(el);
    });
  } else {
    reveals.forEach(function (el) {
      el.classList.add('is-visible');
    });
  }

  /* ---------- 年份 ---------- */
  var year = doc.getElementById('year');
  if (year) year.textContent = String(new Date().getFullYear());
})();
