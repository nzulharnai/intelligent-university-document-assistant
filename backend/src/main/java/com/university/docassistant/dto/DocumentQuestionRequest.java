package com.university.docassistant.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * A question to the course or the document chat. {@code history}: optional earlier messages of the chat, oldest
 * first; only the last few are used (DocumentQnaService.turnsOf).
 */
public record DocumentQuestionRequest(
        @NotBlank @Size(max = 1_000) String question,
        List<ChatHistoryMessage> history
) {
    public DocumentQuestionRequest(String question) {
        this(question, null);
    }
}
