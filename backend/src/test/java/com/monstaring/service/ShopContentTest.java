package com.monstaring.service;

import com.monstaring.controller.SeoController;
import com.monstaring.dto.CheckoutRequest;
import com.monstaring.dto.ReviewRequest;
import com.monstaring.dto.ShopOrderRequest;
import com.monstaring.http.ApiException;
import com.monstaring.model.OnlineOrder;
import com.monstaring.model.Review;
import com.monstaring.model.ShopProduct;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.zip.CRC32;

import static org.junit.jupiter.api.Assertions.*;

/** Ảnh sản phẩm, đánh giá, gợi ý và sitemap của web khách. */
class ShopContentTest extends DatabaseTest {

    private static final int CASHIER = 3;
    private static int phone = 944000100;

    @Autowired ProductImageService images;
    @Autowired ReviewService reviews;
    @Autowired ShopService shop;
    @Autowired OrderService orders;

    @BeforeEach
    void clean() throws Exception {
        execute("DELETE FROM product_images");
        execute("DELETE FROM product_reviews");
        execute("DELETE FROM inbox_messages");
    }

    // ---------- Ảnh ----------

    @Test
    void uploadsAreShrunkToPlainJpeg() throws Exception {
        long id = images.add(PRODUCT, picture("png", 3000, 1500)).getFirst();
        byte[] saved = images.data(id);
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(saved));
        assertEquals(List.of(1200, 600), List.of(image.getWidth(), image.getHeight()));
        assertEquals((byte) 0xFF, saved[0]);
        assertEquals(Color.WHITE.getRGB(), image.getRGB(600, 300), "nền trong suốt thành trắng");
        assertEquals(List.of("/api/shop/images/" + id), product(PRODUCT).images());
        assertEquals(List.of(), product(OTHER_PRODUCT).images());
    }

    @Test
    void blankLinkIsNotAnImage() throws Exception {
        execute("UPDATE products SET image_url = '' WHERE id = " + PRODUCT);       // form cũ từng lưu chuỗi rỗng
        assertEquals(List.of(), product(PRODUCT).images());
        execute("UPDATE products SET image_url = 'https://example.com/a.jpg' WHERE id = " + PRODUCT);
        long id = images.add(PRODUCT, picture("jpeg", 40, 40)).getFirst();
        assertEquals(List.of("/api/shop/images/" + id, "https://example.com/a.jpg"), product(PRODUCT).images());
        execute("UPDATE products SET image_url = NULL WHERE id = " + PRODUCT);
    }

    @Test
    void metadataIsDropped() throws Exception {
        byte[] jpeg = picture("jpeg", 50, 50);
        var withComment = new ByteArrayOutputStream();
        byte[] secret = "GPS 21.0285,105.8542".getBytes(StandardCharsets.US_ASCII);
        withComment.write(jpeg, 0, 2);
        withComment.write(new byte[]{(byte) 0xFF, (byte) 0xFE, 0, (byte) (secret.length + 2)});     // đoạn chú thích của JPEG
        withComment.write(secret);
        withComment.write(jpeg, 2, jpeg.length - 2);
        long id = images.add(PRODUCT, withComment.toByteArray()).getFirst();
        assertFalse(new String(images.data(id), StandardCharsets.ISO_8859_1).contains("GPS"));
    }

    @Test
    void badFilesAreRejected() throws Exception {
        byte[] good = picture("png", 300, 300);
        for (byte[] bad : List.of(new byte[0], "<svg onload=alert(1)>".getBytes(), Arrays.copyOf(good, good.length / 2), picture("gif", 20, 20),
                new byte[ProductImageService.MAX_BYTES + 1], hugeHeader())) {
            assertEquals(400, status(() -> images.add(PRODUCT, bad)), bad.length + " byte");
        }
        assertEquals(404, status(() -> images.add(999_999, good)));
        assertEquals(0, count("product_images"));
    }

    @Test
    void orderDeleteAndLimit() throws Exception {
        byte[] pic = picture("jpeg", 40, 40);
        for (int i = 0; i < 3; i++) images.add(PRODUCT, pic);
        List<Long> ids = images.list(PRODUCT);
        List<Long> turned = List.of(ids.get(2), ids.get(0), ids.get(1));
        assertEquals(turned, images.reorder(PRODUCT, turned));
        assertEquals("/api/shop/images/" + ids.get(2), product(PRODUCT).images().getFirst());
        assertEquals(409, status(() -> images.reorder(PRODUCT, List.of(ids.get(0)))));
        assertEquals(409, status(() -> images.reorder(PRODUCT, List.of(ids.get(0), ids.get(0), ids.get(1)))));
        assertEquals(404, status(() -> images.delete(OTHER_PRODUCT, ids.get(0))), "không xóa được ảnh của sản phẩm khác");
        assertEquals(List.of(ids.get(2), ids.get(1)), images.delete(PRODUCT, ids.get(0)));

        List<Callable<Integer>> work = new ArrayList<>();
        for (int i = 0; i < 8; i++) work.add(() -> { try { images.add(PRODUCT, pic); return 1; } catch (ApiException e) { return 0; } });
        int added = 0;
        try (var pool = Executors.newFixedThreadPool(8)) {
            for (var f : pool.invokeAll(work)) added += f.get();
        }
        assertEquals(4, added);
        assertEquals(6, count("product_images"));
    }

    // ---------- Đánh giá ----------

    @Test
    void onlyDeliveredBuyersCanReview() throws Exception {
        OnlineOrder o = place("Trần Thị An");
        assertEquals(409, status(() -> review(o, PRODUCT, 5, "Tốt")));
        orders.changeStatus(o.orderId(), "PAID", null, CASHIER);
        assertEquals(400, status(() -> review(o, OTHER_PRODUCT, 5, "Chưa mua")));
        for (int bad : new int[]{0, 6}) assertEquals(400, status(() -> review(o, PRODUCT, bad, null)));
        assertEquals(400, status(() -> review(o, PRODUCT, 5, "x".repeat(501))));
        assertEquals(404, status(() -> reviews.save("0123456789abcdef0123456789abcdef", new ReviewRequest(PRODUCT, 5, null))));

        review(o, PRODUCT, 4, " Bé thích ");
        Review r = reviews.ofProduct(PRODUCT).getFirst();
        assertEquals("An", r.authorName());
        assertEquals("Bé thích", r.comment());
        assertNull(r.orderCode(), "khách không thấy mã đơn của người khác");
        assertEquals(1, number("SELECT count(*) FROM inbox_messages WHERE kind = 'REVIEW'"));

        orders.changeStatus(o.orderId(), "CANCELLED", null, CASHIER);
        assertEquals(409, status(() -> review(o, PRODUCT, 1, null)));
    }

    @Test
    void averageSkipsHiddenAndEditingKeepsOne() throws Exception {
        OnlineOrder a = delivered("An"), b = delivered("Bình");
        review(a, PRODUCT, 5, null);
        review(b, PRODUCT, 2, "Tệ");
        assertRating("3.5", 2);
        review(b, PRODUCT, 4, "Đổi ý");
        assertRating("4.5", 2);
        assertEquals(2, number("SELECT count(*) FROM inbox_messages WHERE kind = 'REVIEW'"), "sửa lại thì không báo quản lý lần nữa");

        long id = reviews.recent().stream().filter(r -> r.rating() == 4).findFirst().orElseThrow().id();
        assertTrue(reviews.setHidden(id, true).hidden());
        assertRating("5.0", 1);
        review(b, PRODUCT, 1, "Viết lại");
        assertRating("5.0", 1);
        assertEquals(1, reviews.ofProduct(PRODUCT).size());
        reviews.setHidden(id, false);
        assertRating("3.0", 2);
    }

    @Test
    void sameReviewSentAtOnceIsSavedOnce() throws Exception {
        OnlineOrder o = delivered("An");
        List<Callable<Object>> work = new ArrayList<>();
        for (int i = 0; i < 6; i++) work.add(() -> review(o, PRODUCT, 5, "Tốt"));
        try (var pool = Executors.newFixedThreadPool(6)) {
            for (var f : pool.invokeAll(work)) f.get();
        }
        assertEquals(1, count("product_reviews"));
    }

    // ---------- Gợi ý, sitemap ----------

    @Test
    void relatedCountsOnlyFinishedOrders() throws Exception {
        assertFalse(shop.related(PRODUCT).contains(8));
        OnlineOrder o = shop.placeOrder(request("An", new CheckoutRequest.Line(PRODUCT, 1), new CheckoutRequest.Line(8, 1)), null);
        assertFalse(shop.related(PRODUCT).contains(8));
        orders.changeStatus(o.orderId(), "PAID", null, CASHIER);
        assertTrue(shop.related(PRODUCT).contains(8));
        assertTrue(shop.related(8).contains(PRODUCT));
        assertFalse(shop.related(PRODUCT).contains(PRODUCT));
    }

    @Test
    void sitemapListsProductsOnlyWithAPublicAddress() throws Exception {
        var seo = new SeoController(shop, "https://shop.example/");
        assertTrue(seo.sitemap().contains("<loc>https://shop.example/products/1</loc>"));
        assertTrue(seo.robots().contains("Sitemap: https://shop.example/sitemap.xml"));
        assertFalse(new SeoController(shop, "").robots().contains("Sitemap"));
        assertEquals(404, status(() -> new SeoController(shop, "").sitemap()));
    }

    // ---------- Helper ----------

    private interface Work { void run() throws Exception; }

    private static int status(Work w) { return assertThrows(ApiException.class, w::run).getStatus(); }

    private ShopProduct product(int id) throws Exception { return shop.products().stream().filter(p -> p.id() == id).findFirst().orElseThrow(); }

    private void assertRating(String average, int count) throws Exception {
        ShopProduct p = product(PRODUCT);
        assertEquals(average + "/" + count, p.rating() + "/" + p.ratingCount());
    }

    private List<Review> review(OnlineOrder o, int productId, int rating, String comment) throws Exception {
        return reviews.save(o.trackingToken(), new ReviewRequest(productId, rating, comment));
    }

    private static ShopOrderRequest request(String name, CheckoutRequest.Line... lines) {
        return new ShopOrderRequest(name, "0" + phone++, "1 Phố", null, "CASH", null, List.of(lines), null, null);
    }

    private OnlineOrder place(String name) throws Exception { return shop.placeOrder(request(name, new CheckoutRequest.Line(PRODUCT, 1)), null); }

    private OnlineOrder delivered(String name) throws Exception {
        OnlineOrder o = place(name);
        orders.changeStatus(o.orderId(), "PAID", null, CASHIER);
        return o;
    }

    private static byte[] picture(String format, int w, int h) throws Exception {
        var image = new BufferedImage(w, h, format.equals("png") ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        var out = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, format, out));
        return out.toByteArray();
    }

    /** PNG vài chục byte tự khai kích thước 60000 × 60000. */
    private static byte[] hugeHeader() {
        byte[] ihdr = ByteBuffer.allocate(17).put("IHDR".getBytes()).putInt(60_000).putInt(60_000).put(new byte[]{8, 2, 0, 0, 0}).array();
        var crc = new CRC32();
        crc.update(ihdr);
        return ByteBuffer.allocate(33).put(new byte[]{(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10}).putInt(13).put(ihdr).putInt((int) crc.getValue()).array();
    }
}
