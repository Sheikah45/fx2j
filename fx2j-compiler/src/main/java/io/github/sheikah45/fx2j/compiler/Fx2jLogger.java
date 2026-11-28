package io.github.sheikah45.fx2j.compiler;

/**
 * Receives the log output of the {@link Fx2jIncrementalCompiler}, so each build tool can route it to its own logging.
 */
public interface Fx2jLogger {

    void debug(String message);

    void debug(String message, Throwable throwable);

    void info(String message);

    void info(String message, Throwable throwable);

    void warn(String message);
}
