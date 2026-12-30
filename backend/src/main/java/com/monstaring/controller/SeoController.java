package com.monstaring.controller;

import com.monstaring.http.ApiException;
import com.monstaring.model.ShopProduct;
import com.monstaring.service.ShopService;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;
import java.util.stream.Collectors;

/** Cho máy tìm kiếm. Caddy đưa /robots.txt và /sitemap.xml của web khách tới đây. */
@RestController
@RequestMapping("/api/shop")
public class SeoController {

    private final ShopService shop;
    private final String url;

    /** @param url địa chỉ công khai của web khách, trống thì chưa có sitemap */
    public SeoController(ShopService shop, @Value("${shop.url}") String url) {
        this.shop = shop;
        this.url = url.trim().replaceAll("/+$", "");
    }

    @GetMapping(value = "/robots.txt", produces = "text/plain;charset=UTF-8")
    public String robots() {
        return """
                User-agent: *
                Allow: /api/shop/images/
                Allow: /api/shop/products
                Allow: /api/shop/shipping
                Disallow: /api/
                Disallow: /cart
                Disallow: /checkout
                Disallow: /orders
                Disallow: /account
                Disallow: /login
                """ + (url.isEmpty() ? "" : "\nSitemap: " + url + "/sitemap.xml\n");
    }

    @GetMapping(value = "/sitemap.xml", produces = MediaType.APPLICATION_XML_VALUE)
    public String sitemap() throws SQLException {
        if (url.isEmpty()) throw ApiException.notFound("Chưa đặt SHOP_URL");
        String products = shop.products().stream().map(ShopProduct::id).map(id -> entry("/products/" + id)).collect(Collectors.joining());
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n" + entry("/") + entry("/booking") + products + "</urlset>\n";
    }

    private String entry(String path) { return "  <url><loc>" + url.replace("&", "&amp;") + path + "</loc></url>\n"; }
}
