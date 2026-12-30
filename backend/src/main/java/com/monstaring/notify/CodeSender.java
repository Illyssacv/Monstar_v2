package com.monstaring.notify;

import com.monstaring.model.Employee;

/** Kênh gửi mã vào ca cho nhân viên. Thêm SMS thì viết thêm một lớp cài đặt giao diện này. */
public interface CodeSender {

    /** Cửa hàng đã cài kênh này chưa. */
    boolean configured();

    /** Nơi nhận đã che bớt để hiện trên màn hình, null nếu nhân viên chưa đăng ký. */
    String contactOf(Employee e);

    /** @throws Exception nếu máy chủ của kênh không nhận */
    void send(Employee e, String code, int minutes) throws Exception;
}
