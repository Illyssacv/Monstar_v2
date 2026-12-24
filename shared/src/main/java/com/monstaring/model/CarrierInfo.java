package com.monstaring.model;

/** Đơn vị giao hàng để chọn. {@code autoSync}: có mã vận đơn thì trạng thái tự cập nhật. */
public record CarrierInfo(String name, boolean autoSync) {}
