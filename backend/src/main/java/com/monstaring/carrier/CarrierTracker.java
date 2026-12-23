package com.monstaring.carrier;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Nguồn tra cứu trạng thái kiện hàng: một hãng vận chuyển, hoặc dịch vụ trung gian tra hộ nhiều hãng. */
public interface CarrierTracker {

    /** Tên các hãng nguồn này tra được, đúng như nhân viên chọn khi giao đơn. */
    List<String> carriers();

    /** Đã nhập khóa API chưa. Chưa thì không gọi ra ngoài. */
    boolean configured();

    /**
     * Trạng thái hiện tại theo mã vận đơn. Mã chưa có tin thì không nằm trong kết quả;
     * lỗi của một mã không làm hỏng các mã khác.
     */
    Map<String, CarrierEvent> track(String carrier, Collection<String> trackingCodes);
}
