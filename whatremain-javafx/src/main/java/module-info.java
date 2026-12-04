module com.whatremain.javafx {
    requires com.whatremain.kernel;
    requires com.whatremain.runtime;

    requires javafx.base;
    requires javafx.graphics;
    requires javafx.controls;

    exports com.whatremain.javafx;
    exports com.whatremain.javafx.iso;
    exports com.whatremain.javafx.input;
    exports com.whatremain.javafx.input.binding;
    exports com.whatremain.javafx.asset;
    exports com.whatremain.javafx.render;
    exports com.whatremain.javafx.ui;
    exports com.whatremain.javafx.ui.cutscene;
    exports com.whatremain.javafx.ui.screens;
}
