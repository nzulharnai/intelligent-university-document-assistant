package com.university.docassistant.dto;

/**
 * One earlier message of the chat on screen, sent with a question so the AI understands a follow-up ("а третья?").
 * {@code role}: "user" or "assistant"; anything else is dropped. The text is cut and masked before it reaches the AI
 * (DocumentQnaService.turnsOf).
 */
public record ChatHistoryMessage(String role, String text) {
}
