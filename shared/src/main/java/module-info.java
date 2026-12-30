/** Model, DTO và logger dùng chung cho backend và app JavaFX. */
module com.monstaring.shared {
    requires com.fasterxml.jackson.annotation;
    requires org.slf4j;

    exports com.monstaring.model;
    exports com.monstaring.dto;
    exports com.monstaring.log;

    // Jackson và bảng JavaFX đọc các record này bằng reflection
    opens com.monstaring.model;
    opens com.monstaring.dto;
}
