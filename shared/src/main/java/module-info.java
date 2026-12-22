/** Model và DTO dùng chung cho backend và app JavaFX. */
module com.monstaring.shared {
    requires com.fasterxml.jackson.annotation;

    exports com.monstaring.model;
    exports com.monstaring.dto;

    // Jackson và bảng JavaFX đọc các record này bằng reflection
    opens com.monstaring.model;
    opens com.monstaring.dto;
}
