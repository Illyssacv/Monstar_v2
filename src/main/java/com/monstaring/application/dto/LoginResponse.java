package com.monstaring.application.dto;

import com.monstaring.domain.model.Role;

public record LoginResponse(String token, int employeeId, String username, String fullName, Role role) {}
