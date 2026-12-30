package com.monstaring.controller;

import com.monstaring.dto.ReviewRequest;
import com.monstaring.dto.ShopOrderRequest;
import com.monstaring.http.RateLimits;
import com.monstaring.model.OnlineOrder;
import com.monstaring.model.ShippingPolicy;
import com.monstaring.model.Review;
import com.monstaring.model.ShopAccount;
import com.monstaring.model.ShopProduct;
import com.monstaring.model.Voucher;
import com.monstaring.service.ProductImageService;
import com.monstaring.service.ReviewService;
import com.monstaring.service.ShopAccountService;
import com.monstaring.service.ShopService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;
import java.time.Duration;
import java.util.List;

/** Web bán hàng cho khách (storefront/): công khai, khách không cần tài khoản. */
@RestController
@RequestMapping("/api/shop")
public class ShopController {

    private final ShopService service;
    private final ShopAccountService accounts;
    private final ReviewService reviews;
    private final ProductImageService images;
    private final RateLimits limits;

    public ShopController(ShopService service, ShopAccountService accounts, ReviewService reviews, ProductImageService images, RateLimits limits) {
        this.service = service;
        this.accounts = accounts;
        this.reviews = reviews;
        this.images = images;
        this.limits = limits;
    }

    @GetMapping("/products")
    public List<ShopProduct> products() throws SQLException {
        return service.products();
    }

    @GetMapping("/shipping")
    public ShippingPolicy shipping() {
        return service.shipping();
    }

    @GetMapping("/voucher")
    public Voucher voucher(@RequestParam(required = false) String code) throws SQLException {
        return service.voucher(code);
    }

    @PostMapping("/orders")
    @ResponseStatus(HttpStatus.CREATED)
    public OnlineOrder placeOrder(@RequestBody ShopOrderRequest body, HttpServletRequest request) throws Exception {
        ShopAccount account = accounts.find(request.getHeader("Authorization"));
        return limits.countShopOrder(request, () -> service.placeOrder(body, account));
    }

    /** Mã các sản phẩm hay được mua cùng. */
    @GetMapping("/products/{id}/related")
    public List<Integer> related(@PathVariable int id) throws SQLException {
        return service.related(id);
    }

    @GetMapping("/products/{id}/reviews")
    public List<Review> reviews(@PathVariable int id) throws SQLException {
        return reviews.ofProduct(id);
    }

    @GetMapping("/orders/{token}/reviews")
    public List<Review> orderReviews(@PathVariable String token) throws SQLException {
        return reviews.ofOrder(token);
    }

    /** Viết hoặc sửa đánh giá cho một món trong đơn đã giao. */
    @PostMapping("/orders/{token}/reviews")
    public List<Review> review(@PathVariable String token, @RequestBody ReviewRequest body) throws SQLException {
        return reviews.save(token, body);
    }

    /** Ảnh không bao giờ đổi nội dung nên trình duyệt giữ được lâu. */
    @GetMapping("/images/{id}")
    public ResponseEntity<byte[]> image(@PathVariable long id) throws SQLException {
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                .body(images.data(id));
    }

    @GetMapping("/orders/{token}")
    public OnlineOrder track(@PathVariable String token) throws SQLException {
        return service.track(token);
    }

    @PostMapping("/orders/{token}/cancel")
    public OnlineOrder cancel(@PathVariable String token) throws SQLException {
        return service.cancel(token);
    }
}
