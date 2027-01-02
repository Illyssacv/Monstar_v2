package com.monstaring.model;

import java.util.List;

/** Các phòng khách sạn thú cưng và lịch ở trong khoảng ngày đang xem. */
public record HotelBoard(List<HotelRoom> rooms, List<Appointment> stays) {}
