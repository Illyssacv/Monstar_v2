module com.example.demofx {
    requires javafx.controls;
    requires java.sql;
    requires java.net.http;
    requires jdk.httpserver;

    requires com.zaxxer.hikari;
    requires org.postgresql.jdbc;
    requires com.fasterxml.jackson.databind;
    requires com.fasterxml.jackson.datatype.jsr310;
    requires de.mkammerer.argon2;
    requires de.mkammerer.argon2.nolibs;
    requires org.slf4j;

    opens com.example.demofx to com.fasterxml.jackson.databind;
    opens com.example.demofx.api to com.fasterxml.jackson.databind;
    opens com.example.demofx.ui to javafx.base;

    opens com.monstaring.model to com.fasterxml.jackson.databind, javafx.base;
    opens com.monstaring.dto to com.fasterxml.jackson.databind;

    exports com.example.demofx;
    exports com.monstaring;
    exports com.monstaring.model;
    exports com.monstaring.dto;
}
