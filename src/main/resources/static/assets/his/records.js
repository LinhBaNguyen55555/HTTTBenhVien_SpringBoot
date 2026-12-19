// A row may be tall because of another cell or an avatar. Measure the text itself.
(() => {
  const root = document.querySelector('.his-main, .catalog, .his-profile');
  if (!root) return;

  const range = document.createRange();
  const labelSelector = 'td.his-staff-label > span';

  // Measure before justification. For a two-line label, allow only a little
  // extra width beyond the longer line so a few words cannot stretch across the cell.
  function labelWidth(rects, available, fontSize) {
    const longest = Math.max(rects[0].width, rects[1].width);
    return Math.min(100, 100 * (longest + fontSize * 0.25) / available);
  }

  function findWrapped(table, wrapped, widths) {
    for (const cell of table.querySelectorAll('tbody td:not([colspan])')) {
      const walker = document.createTreeWalker(cell, NodeFilter.SHOW_TEXT);
      while (walker.nextNode()) {
        const node = walker.currentNode;
        if (!node.data.trim() || node.parentElement.closest('button, .btn, .badge, select, textarea, script, style')) continue;
        range.selectNodeContents(node);
        const rects = range.getClientRects();
        if (rects.length < 2 || rects[0].top === rects[rects.length - 1].top) continue;
        let block = node.parentElement;
        while (block !== cell && getComputedStyle(block).display === 'inline') block = block.parentElement;
        wrapped.add(block);
        if (rects.length === 2 && block.matches(labelSelector)) {
          const width = block.getBoundingClientRect().width;
          if (width > 0) {
            widths.set(block, labelWidth(rects, width, parseFloat(getComputedStyle(block).fontSize)));
          }
        }
      }
    }
  }

  let scheduled = false;
  const observed = new Set();
  const sizes = new ResizeObserver(schedule);
  function schedule() {
    if (scheduled) return;
    scheduled = true;
    requestAnimationFrame(() => {
      scheduled = false;
      const wrapped = new Set();
      const widths = new Map();
      // Reset only these labels in one batch. No intermediate layout is painted.
      for (const label of root.querySelectorAll(labelSelector)) {
        label.style.removeProperty('--label-width');
        label.classList.remove('his-wrapped');
      }
      for (const table of observed) {
        if (!root.contains(table)) {
          sizes.unobserve(table);
          observed.delete(table);
        }
      }
      for (const table of root.querySelectorAll('table')) {
        if (!observed.has(table)) {
          sizes.observe(table);
          observed.add(table);
        }
        if (table.offsetWidth) findWrapped(table, wrapped, widths);
      }
      // Apply changes after all layout reads, including rows redrawn by DataTables.
      root.querySelectorAll('.his-wrapped').forEach(block => {
        if (!wrapped.has(block)) block.classList.remove('his-wrapped');
      });
      widths.forEach((width, block) => block.style.setProperty('--label-width', width + '%'));
      wrapped.forEach(block => block.classList.add('his-wrapped'));
    });
  }
  new MutationObserver(records => {
    if (records.some(change => change.target.parentElement?.closest('table') ||
        [...change.addedNodes].some(node => node.matches?.('table') || node.querySelector?.('table')))) schedule();
  }).observe(root, {subtree:true, childList:true, characterData:true});
  window.addEventListener('resize', schedule, {passive: true});
  document.fonts.ready.then(schedule);
  schedule();
})();
