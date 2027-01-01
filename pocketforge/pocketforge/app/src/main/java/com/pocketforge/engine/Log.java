package com.pocketforge.engine;

/** Progress sink used by the build engine (implemented by the UI console). */
public interface Log {
    void log(String line);

    Log NONE = new Log() {
        @Override
        public void log(String line) {
        }
    };
}
