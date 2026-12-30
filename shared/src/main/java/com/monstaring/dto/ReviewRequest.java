package com.monstaring.dto;

public record ReviewRequest(Integer productId, Integer rating, String comment) {}
