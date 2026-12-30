package com.monstaring.dto;


/** Thức ăn quen dùng. {@code productId} null là bỏ cài. */
public record FoodRequest(Integer productId, Integer days, Boolean remind) {}
