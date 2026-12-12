package com.example.revenuelens.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(
    name = "copilot_messages",
    indexes = {
        @Index(name = "idx_copilot_msg_conv_created", columnList = "conversation_id, created_at")
    }
)
@Getter
@Setter
@NoArgsConstructor
public class CopilotMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 20)
    private String role;

    @Lob
    @Column(nullable = false, columnDefinition = "LONGTEXT")
    private String content;

    @Column(length = 50)
    private String intentRoute = "GENERAL_CHAT";

    @Column(length = 120)
    private String pageContext;

    private Long businessIdContext;

    @Lob
    @Column(columnDefinition = "LONGTEXT")
    private String sourcesJson;

    @Lob
    @Column(columnDefinition = "LONGTEXT")
    private String traceJson;

    @Lob
    @Column(columnDefinition = "LONGTEXT")
    private String visualsJson;

    @Column(length = 500)
    private String dataBadgesJson;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conversation_id", nullable = false)
    @JsonIgnore
    private CopilotConversation conversation;
}
