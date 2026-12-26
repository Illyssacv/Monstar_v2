package com.monstaring.payment;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.monstaring.http.ApiException;
import com.monstaring.model.PaymentQr;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Tạo mã VietQR (chuẩn EMVCo của NAPAS) có sẵn số tiền và nội dung chuyển khoản. Tự tạo tại chỗ, không gọi dịch vụ ngoài.
 * Chưa cài tài khoản nhận tiền thì {@link #enabled()} là false.
 */
@Component
public class VietQr {

    /** Mã BIN của NAPAS. Ngân hàng khác: điền thẳng 6 số BIN vào vietqr.bank. */
    private static final Map<String, String> BANKS = Map.ofEntries(
            Map.entry("VIETCOMBANK", "970436"), Map.entry("VIETINBANK", "970415"), Map.entry("TECHCOMBANK", "970407"),
            Map.entry("BIDV", "970418"), Map.entry("AGRIBANK", "970405"), Map.entry("MBBANK", "970422"),
            Map.entry("ACB", "970416"), Map.entry("VPBANK", "970432"), Map.entry("TPBANK", "970423"),
            Map.entry("SACOMBANK", "970403"), Map.entry("HDBANK", "970437"), Map.entry("VIB", "970441"),
            Map.entry("SHB", "970443"), Map.entry("MSB", "970426"), Map.entry("OCB", "970448"));
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("9999999999999");   // trường số tiền dài tối đa 13 ký tự
    private static final int PIXELS_PER_MODULE = 8, QUIET_ZONE = 4;

    private final String bankName, bin, accountNumber, accountName;

    public VietQr(@Value("${vietqr.bank}") String bank, @Value("${vietqr.account-number}") String accountNumber,
                  @Value("${vietqr.account-name}") String accountName) {
        this.bankName = bank.trim();
        this.accountNumber = accountNumber.replaceAll("\\s", "");
        this.accountName = accountName.trim();
        this.bin = bankName.matches("\\d{6}") ? bankName : BANKS.get(bankName.toUpperCase().replaceAll("\\s", ""));
        if (this.accountNumber.isEmpty() && bankName.isEmpty()) return;
        // Sai ở đây thì tiền chuyển nhầm chỗ, nên báo ngay lúc khởi động thay vì chờ khách quét
        if (bin == null) {
            throw new IllegalStateException("vietqr.bank không hợp lệ: \"" + bank + "\". Điền một trong "
                    + BANKS.keySet().stream().sorted().toList() + " hoặc 6 số BIN của ngân hàng");
        }
        if (!this.accountNumber.matches("[A-Za-z0-9]{4,19}")) {
            throw new IllegalStateException("vietqr.account-number không hợp lệ: cần 4–19 chữ số hoặc chữ cái");
        }
    }

    public boolean enabled() { return !accountNumber.isEmpty(); }

    public PaymentQr create(String code, BigDecimal amount) {
        if (!enabled()) throw ApiException.conflict("Chưa cài tài khoản nhận tiền nên không tạo được mã QR");
        if (amount.signum() <= 0 || amount.stripTrailingZeros().scale() > 0 || amount.compareTo(MAX_AMOUNT) > 0) {
            throw ApiException.badRequest("Số tiền chuyển khoản phải là số đồng chẵn, lớn hơn 0");
        }
        return new PaymentQr(code, amount, bankName, accountNumber, accountName, png(payload(code, amount)));
    }

    /** Chuỗi trong mã QR: các trường dạng mã (2 số) + độ dài (2 số) + giá trị, cuối cùng là CRC. */
    String payload(String content, BigDecimal amount) {
        String account = field("00", bin) + field("01", accountNumber);
        String data = field("00", "01")
                + field("01", "12")                                  // mã dùng một lần, có sẵn số tiền
                + field("38", field("00", "A000000727") + field("01", account) + field("02", "QRIBFTTA"))
                + field("53", "704")                                 // VND
                + field("54", amount.toBigIntegerExact().toString())
                + field("58", "VN")
                + field("62", field("08", content))
                + "6304";
        return data + "%04X".formatted(crc16(data));
    }

    private static String field(String id, String value) { return id + "%02d".formatted(value.length()) + value; }

    /** CRC-16/CCITT-FALSE. */
    private static int crc16(String text) {
        int crc = 0xFFFF;
        for (byte b : text.getBytes(StandardCharsets.US_ASCII)) {
            crc ^= (b & 0xFF) << 8;
            for (int i = 0; i < 8; i++) crc = (crc & 0x8000) != 0 ? (crc << 1) ^ 0x1021 : crc << 1;
            crc &= 0xFFFF;
        }
        return crc;
    }

    private static byte[] png(String text) {
        try {
            BitMatrix m = new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0,
                    Map.of(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M, EncodeHintType.MARGIN, QUIET_ZONE));
            int size = m.getWidth() * PIXELS_PER_MODULE;
            BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_BYTE_BINARY);
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    image.setRGB(x, y, m.get(x / PIXELS_PER_MODULE, y / PIXELS_PER_MODULE) ? 0xFF000000 : 0xFFFFFFFF);
                }
            }
            var out = new ByteArrayOutputStream();
            ImageIO.write(image, "png", out);
            return out.toByteArray();
        } catch (WriterException e) {
            throw new IllegalStateException(e);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
