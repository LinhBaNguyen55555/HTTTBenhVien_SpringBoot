package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.catalog.*;
import com.benhvien.htttbenhvien.repository.StockRepository;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

abstract class StockCatalogController extends CatalogCrudController {
    protected final StockRepository repository;
    private final Catalog catalog;

    StockCatalogController(Catalog catalog,String screen,CatalogStore store,StockRepository repository) {
        super(catalog,store,screen);
        this.catalog=catalog;
        this.repository=repository;
    }

    @GetMapping({"","/","/Index"})
    String index(@RequestParam(defaultValue="") String searchString,@RequestParam(defaultValue="") String stockFilter,Model model) {
        var rows=repository.stock(catalog, searchString, stockFilter);
        model.addAttribute("rows",rows);
        model.addAttribute("activeCount", rows.isEmpty() ? 0 : rows.getFirst().activeCount());
        model.addAttribute("outCount", rows.isEmpty() ? 0 : rows.getFirst().outCount());
        model.addAttribute("lowCount", rows.isEmpty() ? 0 : rows.getFirst().lowCount());
        model.addAttribute("searchString",searchString);
        model.addAttribute("stockFilter",stockFilter);
        return view("Index");
    }

    @Override void details(String id,Model model) {
        model.addAllAttributes(repository.stockDetails(catalog, id));
    }
}
