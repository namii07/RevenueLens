
package com.example.revenuelens.controller;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/imports")
public class SalesTemplateController {

    @GetMapping("/template")
    public ResponseEntity<byte[]> downloadSalesTemplate() {

        String csvContent =
                "orderid,transactiondate,quantity,unitprice,"
                + "unitcost,region,productsku,customerid\n"
                + "ORD001,2026-11-20,2,500,300,Chennai,"
                + "SKU101,CUST001\n"
                + "ORD002,2026-11-21,1,800,450,Coimbatore,"
                + "SKU102,CUST002\n";

        byte[] fileContent =
                csvContent.getBytes(StandardCharsets.UTF_8);

        return ResponseEntity.ok()
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"revenuelens_sales_template.csv\""
                )
                .contentType(MediaType.parseMediaType("text/csv"))
                .contentLength(fileContent.length)
                .body(fileContent);
    }
}
