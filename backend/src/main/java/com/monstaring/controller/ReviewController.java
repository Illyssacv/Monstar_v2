package com.monstaring.controller;

import com.monstaring.model.Review;
import com.monstaring.service.ReviewService;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;
import java.util.List;

/** Quản lý xem và ẩn đánh giá của khách. */
@RestController
@RequestMapping("/api/reviews")
@PreAuthorize("hasRole('MANAGER')")
public class ReviewController {

    private final ReviewService service;

    public ReviewController(ReviewService service) { this.service = service; }

    public record HiddenRequest(boolean hidden) {}

    @GetMapping
    public List<Review> recent() throws SQLException {
        return service.recent();
    }

    @PutMapping("/{id}/hidden")
    public Review setHidden(@PathVariable long id, @RequestBody HiddenRequest body) throws SQLException {
        return service.setHidden(id, body.hidden());
    }
}
