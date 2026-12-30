package com.monstaring.model;

import java.util.List;

/** Ca của người được duyệt nghỉ, chưa có ai thay. {@code candidates}: người có thể thay, phù hợp nhất lên đầu. */
public record ShiftCover(Schedule shift, List<Candidate> candidates) {

    /**
     * {@code suited}: đủ quyền, cùng bộ phận với người nghỉ và không xin nghỉ hôm đó. {@code otherShifts}: các ca khác đã có trong ngày;
     * {@code weekShifts}: số ca trong tuần đó; {@code askingLeave}: đang có đơn xin nghỉ chờ duyệt trùng ngày.
     */
    public record Candidate(Integer employeeId, String fullName, Role role, List<Department> departments, boolean suited,
                            List<String> otherShifts, int weekShifts, boolean askingLeave) {}
}
