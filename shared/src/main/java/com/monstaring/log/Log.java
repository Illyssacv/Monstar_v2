package com.monstaring.log;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.Marker;
import org.slf4j.MarkerFactory;

/**
 * Logger chung của backend và app JavaFX, có 5 tầng. Chọn tầng theo việc người đọc log phải làm:
 * <ul>
 *   <li>{@link #debug} – chi tiết để dò lỗi, bình thường tắt (bật bằng LOG_LEVEL=DEBUG)</li>
 *   <li>{@link #info} – việc đáng ghi lại, mọi thứ vẫn bình thường</li>
 *   <li>{@link #warn} – bất thường nhưng hệ thống tự xử lý được</li>
 *   <li>{@link #error} – một thao tác thất bại, cần có người xem</li>
 *   <li>{@link #panic} – hệ thống ngừng phục vụ được hoặc dữ liệu có thể sai, cần xử lý ngay</li>
 * </ul>
 * Không ghi mật khẩu, token, mã theo dõi đơn, tên, số điện thoại hay địa chỉ của khách.
 * Truyền giá trị qua {@code {}} thay vì nối chuỗi: ký tự xuống dòng trong đó bị thay đi nên không ai giả được dòng log.
 */
public final class Log {

    /** SLF4J chỉ có tới ERROR, nên PANIC là ERROR kèm dấu này; cấu hình Logback in nó thành tầng riêng. */
    private static final Marker PANIC = MarkerFactory.getMarker("PANIC");

    private final Logger logger;

    private Log(Logger logger) { this.logger = logger; }

    public static Log of(Class<?> type) { return new Log(LoggerFactory.getLogger(type)); }

    public static Log of(String name) { return new Log(LoggerFactory.getLogger(name)); }

    public void debug(String message, Object... args) {
        if (logger.isDebugEnabled()) logger.debug(message, clean(args));
    }

    public void info(String message, Object... args) { logger.info(message, clean(args)); }

    public void warn(String message, Object... args) { logger.warn(message, clean(args)); }

    /** Truyền exception ở tham số cuối cùng thì ghi kèm stack trace; các tầng khác cũng vậy. */
    public void error(String message, Object... args) { logger.error(message, clean(args)); }

    /** Chỉ ghi log, không dừng chương trình: nơi gọi tự quyết định ném lỗi hay thoát. */
    public void panic(String message, Object... args) { logger.error(PANIC, message, clean(args)); }

    private static Object[] clean(Object[] args) {
        Object[] out = args.clone();
        for (int i = 0; i < out.length; i++) {
            if (out[i] instanceof CharSequence s) out[i] = s.toString().replaceAll("\\p{Cntrl}+", " ");
        }
        return out;
    }
}
