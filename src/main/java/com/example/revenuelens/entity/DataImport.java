
package com.example.revenuelens.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.time.LocalDateTime;

@Entity
@Table(name = "data_imports")
@Getter
@Setter
@NoArgsConstructor
public class DataImport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String fileName;

    private LocalDateTime importedAt = LocalDateTime.now();

    private Integer totalRows = 0;

    private Integer successfulRows = 0;

    private Integer failedRows = 0;

    @Column(length = 50)
    private String status = "PENDING";

    @Column(length = 50)
    private String importType = "Sales";

    @Column(columnDefinition = "TEXT")
    private String errorDetails;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "business_id", nullable = false)
    @JsonIgnore
    private Business business;
}
