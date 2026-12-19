function setupWorkspaceTables(selector, direction) {
    $(selector).each(function () {
        // Keep the original empty-state row. DataTables cannot handle colspan in tbody.
        if (this.querySelector('tbody td[colspan]') || $.fn.dataTable.isDataTable(this)) return;
        $(this).DataTable({
            language: {
                search: "Tìm kiếm:", lengthMenu: "Xem _MENU_ mục",
                info: "Đang xem _START_ đến _END_ trong tổng số _TOTAL_ mục",
                infoEmpty: "Chưa có dữ liệu", infoFiltered: "(lọc từ _MAX_ mục)",
                zeroRecords: "Không tìm thấy dòng nào phù hợp", emptyTable: "Chưa có lượt nào trong danh sách này.",
                paginate: {first:"Đầu", last:"Cuối", next:"Tiếp", previous:"Trước"}
            },
            columnDefs: [{targets: Array.from(this.tHead.rows[0].cells)
                .map((cell,i) => /Thao tác|Nhập kết quả/.test(cell.textContent) ? i : -1).filter(i => i >= 0),
                orderable:false, searchable:false}],
            order: [[0, direction]]
        });
    });
    $('a[data-toggle="tab"]').on('shown.bs.tab', function () {
        $.fn.dataTable.tables({visible:true, api:true}).columns.adjust();
    });
}
