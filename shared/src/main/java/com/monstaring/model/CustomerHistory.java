package com.monstaring.model;

import java.util.List;

/** Các hóa đơn (không kèm chi tiết) và thay đổi điểm gần nhất của một khách, mới nhất trước. */
public record CustomerHistory(List<Order> orders, List<PointEntry> points) {}
