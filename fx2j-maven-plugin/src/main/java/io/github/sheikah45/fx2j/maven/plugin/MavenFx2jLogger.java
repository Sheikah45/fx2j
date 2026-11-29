package io.github.sheikah45.fx2j.maven.plugin;

import io.github.sheikah45.fx2j.compiler.Fx2jLogger;
import org.apache.maven.plugin.logging.Log;
import org.jspecify.annotations.NullMarked;

/**
 * Routes the log output of the fx2j compiler to the Maven log.
 */
@NullMarked
final class MavenFx2jLogger implements Fx2jLogger {

    private final Log log;

    MavenFx2jLogger(Log log) {
        this.log = log;
    }

    @Override
    public void debug(String message) {
        log.debug(message);
    }

    @Override
    public void debug(String message, Throwable throwable) {
        log.debug(message, throwable);
    }

    @Override
    public void info(String message) {
        log.info(message);
    }

    @Override
    public void info(String message, Throwable throwable) {
        // Stack traces are only useful when debugging, so they are not printed at the info level
        log.info(message);
        log.debug(throwable);
    }

    @Override
    public void warn(String message) {
        log.warn(message);
    }
}
