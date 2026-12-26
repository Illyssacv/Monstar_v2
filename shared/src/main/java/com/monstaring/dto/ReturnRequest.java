package com.monstaring.dto;

import java.util.List;

/** {@code refundMethod}: CASH hoặc TRANSFER. Gửi lại cùng {@code requestId} thì không trả hai lần. */
public record ReturnRequest(List<CheckoutRequest.Line> items, String refundMethod, String reason, String requestId) {}
