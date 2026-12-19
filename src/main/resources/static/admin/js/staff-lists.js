/* Only whole, server-rendered catalog lists are paged here. The live queues use their own DataTables. */
(() => {
    'use strict';
    const compare = new Intl.Collator('vi', {numeric:true, sensitivity:'base'});
    function element(tag, css, text) {
        const node = document.createElement(tag);
        node.className = css;
        if (text) node.textContent = text;
        if (tag === 'button') node.type = 'button';
        return node;
    }
    function picker(label, choices) {
        const select = element('select','form-control form-control-sm');
        select.setAttribute('aria-label', label);
        choices.forEach(([value, text]) => select.add(new Option(text, value)));
        return select;
    }
    function key(cell) {
        const value = cell.textContent;
        const date = value.match(/(\d{2})\/(\d{2})\/(\d{4})/);
        if (date) return date[3] + date[2] + date[1];
        return value.trim().replace(/(\d)[.,](?=\d{3}\b)/g,'$1');
    }
    function setUp(table) {
        const box = table.closest('.table-responsive');
        if (!box || !table.tHead || table.tHead.rows.length !== 1 || table.tBodies.length !== 1) return;
        const section = table.tBodies[0];
        const rows = Array.from(section.rows);
        const headers = Array.from(table.tHead.rows[0].cells);
        if (!rows.length || rows.some(row => row.cells.length !== headers.length || row.querySelector('[colspan],[rowspan]'))) return;
        const panel = table.closest('.card-ajax');
        const caption = panel?.querySelector('.card-header > span:first-child');
        const title = document.querySelector('#workArea h1');
        if (caption && title && caption.textContent.trim().toLowerCase() === title.textContent.trim().toLowerCase())
            caption.textContent = 'Kết quả';
        table.classList.add('staff-table');
        const pages = element('div','grid-pages');
        const info = element('span','');
        info.setAttribute('aria-live','polite');
        const sizes = picker('Số dòng mỗi trang', [10,20,50,100].map(n => [n,n+' dòng']));
        const back = element('button','', 'Trước');
        const next = element('button','', 'Sau');
        const count = element('span','grid-count');
        pages.append(info);
        if (rows.length > 10) pages.append(sizes, back, count, next);
        box.after(pages);
        let page = 0, filtered = rows.slice(), filter = () => true;
        let mapMode = false;
        const remember = () => {
            history.replaceState({...history.state, gridPage:page, gridSize:sizes.value},'');
        };
        function draw() {
            const size = Number(sizes.value);
            filtered = rows.filter(filter);
            const total = Math.ceil(filtered.length / size);
            page = Math.min(Math.max(0,total - 1),Math.max(0,page));
            const start = size * page, end = Math.min(start + size, filtered.length);
            const visible = new Set(filtered.slice(start,end));
            const included = new Set(filtered);
            if (caption?.textContent.startsWith('Kết quả')) caption.textContent = 'Kết quả (' + filtered.length + ')';
            for (const row of rows) {
                row.hidden = !visible.has(row);
                row.toggleAttribute('data-off-page', row.hidden && included.has(row));
            }
            info.textContent = filtered.length ? (start+1) + '–' + end + ' / ' + filtered.length + ' kết quả' : 'Không có kết quả phù hợp';
            back.disabled = page === 0;
            next.disabled = page + 1 >= total;
            count.textContent = (total ? page + 1 : 0) + ' / ' + total;
            remember();
        }
        back.onclick = () => { page--; draw(); panel?.scrollIntoView({block:'start'}); };
        next.onclick = () => { page++; draw(); panel?.scrollIntoView({block:'start'}); };
        sizes.onchange = () => { page = 0; draw(); };
        headers.forEach((th, index) => {
            const label = th.textContent.trim();
            if (!label || /Thao tác|Hành động|Tùy chọn|Chức năng|^Ảnh$/.test(label) || th.querySelector('input,a,button')) return;
            const button = element('button','sort-column',label);
            button.title = 'Sắp xếp theo ' + label.toLowerCase();
            th.replaceChildren(button);
            button.onclick = () => {
                const desc = th.getAttribute('aria-sort') === 'ascending';
                headers.forEach(cell => cell.removeAttribute('aria-sort'));
                th.setAttribute('aria-sort',desc ? 'descending' : 'ascending');
                const values = new Map(rows.map(row => [row,key(row.cells[index])]));
                rows.sort((a,b) => (desc ? -1 : 1)*compare.compare(values.get(a), values.get(b)));
                const fragment = document.createDocumentFragment();
                rows.forEach(row => fragment.append(row));
                section.append(fragment);
                page = 0;
                draw();
            };
        });
        if (document.body.dataset.module === 'Bed') {
            const options = (name,label) => [['', label], ...Array.from(new Set(rows.map(r=>r.dataset[name]).filter(Boolean)))
                    .sort(compare.compare).map(value => [value, value])];
            const ward = picker('Khoa', options('ward','Tất cả khoa'));
            const room = picker('Phòng', options('room','Tất cả phòng'));
            const used = picker('Tình trạng giường',[['','Tất cả trạng thái'],['false','Trống'],['true','Có bệnh nhân']]);
            const layout = element('button','btn btn-outline-secondary btn-sm','Xem dạng thẻ');
            const filters = element('div','bed-filters');
            filters.append(ward,room,used,layout);
            box.before(filters);
            filter = row => (!ward.value || row.dataset.ward === ward.value) && (!room.value || row.dataset.room === room.value)
                && (!used.value || row.dataset.used === used.value);
            filters.onchange = () => { page = 0; draw(); };
            layout.onclick = () => {
                mapMode = !mapMode;
                table.classList.toggle('bed-tiles',mapMode);
                layout.textContent = mapMode ? 'Xem dạng bảng' : 'Xem dạng thẻ';
            };
        }
        if (history.state?.gridPage >= 0) {
            page = history.state.gridPage;
            sizes.value = history.state.gridSize;
        }
        draw();
    }
    document.querySelectorAll('#workArea .card-ajax table.table-ajax:not(.dataTable)').forEach(setUp);
})();
