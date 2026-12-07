package com.monstaring.dto;

import com.monstaring.model.Role;

public record LoginResponse(String token, int employeeId, String username, String fullName, Role role) {}
