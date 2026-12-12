package com.example.revenuelens.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(
    name = "copilot_conversations",
    indexes = {
        @Index(name = "idx_copilot_conv_user_updated", columnList = "user_id, updated_at")
    }
)
@Getter
@Setter
@NoArgsConstructor
public class CopilotConversation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String title = "New Conversation";

    private Long activeBusinessId;

    @Column(length = 120)
    private String currentPage;

    @Column(length = 50)
    private String lastRoute = "GENERAL_CHAT";

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    @JsonIgnore
    private User user;

    @OneToMany(
        mappedBy = "conversation",
        cascade = CascadeType.ALL,
        orphanRemoval = true
    )
    @OrderBy("createdAt ASC, id ASC")
    @JsonIgnore
    private List<CopilotMessage> messages = new ArrayList<>();
}
