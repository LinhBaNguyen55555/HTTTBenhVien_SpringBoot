function setupWorkspaceTables(selector, direction) {
    $(selector).each(function () {
        // Keep the original empty-state row. DataTables cannot handle colspan in tbody.
        if (this.querySelector('tbody td[colspan]') || $.fn.dataTable.isDataTable(this)) return;
        $(this).DataTable({
            language: {
                search: "Tìm kiếm:", lengthMenu: "Xem _MENU_ mục",
                info: "Đang xem _START_ đến _END_ trong tổng số _TOTAL_ mục",
                infoEmpty: "Chưa có dữ liệu", infoFiltered: "(lọc từ _MAX_ mục)",
                zeroRecords: "Không tìm thấy dòng nào phù hợp", emptyTable: "Không có dữ liệu trong bảng",
                paginate: {first:"Đầu", last:"Cuối", next:"Tiếp", previous:"Trước"}
            },
            order: [[0, direction]]
        });
    });
    $('a[data-toggle="tab"]').on('shown.bs.tab', function () {
        $.fn.dataTable.tables({visible:true, api:true}).columns.adjust();
    });
}
