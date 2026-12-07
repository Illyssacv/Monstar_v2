package com.monstaring.service;

import com.monstaring.dao.AttendanceDao;
import com.monstaring.dao.EmployeeDao;
import com.monstaring.db.Database;
import com.monstaring.http.ApiException;
import com.monstaring.model.Attendance;
import com.monstaring.model.Employee;
import com.monstaring.util.HashUtil;

import java.sql.SQLException;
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

    private final AttendanceDao dao;
    private final EmployeeDao employeeDao;

    public AttendanceService(AttendanceDao dao, EmployeeDao employeeDao) {
        this.dao = dao;
        this.employeeDao = employeeDao;
    }

    public Map<String, Object> scan(String cardCode) throws SQLException {
        String code = Validate.required(cardCode, "Mã thẻ");
        return Database.tx(c -> {
            Employee e = employeeDao.findByBarcodeHash(c, HashUtil.sha256(code))
                    .orElseThrow(() -> ApiException.notFound("Thẻ không hợp lệ hoặc nhân viên đã nghỉ"));

            var today = dao.findToday(c, e.id());
            String action;
            int attendanceId;
            if (today.isEmpty()) {
                attendanceId = dao.checkIn(c, e.id());
                action = "CHECK_IN";
            } else if (today.get().checkOut() == null) {
                attendanceId = today.get().id();
                dao.checkOut(c, attendanceId);
                action = "CHECK_OUT";
            } else {
                throw ApiException.conflict(e.fullName() + " đã check-out hôm nay rồi");
            }

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("action", action);
            result.put("record", dao.findById(c, attendanceId).orElseThrow());
            return result;
        });
    }

    public List<Attendance> list(LocalDate from, LocalDate to, Integer employeeId) throws SQLException {
        return Database.run(c -> dao.findByRange(c, from, to, employeeId));
    }
}
