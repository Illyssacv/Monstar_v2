package com.monstaring.service;

import com.monstaring.dto.CheckoutRequest;
import com.monstaring.dto.ShopAccountRequest;
import com.monstaring.dto.ShopLoginRequest;
import com.monstaring.dto.ShopOrderRequest;
import com.monstaring.http.ApiException;
import com.monstaring.model.OnlineOrder;
import com.monstaring.model.ShopAccount;
import com.monstaring.model.ShopOrderSummary;
import com.monstaring.notify.Mailer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.TestPropertySource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** Tài khoản khách: đăng nhập bằng mã, và chỉ thấy đơn của mình. */
@Import(ShopAccountTest.FakeMail.class)
@TestPropertySource(properties = "rate-limit.shop-code=1000/60")
class ShopAccountTest extends DatabaseTest {

    private static final String AN = "an@example.com", BINH = "binh@example.com";
    private static int phone = 955000100;

    static class FakeMailer extends Mailer {
        final Map<String, String> codes = new ConcurrentHashMap<>();
        boolean broken;

        FakeMailer() { super("", 587, "", "", "", true, "", "", "Mon Staring"); }

        @Override public boolean configured() { return true; }
        @Override public void send(String to, String subject, String text) throws Exception {
            if (broken) throw new java.io.IOException("máy chủ email không trả lời");
            var m = Pattern.compile("\\d{6}").matcher(text);
            if (m.find()) codes.put(to, m.group());
        }
    }

    @TestConfiguration
    static class FakeMail {
        @Bean @Primary FakeMailer fakeMailer() { return new FakeMailer(); }
    }

    @Autowired ShopAccountService accounts;
    @Autowired ShopService shop;
    @Autowired OrderService orders;
    @Autowired FakeMailer mail;

    @BeforeEach
    void clean() throws Exception {
        execute("DELETE FROM shop_accounts");
        mail.broken = false;
    }

    @Test
    void codeCreatesTheAccountOnceAndLogsIn() throws Exception {
        String first = login(" An@Example.com ");
        ShopAccount a = accounts.require(first);
        assertEquals(AN, a.email());
        assertThrows(ApiException.class, () -> accounts.login(new ShopLoginRequest(AN, mail.codes.get(AN), null)), "mã dùng một lần");
        assertEquals(a.id(), accounts.require(login(AN)).id());
        assertEquals(1, count("shop_accounts"));
        assertEquals(0, number("SELECT count(*) FROM shop_sessions WHERE token_hash = '" + first.substring(7) + "'"), "database không giữ token gốc");
    }

    @Test
    void codeOfOneEmailDoesNotOpenAnother() throws Exception {
        accounts.sendCode(AN);
        accounts.sendCode(BINH);
        if (mail.codes.get(AN).equals(mail.codes.get(BINH))) return;       // một phần triệu
        assertThrows(ApiException.class, () -> accounts.login(new ShopLoginRequest(BINH, mail.codes.get(AN), null)));
        assertThrows(ApiException.class, () -> accounts.login(new ShopLoginRequest("chua-xin@example.com", "123456", null)));
        for (String bad : new String[]{null, " ", "khong-phai-email", "a@b.c\r\nBcc: x@y.z", "a@b.c,x@y.z"}) {
            assertEquals(400, status(() -> accounts.sendCode(bad)), String.valueOf(bad));
        }
        assertEquals(0, count("shop_accounts"));
    }

    @Test
    void failedEmailLeavesNoUsableCode() {
        mail.broken = true;
        assertEquals(409, status(() -> accounts.sendCode(AN)));
        assertEquals(400, status(() -> accounts.login(new ShopLoginRequest(AN, "000000", null))));
    }

    @Test
    void customersOnlySeeTheirOwnOrders() throws Exception {
        String an = login(AN), binh = login(BINH);
        OnlineOrder mine = place("0955111222", accounts.require(an));
        OnlineOrder guest = place("0955111222", null);        // cùng số điện thoại nhưng không đăng nhập
        assertEquals(List.of(mine.code()), codes(an));
        assertEquals(List.of(), codes(binh));

        accounts.update(binh, new ShopAccountRequest("Bình", "0955111222", null));
        assertEquals(List.of(), codes(binh), "khai số điện thoại của người khác không thấy đơn của họ");
        assertEquals(List.of(PRODUCT), accounts.boughtProducts(an));
        orders.changeStatus(mine.orderId(), "CANCELLED", null, 3);
        assertEquals(List.of(), accounts.boughtProducts(an));
        assertNotNull(shop.track(guest.trackingToken()), "khách vãng lai vẫn xem đơn bằng link");
    }

