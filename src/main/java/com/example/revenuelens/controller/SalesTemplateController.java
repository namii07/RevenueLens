
package com.example.revenuelens.controller;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

@RestController
@RequestMapping("/api/imports")
public class SalesTemplateController {

    @GetMapping("/template")
    public ResponseEntity<byte[]> downloadSalesTemplate(
            @RequestParam(defaultValue = "Sales") String type) {

        String normalized = type == null ? "sales" : type.trim().toLowerCase(Locale.ROOT);
        String csvContent;
        String fileName;

        if ("products".equals(normalized)) {
            fileName = "revenuelens_products_template.csv";
            csvContent = "name,sku,category,price,stock\n"
                    + "Wireless Headphones,SKU-101,Electronics,2499,85\n"
                    + "Office Chair,SKU-102,Furniture,5499,20\n";
        } else if ("customers".equals(normalized)) {
            fileName = "revenuelens_customers_template.csv";
            csvContent = "name,email,phone,type,externalcustomerid\n"
                    + "Arun Kumar,arun@example.com,+91-9876543210,Individual,CUST-101\n"
                    + "TechWorld Solutions,contact@techworld.com,+91-9123456789,Business,CUST-102\n";
        } else {
            fileName = "revenuelens_sales_template.csv";
            csvContent = "orderid,transactiondate,quantity,unitprice,"
                    + "unitcost,region,status,paymentmethod,productname,customername,productsku,customerid\n"
                    + "ORD001,2026-11-20,2,500,300,Chennai,Completed,UPI,Wireless Headphones,Arun Kumar,,\n"
                    + "ORD002,2026-11-21,1,800,450,Coimbatore,Completed,Card,Office Chair,TechWorld Solutions,,\n";
        }

        byte[] fileContent = csvContent.getBytes(StandardCharsets.UTF_8);

        return ResponseEntity.ok()
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + fileName + "\""
                )
                .contentType(MediaType.parseMediaType("text/csv"))
                .contentLength(fileContent.length)
                .body(fileContent);
    }
}
