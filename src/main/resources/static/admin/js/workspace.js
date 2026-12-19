(() => {
  'use strict';
  const $ = selector => document.querySelector(selector);
  const {body} = document;
  // Run synchronously at the end of the rail, before the main content is laid out.
  const rail = $('.his-rail');
  const menu = $('.his-menu');
  const mobile = matchMedia('(max-width: 991px)');
  const current = menu.querySelector('.active a');
  current?.setAttribute('aria-current', 'page');
  const scroller = menu.parentElement;
  let slide;
  const sections = [...menu.querySelectorAll('.his-section')];
  const key = 'his.menu.' + menu.dataset.role;
  let saved = {};
  try { saved = JSON.parse(sessionStorage.getItem(key)) || {}; } catch { /* Session storage is optional. */ }
  const collapsed = new Set(Array.isArray(saved.closed) ? saved.closed : []);
  const selectedGroup = current?.closest('.his-links');
  if (selectedGroup) collapsed.delete(selectedGroup.id);

  function renderSections() {
    slide?.cancel();
    const iconsOnly = !mobile.matches && body.classList.contains('his-folded');
    sections.forEach(button => {
      const panel = button.nextElementSibling;
      const open = iconsOnly || !collapsed.has(panel.id);
      button.setAttribute('aria-expanded', String(open));
      panel.inert = !open;
    });
  }
  // Carry just the highlight position across normal, same-tab menu navigations.
  const reducedMotion = matchMedia('(prefers-reduced-motion: reduce)');
  let departure;
  menu.addEventListener('click', event => {
    departure = undefined;
    const link = event.target.closest('a.nav-link');
    if (!link || !current || link === current || selectedGroup?.inert || mobile.matches ||
        reducedMotion.matches || event.defaultPrevented || event.button !== 0 ||
        event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;
    const origin = scroller.querySelector('.his-selection') || current;
    departure = {
      to: link.pathname,
      y: origin.getBoundingClientRect().top - scroller.getBoundingClientRect().top
    };
  });

  function moveSelection() {
    if (!current || saved.departure?.to !== current.pathname || !Number.isFinite(saved.departure.y) ||
        mobile.matches || reducedMotion.matches || !Element.prototype.animate) return;
    const viewport = scroller.getBoundingClientRect();
    const row = current.getBoundingClientRect();
    const y = row.top - viewport.top;
    const start = Math.max(0, Math.min(saved.departure.y, viewport.height - row.height));
    const delta = start - y;
    if (Math.abs(delta) < 1) return;

    // Keep the moving background outside the clipped groups and out of document flow.
    const marker = document.createElement('span');
    marker.className = 'his-selection';
    marker.setAttribute('aria-hidden', 'true');
    Object.assign(marker.style, {
      left: (row.left - viewport.left) + 'px', top: (scroller.scrollTop + y) + 'px',
      width: row.width + 'px', height: row.height + 'px'
    });
    scroller.prepend(marker);
    slide = marker.animate([
      {transform: 'translateY(' + delta + 'px)'}, {transform: 'translateY(0)'}
    ], {
      duration: Math.min(290, 185 + Math.abs(delta) * .22),
      easing: 'cubic-bezier(.22,.72,.18,1)', fill: 'both'
    });
    slide.onfinish = slide.oncancel = () => {
      marker.remove();
      slide = undefined;
    };
  }

  function rememberMenu() {
    try {
      sessionStorage.setItem(key, JSON.stringify({closed:[...collapsed], top:scroller.scrollTop, departure}));
    } catch { /* Keep navigation working without storage. */ }
  }
  window.addEventListener('pagehide', () => {
    rememberMenu();
    departure = undefined;
    slide?.cancel();
  });
  window.addEventListener('resize', () => slide?.cancel());
  reducedMotion.addEventListener('change', () => slide?.cancel());
  sections.forEach(button => button.addEventListener('click', () => {
    const id = button.getAttribute('aria-controls');
    if (collapsed.has(id)) collapsed.delete(id); else collapsed.add(id);
    renderSections();
  }));

  // Adjust only the navigation pane, never the surrounding document.
  function revealCurrent() {
    if (!current || selectedGroup?.inert) return;
    const viewport = scroller.getBoundingClientRect();
    const row = current.getBoundingClientRect();
    if (row.top < viewport.top) scroller.scrollTop += row.top - viewport.top;
    else if (row.bottom > viewport.bottom) scroller.scrollTop += row.bottom - viewport.bottom;
  }
  function syncMenu(savedTop) {
    menu.classList.remove('is-ready');
    renderSections();
    if (Number.isFinite(savedTop)) scroller.scrollTop = savedTop;
    revealCurrent();
    requestAnimationFrame(() => menu.classList.add('is-ready'));
  }

  function fold(compact) {
    body.classList.toggle('his-folded', compact);
    $('#foldMenu').setAttribute('aria-expanded', String(!compact));
    $('#foldMenu').title = compact ? 'Mở rộng menu' : 'Thu gọn menu';
    $('#foldMenu').setAttribute('aria-label', $('#foldMenu').title);
  }
  try { fold(localStorage.getItem('his.compact') === 'true'); } catch { fold(false); }
  syncMenu(saved.top);
  moveSelection();
  $('#foldMenu').onclick = () => {
    const compact = !body.classList.contains('his-folded');
    fold(compact);
    try { localStorage.setItem('his.compact', String(compact)); } catch { /* Storage is optional. */ }
    syncMenu();
  };

  // The header, dialog and page scripts follow the rail in the document.
  document.addEventListener('DOMContentLoaded', () => {
    const names = $('#userDropdown strong').textContent.trim().split(/\s+/);
    if (names[0]) $('.his-initials').textContent = names.slice(-2).map(word => word[0]).join('').toUpperCase();
    const now = new Date();
    $('.his-today span').textContent = now.toLocaleDateString('vi-VN', {weekday:'long', day:'2-digit', month:'2-digit', year:'numeric'});

    function drawer(open) {
      body.classList.toggle('his-open', open);
      rail.inert = mobile.matches && !open;
      $('#content-wrapper').inert = open;
      $('.his-mask').hidden = !open;
      $('#openMenu').setAttribute('aria-expanded', String(open));
      if (open) {
        revealCurrent();
        $('#closeMenu').focus({preventScroll:true});
      } else if (mobile.matches) $('#openMenu').focus({preventScroll:true});
    }
    $('#openMenu').onclick = () => drawer(true);
    $('.his-mask').onclick = $('#closeMenu').onclick = () => drawer(false);
    rail.inert = mobile.matches;
    mobile.addEventListener('change', () => {
      drawer(false);
      syncMenu();
    });

    // Restrict shortcuts to links rendered by the server for this user's role.
    const search = $('#hisSearch');
    const query = $('#hisSearch input');
    const results = $('#hisSearch nav');
    const normalize = value => value.toLowerCase().normalize('NFD').replace(/\p{M}/gu,'').replaceAll('đ','d').trim();
    const shortcuts = [...menu.querySelectorAll('a')].map(link => link.cloneNode(true));
    results.append(...shortcuts);
    const visible = () => shortcuts.filter(item => !item.hidden);
    query.oninput = () => {
      const text = normalize(query.value);
      shortcuts.forEach(link => link.hidden = !normalize(link.textContent).includes(text));
      $('#hisSearch p').hidden = visible().length > 0;
    };
    $('.his-find').onclick = () => {
      if (body.classList.contains('his-open')) drawer(false);
      query.value = '';
      query.oninput();
      search.showModal();
      results.scrollTop = 0;
      query.focus();
      if (window.gsap && !matchMedia('(prefers-reduced-motion: reduce)').matches) gsap.fromTo(search, {y:-12,opacity:.5}, {y:0,opacity:1,duration:.18,clearProps:'transform,opacity',overwrite:true});
    };
    $('#hisSearch button').onclick = () => search.close();
    search.onclick = event => { if (event.target === search) search.close(); };
    document.addEventListener('keydown', event => {
      if (event.key === 'Escape' && body.classList.contains('his-open')) drawer(false);
      if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'k' && !body.classList.contains('modal-open')) {
        event.preventDefault();
        if (search.open) search.close(); else $('.his-find').click();
      }
    });
    search.addEventListener('keydown', event => {
      if (event.key === 'Enter' && event.target === query) {
        event.preventDefault();
        visible()[0]?.click();
      }
      if (['ArrowDown','ArrowUp'].includes(event.key)) {
        event.preventDefault();
        const items = visible();
        const index = items.indexOf(document.activeElement);
        const next = index + (event.key === 'ArrowDown' ? 1 : -1);
        (items[next < -1 ? items.length-1 : next] || query).focus();
      }
    });

    // Only change decorative icons. Preserve the surrounding form, button and its events.
    const glyphs = {
      'concierge-bell':'concierge-bell', 'cash-register':'wallet', microscope:'microscope', 'file-medical':'clipboard-plus',
      'hospital-user':'users-round', coins:'hand-coins', receipt:'receipt-text', 'times-circle':'circle-x',
      'chart-bar':'chart-column', bolt:'activity','calendar-plus':'calendar-plus','file-invoice':'receipt-text','clipboard-list':'clipboard-list',
      edit:'pencil', 'pencil-alt':'pencil', trash:'trash-2', 'trash-alt':'trash-2', eye:'eye', plus:'plus', search:'search',
      'plus-circle':'plus', list:'list', 'list-ul':'list', 'arrow-left':'arrow-left', 'arrow-right':'arrow-right', save:'check',
      'file-prescription':'file-pen-line', 'hourglass-half':'clock-3', 'check-double':'circle-check', 'check-circle':'circle-check',
      'calendar-alt':'calendar-days', 'calendar-day':'calendar-check', calendar:'calendar-days', clock:'clock-3', 'user-md':'stethoscope',
      'notes-medical':'clipboard-plus', 'book-medical':'book-open', 'clipboard-check':'clipboard-check', stethoscope:'stethoscope',
      'user-injured':'user-round', 'user-check':'user-round-check', users:'users', 'users-cog':'user-round-cog', user:'user-round',
      'user-plus':'user-round', 'user-nurse':'contact-round', 'id-card':'contact-round', 'file-invoice-dollar':'receipt-text',
      'hospital-alt':'hospital', hospital:'hospital', 'door-open':'door-open', bed:'bed', pills:'pill', capsules:'pill',
      'prescription-bottle-alt':'pill-bottle', vials:'flask-conical', vial:'flask-conical', 'flask':'flask-conical',
      boxes:'package', box:'package', wallet:'wallet', heartbeat:'heart-pulse', 'chart-line':'chart-no-axes-combined',
      'chart-pie':'chart-column', 'money-bill-wave':'hand-coins', 'envelope':'mail', 'newspaper':'newspaper'
    };
    const ns = 'http://www.w3.org/2000/svg';
    function useImageFallback(img) {
      const fallback = document.createElement('span');
      fallback.className = img.className;
      fallback.classList.add('his-image-fallback');
      fallback.setAttribute('aria-hidden', 'true');
      const icon = document.createElement('i');
      icon.className = img.matches('.avatar-circle') ? 'fas fa-user' : 'fas fa-pills';
      fallback.append(icon);
      img.replaceWith(fallback);
    }
    function decorate(root) {
      root.querySelectorAll('img.medicine-img, img.medicine-img-lg, .table img.avatar-circle').forEach(img => {
        if (img.complete && !img.naturalWidth) useImageFallback(img);
      });
      root.querySelectorAll('.card-header-ajax button .fa-search').forEach(icon => icon.closest('button').setAttribute('aria-label','Tìm kiếm'));
      root.querySelectorAll([
        'h1.h3 > i', 'h3.font-weight-bold > i', '.quick-action-btn i', '.stat-icon i', '.icon-box i',
        '.stat-card .col-auto i', '[class*="stat-card-"] .col-auto i', '.card-header-ajax > span i',
        '.card-header-premium h6 i', '.nav-tabs i', '.btn-action i', '.btn-action-group i',
        '.btn-group-ajax i', '.btn-gradient i', '.card-header-ajax .btn i'
      ].join(',')).forEach(icon => {
        const name = [...icon.classList].find(cls => cls.startsWith('fa-') && glyphs[cls.slice(3)]);
        if (!name || icon.id || icon.classList.contains('fa-spin')) return;
        const svg = document.createElementNS(ns,'svg');
        const use = document.createElementNS(ns,'use');
        use.setAttribute('href', '/assets/his/icons.svg#' + glyphs[name.slice(3)]);
        svg.append(use);
        svg.setAttribute('aria-hidden','true');
        svg.classList.add('his-icon');
        for (const cls of icon.classList) if (/^m[lr]-/.test(cls)) svg.classList.add(cls);
        icon.replaceWith(svg);
      });
    }
    $('.his-main').addEventListener('error', event => {
      if (event.target.matches('img.medicine-img, img.medicine-img-lg, .table img.avatar-circle')) {
        useImageFallback(event.target);
      }
    }, true);
    decorate($('.his-main'));
    if (window.jQuery) {
      jQuery(document).on('ajaxComplete', () => decorate($('.his-main')));
    }
  }, {once:true});
})();
