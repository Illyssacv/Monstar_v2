package com.monstaring.application.dto;

/** Mã đọc được từ thẻ nhân viên (máy quét barcode / webcam ZXing). */
public record ScanRequest(String cardCode) {}
