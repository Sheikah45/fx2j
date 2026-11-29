package io.github.sheikah45.fx2j.compiler;

/**
 * Receives the log output of the {@link Fx2jIncrementalCompiler}, so each build tool can route it to its own logging.
 */
public interface Fx2jLogger {

    /**
     * Logs details that are only useful when investigating the compilation.
     *
     * @param message the message to log
     */
    void debug(String message);

    /**
     * Logs details that are only useful when investigating the compilation.
     *
     * @param message   the message to log
     * @param throwable the exception that caused the message
     */
    void debug(String message, Throwable throwable);

    /**
     * Logs the progress of the compilation.
     *
     * @param message the message to log
     */
    void info(String message);

    /**
     * Logs the progress of the compilation, such as why it could not be incremental.
     *
     * @param message   the message to log
     * @param throwable the exception that caused the message
     */
    void info(String message, Throwable throwable);

    /**
     * Logs a problem that does not fail the compilation, such as an fxml file that failed to compile when the
     * compilation is not strict.
     *
     * @param message the message to log
     */
    void warn(String message);
}
