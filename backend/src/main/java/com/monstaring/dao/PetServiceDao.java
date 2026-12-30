package com.monstaring.dao;

import com.monstaring.model.HotelRoom;
import com.monstaring.model.PetService;

import org.springframework.stereotype.Repository;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/** Bảng services và hotel_rooms. */
@Repository
public class PetServiceDao {

    private static final String SELECT = "SELECT id, name, kind, minutes, price_small, price_medium, price_large, online FROM services WHERE NOT deleted";

    public List<PetService> findAll(Connection c) throws SQLException {
        return Sql.query(c, SELECT + " ORDER BY kind, name", PetServiceDao::map);
    }

    public Optional<PetService> findById(Connection c, int id) throws SQLException {
        return Sql.query(c, SELECT + " AND id = ?", PetServiceDao::map, id).stream().findFirst();
    }

    public int insert(Connection c, PetService s) throws SQLException {
        return Sql.query(c, """
                INSERT INTO services (name, kind, minutes, price_small, price_medium, price_large, online)
                VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING id
                """, rs -> rs.getInt(1), s.name(), s.kind(), s.minutes(), s.priceSmall(), s.priceMedium(), s.priceLarge(), s.online()).getFirst();
    }

    /** Không đổi được loại dịch vụ: lịch cũ đang dùng nó. */
    public boolean update(Connection c, int id, PetService s) throws SQLException {
        return Sql.update(c, """
                UPDATE services SET name = ?, minutes = ?, price_small = ?, price_medium = ?, price_large = ?, online = ?
                WHERE id = ? AND kind = ? AND NOT deleted
                """, s.name(), s.minutes(), s.priceSmall(), s.priceMedium(), s.priceLarge(), s.online(), id, s.kind()) == 1;
    }

    public boolean delete(Connection c, int id) throws SQLException {
        return Sql.update(c, "UPDATE services SET deleted = TRUE WHERE id = ? AND NOT deleted", id) == 1;
    }

    public List<HotelRoom> findRooms(Connection c) throws SQLException {
        return Sql.query(c, "SELECT id, name FROM hotel_rooms WHERE NOT deleted ORDER BY name, id", rs -> new HotelRoom(rs.getInt(1), rs.getString(2)));
    }

    public int insertRoom(Connection c, String name) throws SQLException {
        return Sql.query(c, "INSERT INTO hotel_rooms (name) VALUES (?) RETURNING id", rs -> rs.getInt(1), name).getFirst();
    }

    /** Khóa các phòng đang dùng theo id tăng dần, để hai người đặt cùng lúc không cùng chọn một phòng. */
    public List<HotelRoom> lockRooms(Connection c) throws SQLException {
        return Sql.query(c, "SELECT id, name FROM hotel_rooms WHERE NOT deleted ORDER BY id FOR NO KEY UPDATE", rs -> new HotelRoom(rs.getInt(1), rs.getString(2)));
    }

    public boolean deleteRoom(Connection c, int id) throws SQLException {
        return Sql.update(c, "UPDATE hotel_rooms SET deleted = TRUE WHERE id = ? AND NOT deleted", id) == 1;
    }

    private static PetService map(ResultSet rs) throws SQLException {
        return new PetService(rs.getInt("id"), rs.getString("name"), rs.getString("kind"), rs.getObject("minutes", Integer.class),
                rs.getBigDecimal("price_small"), rs.getBigDecimal("price_medium"), rs.getBigDecimal("price_large"), rs.getBoolean("online"));
    }
}
