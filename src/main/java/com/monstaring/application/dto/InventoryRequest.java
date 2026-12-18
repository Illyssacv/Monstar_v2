package com.monstaring.application.dto;

/** Nhập / xuất / điều chỉnh kho. quantity luôn dương; type quyết định cộng hay trừ. */
public record InventoryRequest(Integer productId, String type, Integer quantity, String note) {}
