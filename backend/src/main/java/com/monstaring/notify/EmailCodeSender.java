package com.monstaring.notify;

import com.monstaring.model.Employee;

import org.springframework.stereotype.Component;

/** Gửi mã vào ca qua email. */
@Component
public class EmailCodeSender implements CodeSender {

    private final Mailer mailer;

    public EmailCodeSender(Mailer mailer) { this.mailer = mailer; }

    @Override
    public boolean configured() { return mailer.configured(); }

    @Override
    public String contactOf(Employee e) {
        if (e.email() == null) return null;
        int at = e.email().indexOf('@');
        return at < 1 ? null : e.email().charAt(0) + "***" + e.email().substring(at);
    }

    @Override
    public void send(Employee e, String code, int minutes) throws Exception {
        mailer.send(e.email(), "Mã vào ca: " + code, """
                Chào %s,

                Mã chấm công của bạn là %s, dùng được trong %d phút.

                Nếu bạn không yêu cầu mã này, đừng đưa mã cho ai và hãy báo quản lý.

                %s
                """.formatted(e.fullName(), code, minutes, mailer.shopName()));
    }
}
