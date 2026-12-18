(() => {
    const board = document.querySelector('.er-board');
    const rows = [...board.querySelectorAll('.er-case')];
    const filters = [...board.querySelectorAll('.er-filters button')];
    const input = board.querySelector('#er-query');
    const empty = board.querySelector('.er-empty');
    const clear = board.querySelector('#er-clear');
    const normalize = value => value.toLowerCase().normalize('NFD').replace(/\p{M}/gu, '').replace(/đ/g, 'd');
    const names = rows.map(row => normalize(row.querySelector('h3').textContent + ' ' +
        row.querySelector('.er-patient span').textContent.split('·')[0]));
    let level = '0';

    function filter() {
        const query = normalize(input?.value.trim() || '');
        let count = 0;
        rows.forEach((row, index) => {
            row.hidden = (level !== '0' && row.dataset.level !== level) || !names[index].includes(query);
            if (!row.hidden) count++;
        });
        filters.forEach(button => button.setAttribute('aria-pressed', button.dataset.level === level));
        empty.hidden = count > 0;
        if (empty.hidden) return;
        const filtered = level !== '0' || query !== '';
        empty.querySelector('h3').textContent = query ? 'Không tìm thấy bệnh nhân' :
            level === '0' ? 'Chưa có ca cấp cứu' : 'Chưa có ca ở mức ' + level;
        empty.querySelector('p').textContent = filtered ? 'Thử chọn mức khác hoặc xóa bộ lọc.' :
            'Ca mới sẽ xuất hiện ở đây sau khi tiếp nhận.';
        clear.hidden = !filtered;
    }

    filters.forEach(button => button.addEventListener('click', () => {
        level = button.dataset.level;
        filter();
    }));
    input?.addEventListener('input', filter);
    clear.addEventListener('click', () => {
        if (input) input.value = '';
        filters[0].click();
        filters[0].focus();
    });

    const limits = {1: 2, 2: 10, 3: 30, 4: 60};
    const timers = rows.map(row => row.querySelector('.wait-badge'));
    function updateTimers() {
        const now = Date.now();
        timers.forEach(timer => {
            const minutes = Math.max(0, Math.floor((now - Date.parse(timer.dataset.triageTime)) / 60000));
            const display = timer.querySelector('.timer-span');
            const hours = Math.floor(minutes / 60);
            const text = !Number.isFinite(minutes) ? 'Chưa rõ thời gian' :
                (hours ? hours + ' giờ ' : '') + minutes % 60 + ' phút';
            if (display.textContent !== text) display.textContent = text;
            const late = minutes > limits[timer.dataset.triageLevel];
            if (timer.classList.contains('over-limit') !== late) {
                timer.classList.toggle('over-limit', late);
                timer.querySelector('i').className = late ? 'fas fa-exclamation-triangle' : 'far fa-clock';
            }
        });
    }
    if (timers.length) {
        updateTimers();
        setInterval(updateTimers, 1000);
    }
})();
