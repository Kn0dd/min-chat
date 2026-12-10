module org.example.min {
    requires javafx.controls;
    requires javafx.fxml;
    requires java.desktop;
    requires tools.jackson.databind;
    requires java.sql;
    requires org.xerial.sqlitejdbc;
    requires spring.security.crypto;
    requires spring.jcl;
    requires org.slf4j;

    opens org.example.min.client.ui to javafx.fxml;
    opens org.example.min.common.protocol to tools.jackson.databind;
    exports org.example.min.client.ui;
    exports org.example.min.client.net;
    exports org.example.min.common.protocol;
    exports org.example.min.common.validation;
    exports org.example.min.server;
    exports org.example.min.server.exception;
}