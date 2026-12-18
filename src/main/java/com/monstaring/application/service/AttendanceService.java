package com.monstaring.application.service;

import com.monstaring.domain.exception.BusinessException;
import com.monstaring.application.port.*;
import com.monstaring.domain.model.Attendance;
import com.monstaring.domain.model.Employee;
import com.monstaring.application.util.HashUtil;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Chấm công bằng thẻ barcode:
 *  - Chưa có bản ghi hôm nay  -> INSERT (check-in)
 *  - Có rồi, chưa check-out   -> UPDATE check_out
 *  - Đã check-out             -> báo lỗi
 */
public class AttendanceService {

    private final TransactionManager tx;
    private final AttendanceRepository repo;
    private final EmployeeRepository employeeRepo;

    public AttendanceService(AttendanceRepository repo, EmployeeRepository employeeRepo, TransactionManager tx) {
        this.tx = tx;
        this.repo = repo;
        this.employeeRepo = employeeRepo;
    }

    public Map<String, Object> scan(String cardCode) {
        String code = Validate.required(cardCode, "Mã thẻ");
        return tx.inTransaction(() -> {
            Employee e = employeeRepo.findByBarcodeHash(HashUtil.sha256(code))
                    .orElseThrow(() -> BusinessException.notFound("Thẻ không hợp lệ hoặc nhân viên đã nghỉ"));

            var today = repo.findToday(e.id());
            String action;
            int attendanceId;
            if (today.isEmpty()) {
                attendanceId = repo.checkIn(e.id());
                action = "CHECK_IN";
            } else if (today.get().checkOut() == null) {
                attendanceId = today.get().id();
                repo.checkOut(attendanceId);
                action = "CHECK_OUT";
            } else {
                throw BusinessException.conflict(e.fullName() + " đã check-out hôm nay rồi");
            }

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("action", action);
            result.put("record", repo.findById(attendanceId).orElseThrow());
            return result;
        });
    }

    public List<Attendance> list(LocalDate from, LocalDate to, Integer employeeId) {
        return repo.findByRange(from, to, employeeId);
    }
}
