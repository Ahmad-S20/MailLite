module com.example.maillite {
    requires javafx.controls;
    requires javafx.fxml;
    requires java.desktop;

    opens com.example.maillite to javafx.fxml;
    exports com.example.maillite;
}