package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.catalog.*;
import com.benhvien.htttbenhvien.service.StockCatalogService;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

abstract class StockCatalogController extends CatalogCrudController {
    protected final StockCatalogService inventory;
    private final Catalog catalog;

    StockCatalogController(Catalog catalog,String screen,CatalogStore store,StockCatalogService inventory) {
        super(catalog,store,screen);
        this.catalog=catalog;
        this.inventory=inventory;
    }

    @GetMapping({"","/","/Index"})
    String index(@RequestParam(defaultValue="") String searchString,@RequestParam(defaultValue="") String stockFilter,Model model) {
        var page=inventory.stock(catalog, searchString, stockFilter);
        model.addAttribute("rows",page.rows());
        model.addAttribute("activeCount", page.activeCount());
        model.addAttribute("outCount", page.outCount());
        model.addAttribute("lowCount", page.lowCount());
        model.addAttribute("searchString",searchString);
        model.addAttribute("stockFilter",stockFilter);
        return view("Index");
    }

    @Override void details(String id,Model model) {
        var expiry = inventory.stockDetails(catalog, id);
        model.addAttribute("expiryText",expiry.expiryText());
        model.addAttribute("expired",expiry.expired());
    }
}
