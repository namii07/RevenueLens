
package com.example.revenuelens.dto;

public class ImportResultDTO {

    private Long importId;
    private String fileName;
    private String importType;
    private String status;
    private Integer totalRows;
    private Integer successfulRows;
    private Integer failedRows;
    private String message;
    private String errorDetails;

    public ImportResultDTO() {
    }

    public ImportResultDTO(
            Long importId,
            String fileName,
            String status,
            Integer totalRows,
            Integer successfulRows,
            Integer failedRows,
            String message) {

        this(importId, fileName, "Sales", status, totalRows, successfulRows, failedRows, message, null);
    }

    public ImportResultDTO(
            Long importId,
            String fileName,
            String importType,
            String status,
            Integer totalRows,
            Integer successfulRows,
            Integer failedRows,
            String message,
            String errorDetails) {

        this.importId = importId;
        this.fileName = fileName;
        this.importType = importType;
        this.status = status;
        this.totalRows = totalRows;
        this.successfulRows = successfulRows;
        this.failedRows = failedRows;
        this.message = message;
        this.errorDetails = errorDetails;
    }

    public Long getImportId() {
        return importId;
    }

    public void setImportId(Long importId) {
        this.importId = importId;
    }

    public String getFileName() {
        return fileName;
    }

    public void setFileName(String fileName) {
        this.fileName = fileName;
    }

    public String getImportType() {
        return importType;
    }

    public void setImportType(String importType) {
        this.importType = importType;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Integer getTotalRows() {
        return totalRows;
    }

    public void setTotalRows(Integer totalRows) {
        this.totalRows = totalRows;
    }

    public Integer getSuccessfulRows() {
        return successfulRows;
    }

    public void setSuccessfulRows(Integer successfulRows) {
        this.successfulRows = successfulRows;
    }

    public Integer getFailedRows() {
        return failedRows;
    }

    public void setFailedRows(Integer failedRows) {
        this.failedRows = failedRows;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getErrorDetails() {
        return errorDetails;
    }

    public void setErrorDetails(String errorDetails) {
        this.errorDetails = errorDetails;
    }
}
