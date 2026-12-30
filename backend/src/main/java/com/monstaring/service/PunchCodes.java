package com.monstaring.service;

import com.monstaring.model.Inbox;
import com.monstaring.security.RateLimiter;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.function.LongSupplier;

/** Mã chấm công, theo mã nhân viên. */
@Component
class PunchCodes extends OneTimeCodes<Integer> {

    /** @param limit số mã mỗi nhân viên xin được, dạng số lượt/số giây */
    @Autowired
    PunchCodes(@Value("${rate-limit.attendance-code}") String limit) { this(RateLimiter.parse(limit), System::nanoTime); }

    PunchCodes(RateLimiter requests, LongSupplier nanoClock) { super(requests, nanoClock); }

    /** Mã còn dùng được của nhân viên, null nếu không có. Chỉ đưa cho chính nhân viên đó. */
    Inbox.Code active(int employeeId) {
        Entry e = find(employeeId);
        return e == null ? null : new Inbox.Code(e.code(), OffsetDateTime.now().plusNanos(LIFETIME - (nanoClock.getAsLong() - e.createdAt())));
    }
}
