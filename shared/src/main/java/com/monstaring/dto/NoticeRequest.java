package com.monstaring.dto;

import java.util.List;

/**
 * Quản lý gửi thông báo vào hộp thư nhân viên.
 *
 * @param employeeIds người nhận, null là mọi nhân viên đang làm trừ người gửi
 * @param requestId   mã client sinh cho mỗi thông báo; gửi lại cùng mã thì không ai nhận hai lần
 */
public record NoticeRequest(String title, String body, List<Integer> employeeIds, String requestId) {}