    @Test
    void ordersOnThisBrowserJoinTheAccountButCannotBeTaken() throws Exception {
        OnlineOrder o = place("0955111333", null);
        String an = login(AN, o.trackingToken(), "khong-co-don-nay", null);
        assertEquals(List.of(o.code()), codes(an));
        String binh = login(BINH, o.trackingToken());
        assertEquals(List.of(), codes(binh), "đơn đã thuộc tài khoản khác thì giữ nguyên");
        assertEquals(List.of(o.code()), codes(an));
        accounts.logout(an);
        assertEquals(List.of(o.code()), codes(login(AN)), "đăng nhập ở máy khác vẫn thấy");
    }

    @Test
    void sessionsEnd() throws Exception {
        String a = login(AN), b = login(AN);
        accounts.logout(a);
        assertEquals(401, status(() -> accounts.require(a)));
        assertNotNull(accounts.require(b), "đăng xuất một máy không ảnh hưởng máy khác");
        execute("UPDATE shop_sessions SET expires_at = now() + interval '10 days'");
        accounts.require(b);
        assertEquals(1, number("SELECT count(*) FROM shop_sessions WHERE expires_at > now() + interval '59 days'"), "đang dùng thì được gia hạn");
        execute("UPDATE shop_sessions SET expires_at = now() - interval '1 second'");
        assertEquals(401, status(() -> accounts.orders(b)));
        accounts.deleteExpiredSessions();
        assertEquals(0, count("shop_sessions"));
        for (String bad : new String[]{null, "", "Bearer ", "Bearer x", "Basic abc"}) assertNull(accounts.find(bad));
    }

    @Test
    void deletingTheAccountKeepsTheOrder() throws Exception {
        String an = login(AN);
        OnlineOrder o = place("0955111444", accounts.require(an));
        accounts.delete(an);
        assertEquals(401, status(() -> accounts.require(an)));
        assertEquals(0, count("shop_sessions"));
        assertEquals(o.code(), shop.track(o.trackingToken()).code());
        assertEquals(List.of(), codes(login(AN)), "đăng ký lại là tài khoản trống");
    }

    @Test
    void profileIsCheckedAndSaved() throws Exception {
        String an = login(AN);
        ShopAccount a = accounts.update(an, new ShopAccountRequest(" Trần An ", "0955111555", "1 Phố"));
        assertEquals(List.of("Trần An", "0955111555", "1 Phố"), List.of(a.fullName(), a.phone(), a.address()));
        assertNull(accounts.update(an, new ShopAccountRequest(" ", null, null)).fullName());
        assertEquals(400, status(() -> accounts.update(an, new ShopAccountRequest("A", "123", null))));
        assertEquals(400, status(() -> accounts.update(an, new ShopAccountRequest("x".repeat(101), null, null))));
    }

    @Test
    void sameCodeAtOnceLogsInOnce() throws Exception {
        accounts.sendCode(AN);
        String code = mail.codes.get(AN);
        List<Callable<Integer>> work = new ArrayList<>();
        for (int i = 0; i < 8; i++) work.add(() -> {
            try { accounts.login(new ShopLoginRequest(AN, code, null)); return 1; } catch (ApiException e) { return 0; }
        });
        int ok = 0;
        try (var pool = Executors.newFixedThreadPool(8)) {
            for (var f : pool.invokeAll(work)) ok += f.get();
        }
        assertEquals(1, ok);
        assertEquals(1, count("shop_sessions"));
    }

    private interface Work { void run() throws Exception; }

    private static int status(Work w) { return assertThrows(ApiException.class, w::run).getStatus(); }

    private String login(String email, String... tokens) throws Exception {
        accounts.sendCode(email);
        return "Bearer " + accounts.login(new ShopLoginRequest(email, mail.codes.get(email.trim().toLowerCase()), Arrays.asList(tokens))).token();
    }

    private List<String> codes(String auth) throws Exception { return accounts.orders(auth).stream().map(ShopOrderSummary::code).toList(); }

    private OnlineOrder place(String phoneNumber, ShopAccount account) throws Exception {
        return shop.placeOrder(new ShopOrderRequest("Khách", phoneNumber == null ? "0" + phone++ : phoneNumber, "1 Phố", null, "CASH", null,
                List.of(new CheckoutRequest.Line(PRODUCT, 1)), null, null), account);
    }
}
