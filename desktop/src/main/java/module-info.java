module com.example.demofx {
    requires com.monstaring.shared;
    requires javafx.controls;
    requires java.net.http;
    requires java.prefs;
    requires com.fasterxml.jackson.databind;
    requires com.fasterxml.jackson.datatype.jsr310;

    opens com.example.demofx.ui to javafx.base;

    exports com.example.demofx;
}
