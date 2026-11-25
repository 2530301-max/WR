module com.whatremain.runtime {
    requires transitive com.whatremain.kernel;
    requires com.whatremain.world;
    requires com.whatremain.combat;
    requires com.whatremain.inventory;
    requires com.whatremain.dialogue;

    exports com.whatremain.runtime;
    exports com.whatremain.runtime.command;
    exports com.whatremain.runtime.snapshot;
}
