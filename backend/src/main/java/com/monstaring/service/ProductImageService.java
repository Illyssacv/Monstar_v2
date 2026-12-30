package com.monstaring.service;

import com.monstaring.dao.ProductDao;
import com.monstaring.dao.ProductImageDao;
import com.monstaring.db.Database;
import com.monstaring.http.ApiException;
import com.monstaring.live.LiveUpdates;
import com.monstaring.live.LiveUpdates.Topic;
import com.monstaring.model.Product;

import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.IIOException;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Ảnh sản phẩm tải lên. Mọi ảnh đều được giải mã rồi ghi lại thành JPEG, nên file giả dạng ảnh không lọt vào,
 * và vị trí chụp lưu trong ảnh điện thoại không lộ ra web khách.
 */
@Service
public class ProductImageService {

    public static final int MAX_BYTES = 5_000_000;
    static final int MAX_IMAGES = 6;
    /** Đọc kích thước trước khi giải mã: ảnh vài KB có thể bung ra hàng GB. */
    private static final int MAX_SIDE = 5000, SAVED_SIDE = 1200;
    private static final Set<String> FORMATS = Set.of("jpeg", "png");

    private final Database db;
    private final LiveUpdates live;
    private final ProductImageDao dao;
    private final ProductDao productDao;
    private final Audit audit;

    public ProductImageService(Database db, LiveUpdates live, ProductImageDao dao, ProductDao productDao, Audit audit) {
        this.db = db;
        this.live = live;
        this.dao = dao;
        this.productDao = productDao;
        this.audit = audit;
    }

    /** Đường dẫn công khai của một ảnh. */
    static String url(long id) { return "/api/shop/images/" + id; }

    public List<Long> list(int productId) throws SQLException { return db.run(c -> dao.findIds(c, productId)); }

    public byte[] data(long id) throws SQLException {
        return db.run(c -> dao.findData(c, id)).orElseThrow(() -> ApiException.notFound("Không tìm thấy ảnh"));
    }

    /** @return mã các ảnh của sản phẩm sau khi thêm */
    public List<Long> add(int productId, byte[] upload) throws SQLException {
        byte[] jpeg = toJpeg(upload);
        return change(productId, "thêm ảnh", (c, ids) -> {
            if (ids.size() >= MAX_IMAGES) throw ApiException.conflict("Mỗi sản phẩm tối đa " + MAX_IMAGES + " ảnh, hãy xóa bớt trước");
            dao.insert(c, productId, ids.size(), jpeg);
        });
    }

    public List<Long> delete(int productId, long imageId) throws SQLException {
        return change(productId, "xóa ảnh", (c, ids) -> {
            if (!dao.delete(c, productId, imageId)) throw ApiException.notFound("Ảnh này đã bị xóa, hãy tải lại");
        });
    }

    /** Đổi thứ tự; phải gửi đủ các ảnh đang có. */
    public List<Long> reorder(int productId, List<Long> order) throws SQLException {
        return change(productId, null, (c, ids) -> {
            if (order == null || order.size() != ids.size() || !new HashSet<>(ids).equals(new HashSet<>(order))) {
                throw ApiException.conflict("Ảnh của sản phẩm vừa được người khác thay đổi, hãy tải lại");
            }
            for (int i = 0; i < order.size(); i++) dao.setPosition(c, order.get(i), i);
        });
    }

    @FunctionalInterface
    private interface Change {
        void apply(java.sql.Connection c, List<Long> ids) throws SQLException;
    }

    private List<Long> change(int productId, String action, Change work) throws SQLException {
        List<Long> result = db.tx(c -> {
            dao.lockProduct(c, productId);
            Product p = productDao.findById(c, productId).orElseThrow(() -> ApiException.notFound("Không tìm thấy sản phẩm #" + productId));
            work.apply(c, dao.findIds(c, productId));
            if (action != null) audit.record(c, "Sửa sản phẩm", p.name(), action);
            return dao.findIds(c, productId);
        });
        live.publish(Topic.PRODUCTS);
        return result;
    }

    static byte[] toJpeg(byte[] upload) {
        if (upload.length == 0) throw ApiException.badRequest("Chưa chọn ảnh");
        if (upload.length > MAX_BYTES) throw ApiException.badRequest("Ảnh tối đa " + MAX_BYTES / 1_000_000 + " MB");
        try (var in = ImageIO.createImageInputStream(new ByteArrayInputStream(upload))) {
            var readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) throw notAnImage();
            ImageReader reader = readers.next();
            try {
                if (!FORMATS.contains(reader.getFormatName().toLowerCase())) throw notAnImage();
                reader.setInput(in, true, true);
                int width = reader.getWidth(0), height = reader.getHeight(0);
                if (width > MAX_SIDE || height > MAX_SIDE) throw ApiException.badRequest("Ảnh tối đa " + MAX_SIDE + " × " + MAX_SIDE + " điểm ảnh");
                return write(reader.read(0), width, height);
            } finally {
                reader.dispose();
            }
        } catch (IIOException | IllegalArgumentException | IndexOutOfBoundsException e) {    // file hỏng hoặc bị cắt giữa chừng
            throw notAnImage();
        } catch (IOException e) {
            throw new IllegalStateException("Không xử lý được ảnh", e);
        }
    }

    private static byte[] write(BufferedImage image, int width, int height) throws IOException {
        double scale = Math.min(1, SAVED_SIDE / (double) Math.max(width, height));
        int w = Math.max(1, (int) Math.round(width * scale)), h = Math.max(1, (int) Math.round(height * scale));
        var out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.drawImage(image, 0, 0, w, h, Color.WHITE, null);      // JPEG không có trong suốt
        g.dispose();
        var bytes = new ByteArrayOutputStream();
        if (!ImageIO.write(out, "jpeg", bytes)) throw new IllegalStateException("Máy chủ thiếu bộ ghi JPEG");
        return bytes.toByteArray();
    }

    private static ApiException notAnImage() { return ApiException.badRequest("File này không phải ảnh JPEG hoặc PNG đọc được"); }
}
