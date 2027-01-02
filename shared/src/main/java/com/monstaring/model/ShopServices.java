package com.monstaring.model;

import java.time.LocalTime;
import java.util.List;

/** Dịch vụ khách đặt được trên web. {@code bookable} false khi cửa hàng chưa mở đăng nhập: khách xem giá rồi gọi điện. */
public record ShopServices(List<PetService> services, LocalTime opens, LocalTime closes, boolean bookable) {

    public record Slot(LocalTime time, boolean free) {}
}
