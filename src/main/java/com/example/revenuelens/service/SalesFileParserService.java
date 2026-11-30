
package com.example.revenuelens.service;

import com.example.revenuelens.exception.InvalidRequestException;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.usermodel.WorkbookFactory;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Service
public class SalesFileParserService {

    // Detect file type and parse the uploaded file
    public List<Map<String, String>> parseFile(MultipartFile file) {

        if (file == null || file.isEmpty()) {
            throw new InvalidRequestException(
                    "Uploaded file is empty");
        }

        String fileName = file.getOriginalFilename();

        if (fileName == null || fileName.isBlank()) {
            throw new InvalidRequestException(
                    "File name is missing");
        }

        int lastDot = fileName.lastIndexOf('.');

        if (lastDot < 0 || lastDot == fileName.length() - 1) {
            throw new InvalidRequestException(
                    "File extension is missing");
        }

        String extension = fileName
                .substring(lastDot + 1)
                .toLowerCase(Locale.ROOT);

        try {

            if (extension.equals("csv")) {
                return parseCSV(file);
            }

            if (extension.equals("xlsx") || extension.equals("xls")) {
                return parseExcel(file);
            }

            throw new InvalidRequestException(
                    "Only CSV, XLS and XLSX files are supported");

        } catch (IOException exception) {

            throw new InvalidRequestException(
                    "Unable to read uploaded file");
        }
    }

    // Parse CSV files
    private List<Map<String, String>> parseCSV(
            MultipartFile file) throws IOException {

        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .setTrim(true)
                .get();

        List<Map<String, String>> rows = new ArrayList<>();

        try (CSVParser parser = CSVParser.parse(
                file.getInputStream(),
                StandardCharsets.UTF_8,
                format)) {

            if (parser.getHeaderNames().isEmpty()) {
                throw new InvalidRequestException(
                        "CSV file has no header row");
            }

            for (CSVRecord record : parser) {

                Map<String, String> row = new LinkedHashMap<>();

                for (String header : parser.getHeaderNames()) {

                    row.put(
                            normalizeHeader(header),
                            record.get(header).trim()
                    );
                }

                rows.add(row);
            }
        }

        return rows;
    }

    // Parse Excel files
    private List<Map<String, String>> parseExcel(
            MultipartFile file) throws IOException {

        List<Map<String, String>> rows = new ArrayList<>();

        try (InputStream inputStream = file.getInputStream();
             Workbook workbook = WorkbookFactory.create(inputStream)) {

            if (workbook.getNumberOfSheets() == 0) {
                throw new InvalidRequestException(
                        "Excel file contains no worksheets");
            }

            Sheet sheet = workbook.getSheetAt(0);

            Row headerRow = sheet.getRow(0);

            if (headerRow == null) {
                throw new InvalidRequestException(
                        "Excel file has no header row");
            }

            DataFormatter formatter = new DataFormatter();

            List<String> headers = new ArrayList<>();

            for (Cell cell : headerRow) {
                headers.add(
                        normalizeHeader(formatter.formatCellValue(cell))
                );
            }

            for (int i = 1; i <= sheet.getLastRowNum(); i++) {

                Row currentRow = sheet.getRow(i);

                if (currentRow == null) {
                    continue;
                }

                Map<String, String> row = new LinkedHashMap<>();

                boolean isEmpty = true;

                for (int j = 0; j < headers.size(); j++) {

                    Cell cell = currentRow.getCell(
                            j,
                            Row.MissingCellPolicy.RETURN_BLANK_AS_NULL
                    );

                    String value = cell == null
                            ? ""
                            : formatter.formatCellValue(cell).trim();

                    if (!value.isEmpty()) {
                        isEmpty = false;
                    }

                    row.put(headers.get(j), value);
                }

                if (!isEmpty) {
                    rows.add(row);
                }
            }
        }

        return rows;
    }

    // Normalize column names
    private String normalizeHeader(String header) {

        return header.trim()
                .replace("\uFEFF", "")
                .toLowerCase(Locale.ROOT)
                .replace(" ", "")
                .replace("_", "");
    }
}
