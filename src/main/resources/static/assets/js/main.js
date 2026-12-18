/**
* Template Name: Clinic
* Template URL: https://bootstrapmade.com/clinic-bootstrap-template/
* Updated: Jul 23 2025 with Bootstrap v5.3.7
* Author: BootstrapMade.com
* License: https://bootstrapmade.com/license/
*/

(function() {
  "use strict";

  /**
   * Apply .scrolled class to the body as the page is scrolled down
   */
  function toggleScrolled() {
    const selectBody = document.querySelector('body');
    const selectHeader = document.querySelector('#header');
    if (!selectHeader.classList.contains('scroll-up-sticky') && !selectHeader.classList.contains('sticky-top') && !selectHeader.classList.contains('fixed-top')) return;
    window.scrollY > 100 ? selectBody.classList.add('scrolled') : selectBody.classList.remove('scrolled');
  }

  document.addEventListener('scroll', toggleScrolled);
  window.addEventListener('load', toggleScrolled);

  const nav = document.getElementById('navmenu');
  const toggle = nav?.querySelector('.mobile-nav-toggle');
  const desktop = window.matchMedia('(min-width: 1200px)');
  if (toggle) {
    const submenus = nav.querySelectorAll('.submenu-toggle');
    let hovered = null;
    const setSubmenu = active => {
      hovered = null;
      submenus.forEach(button => button.setAttribute('aria-expanded', button === active));
    };
    const setMenu = open => {
      document.body.classList.toggle('mobile-nav-active', open);
      toggle.classList.toggle('bi-list', !open);
      toggle.classList.toggle('bi-x-lg', open);
      toggle.setAttribute('aria-expanded', open);
      setSubmenu(null);
    };
    toggle.addEventListener('click', () => setMenu(toggle.getAttribute('aria-expanded') !== 'true'));
    for (const button of submenus) {
      const item = button.parentElement;
      item.addEventListener('pointerenter', event => {
        if (desktop.matches && event.pointerType === 'mouse') {
          setSubmenu(button);
          hovered = button;
        }
      });
      item.addEventListener('pointerleave', event => {
        if (desktop.matches && event.pointerType === 'mouse' && !item.contains(document.activeElement)) setSubmenu(null);
      });
      button.addEventListener('click', () => {
        const close = hovered !== button && button.getAttribute('aria-expanded') === 'true';
        setSubmenu(close ? null : button);
      });
    }
    const route = path => path.replace(/\/Index\/?$/i, '').replace(/^\/Home$/i, '/');
    const current = route(location.pathname).replace(/^\/tin-tuc\//, '/News/');
    nav.querySelectorAll('a').forEach(link => {
      if (link.origin === location.origin && link.getAttribute('href') !== '#') {
        const path = route(link.pathname);
        if (current === path) link.setAttribute('aria-current', 'page');
        if (current === path || current.startsWith(path + '/')) link.closest('.site-links > li').classList.add('is-current');
      }
      link.addEventListener('click', () => setMenu(false));
    });
    document.addEventListener('click', event => {
      if (!nav.contains(event.target)) setMenu(false);
    });
    nav.addEventListener('focusout', event => {
      if (event.relatedTarget && !nav.contains(event.relatedTarget)) setMenu(false);
    });
    document.addEventListener('keydown', event => {
      if (event.key !== 'Escape') return;
      const expanded = nav.querySelector('.submenu-toggle[aria-expanded="true"]');
      if (expanded) {
        setSubmenu(null);
        expanded.focus();
      } else if (document.body.classList.contains('mobile-nav-active')) {
        setMenu(false);
        toggle.focus();
      }
    });
    desktop.addEventListener('change', () => setMenu(false));
  }

  const categories = document.querySelector('.news-categories');
  if (categories) {
    const tabs = categories.querySelector('.filter-tabs');
    const [previous, next] = categories.querySelectorAll('.category-scroll');
    const updateArrows = () => {
      previous.disabled = tabs.scrollLeft <= 1;
      next.disabled = tabs.scrollLeft + tabs.clientWidth >= tabs.scrollWidth - 1;
    };
    const fitCategories = () => {
      previous.hidden = next.hidden = tabs.scrollWidth <= categories.clientWidth + 1;
      const active = tabs.querySelector('.active');
      if (active && !previous.hidden) {
        const delta = active.getBoundingClientRect().left - tabs.getBoundingClientRect().left;
        if (delta < 0 || delta + active.offsetWidth > tabs.clientWidth) tabs.scrollLeft += delta;
      }
      updateArrows();
    };
    const move = direction => tabs.scrollBy({left: direction * tabs.clientWidth * .8,
      behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth'});
    previous.addEventListener('click', () => move(-1));
    next.addEventListener('click', () => move(1));
    tabs.addEventListener('scroll', updateArrows, {passive: true});
    new ResizeObserver(fitCategories).observe(categories);
    document.fonts.ready.then(fitCategories);
  }

  const copyArticle = document.querySelector('.article-share-bar .share-copy');
  copyArticle?.addEventListener('click', async () => {
    const link = location.origin + location.pathname;
    try {
      await navigator.clipboard.writeText(link);
      document.getElementById('share-result').textContent = 'Đã sao chép liên kết.';
    } catch {
      window.prompt('Sao chép liên kết bài viết', link);
    }
  });

  // Lọc danh sách tại chỗ. Luôn giữ đầy đủ dữ liệu khi JavaScript bị tắt.
  const directory = document.querySelector('[data-directory]');
  if (directory) {
    const normalize = value => value.toLocaleLowerCase('vi').normalize('NFD')
      .replace(/[\u0300-\u036f]/g, '').replaceAll('đ', 'd').replace(/\s+/g, ' ').trim();
    const results = Array.from(directory.querySelectorAll('[data-result]'), element => ({
      element, text: normalize(element.dataset.search), group: element.dataset.group
    }));
    const input = directory.querySelector('input[type=search]');
    const select = directory.querySelector('select');
    const tabs = directory.querySelectorAll('[data-filter]');
    const clear = directory.querySelector('[data-clear]');
    const status = directory.querySelector('[role=status]');
    const empty = directory.querySelector('.care-empty');
    let group = '';

    if (select) {
      const groups = new Set(results.map(result => result.group).filter(Boolean));
      [...groups].sort((a, b) => a.localeCompare(b, 'vi')).forEach(name => select.add(new Option(name, name)));
      group = select.value;
    }
    function showMatches() {
      const query = normalize(input.value);
      let count = 0;
      for (const result of results) {
        const match = (!group || group === result.group) && result.text.includes(query);
        result.element.hidden = !match;
        if (match) count++;
      }
      tabs.forEach(tab => tab.setAttribute('aria-pressed', tab.dataset.filter === group));
      clear.hidden = !group && !input.value;
      empty.hidden = count > 0;
      status.textContent = count + ' kết quả';
    }
    input.addEventListener('input', showMatches);
    select?.addEventListener('change', () => { group = select.value; showMatches(); });
    tabs.forEach(tab => tab.addEventListener('click', () => { group = tab.dataset.filter; showMatches(); }));
    clear.addEventListener('click', () => {
      group = '';
      if (select) select.value = '';
      input.value = '';
      showMatches();
      input.focus();
    });
    directory.querySelector('.care-filters').hidden = false;
    directory.querySelector('.result-line').hidden = false;
    showMatches();
  }

  document.querySelectorAll('.auth-card input[type=password]').forEach(field => {
    const button = document.createElement('button');
    const label = field.labels[0].textContent.toLocaleLowerCase('vi');
    button.type = 'button';
    button.setAttribute('aria-controls', field.id);
    function update() {
      const visible = field.type === 'text';
      button.className = 'password-toggle bi ' + (visible ? 'bi-eye-slash' : 'bi-eye');
      button.setAttribute('aria-label', (visible ? 'Ẩn ' : 'Hiện ') + label);
    }
    button.addEventListener('click', () => {
      field.type = field.type === 'text' ? 'password' : 'text';
      update();
    });
    update();
    field.classList.add('password-field');
    field.parentElement.append(button);
  });

  /**
   * Scroll top button
   */
  let scrollTop = document.querySelector('.scroll-top');

  function toggleScrollTop() {
    if (scrollTop) {
      window.scrollY > 100 ? scrollTop.classList.add('active') : scrollTop.classList.remove('active');
    }
  }
  scrollTop.addEventListener('click', (e) => {
    e.preventDefault();
    window.scrollTo({
      top: 0,
      behavior: 'smooth'
    });
  });

  window.addEventListener('load', toggleScrollTop);
  document.addEventListener('scroll', toggleScrollTop);

  /**
   * Animation on scroll function and init
   */
  function aosInit() {
    AOS.init({
      duration: 350,
      disable: window.matchMedia('(prefers-reduced-motion: reduce)').matches,
      easing: 'ease-in-out',
      once: true,
      mirror: false
    });
  }
  window.addEventListener('load', aosInit);

  /**
   * Initiate glightbox
   */
  const glightbox = GLightbox({
    selector: '.glightbox'
  });

  /**
   * Initiate Pure Counter
   */
  new PureCounter();

  /**
   * Init swiper sliders
   */
  function initSwiper() {
    document.querySelectorAll(".init-swiper").forEach(function(swiperElement) {
      let config = JSON.parse(
        swiperElement.querySelector(".swiper-config").innerHTML.trim()
      );

      if (swiperElement.classList.contains("swiper-tab")) {
        initSwiperWithCustomPagination(swiperElement, config);
      } else {
        new Swiper(swiperElement, config);
      }
    });
  }

  window.addEventListener("load", initSwiper);

  /**
   * Frequently Asked Questions Toggle
   */
  document.querySelectorAll('.faq-item h3, .faq-item .faq-toggle, .faq-item .faq-header').forEach((faqItem) => {
    faqItem.addEventListener('click', () => {
      faqItem.parentNode.classList.toggle('faq-active');
    });
  });

})();
