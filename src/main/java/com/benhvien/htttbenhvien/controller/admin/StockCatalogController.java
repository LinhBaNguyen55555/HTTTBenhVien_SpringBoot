package com.benhvien.htttbenhvien.controller.admin;

import com.benhvien.htttbenhvien.catalog.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

abstract class StockCatalogController extends CatalogCrudController {
    protected final JdbcClient db;
    private final Catalog catalog;
    private static final String EXPIRY="CONVERT(char(10),ExpiryDate,103) expiryText,CAST(CASE WHEN ExpiryDate<CONVERT(date,GETDATE()) THEN 1 ELSE 0 END AS bit) expired";

    StockCatalogController(Catalog catalog,String screen,CatalogStore store,JdbcClient db) {
        super(catalog,store,screen);
        this.catalog=catalog;
        this.db=db;
    }

    @GetMapping({"","/","/Index"})
    String index(@RequestParam(defaultValue="") String searchString,@RequestParam(defaultValue="") String stockFilter,Model model) {
        String filter=switch(stockFilter){
            case "low" -> " AND StockQuantity BETWEEN 1 AND 20";
            case "out" -> " AND StockQuantity=0";
            case "expired" -> " AND ExpiryDate<CONVERT(date,GETDATE())";
            default -> "";
        };
        String search=catalog.search.stream().map(field->"CHARINDEX(:q,"+field+")>0").collect(Collectors.joining(" OR "));
        String query="""
            SELECT *, %s,
                   COUNT(CASE WHEN IsActive=1 THEN 1 END) OVER() activeCount,
                   COUNT(CASE WHEN StockQuantity=0 THEN 1 END) OVER() outCount,
                   COUNT(CASE WHEN StockQuantity BETWEEN 1 AND 20 THEN 1 END) OVER() lowCount
            FROM dbo.%s WHERE (:q='' OR %s)%s ORDER BY %s,%s
            """.formatted(EXPIRY,catalog.table,search,filter,catalog.order,catalog.key);
        var rows=db.sql(query).param("q",searchString).query().listOfRows();
        model.addAttribute("rows",rows);
        for(String count:List.of("activeCount","outCount","lowCount"))
            model.addAttribute(count,rows.isEmpty()?0:rows.getFirst().get(count));
        model.addAttribute("searchString",searchString);
        model.addAttribute("stockFilter",stockFilter);
        return view("Index");
    }

    @Override void details(String id,Model model) {
        model.addAllAttributes(db.sql("SELECT "+EXPIRY+" FROM dbo."+catalog.table+" WHERE "+catalog.key+"=?").param(id).query().singleRow());
    }
}
