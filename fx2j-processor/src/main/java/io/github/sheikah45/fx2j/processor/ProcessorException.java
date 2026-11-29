package io.github.sheikah45.fx2j.processor;

/**
 * Thrown when an fxml element cannot be processed into Java code.
 */
public class ProcessorException extends RuntimeException {

    /**
     * The fxml of the element that could not be processed.
     */
    private final String node;

    /**
     * Creates an exception for an fxml element that could not be processed.
     *
     * @param cause what went wrong
     * @param node  the fxml of the element that could not be processed
     */
    public ProcessorException(Throwable cause, String node) {
        super(cause);
        this.node = node;
    }

    /**
     * Returns the fxml of the element that could not be processed.
     *
     * @return the fxml of the element that could not be processed
     */
    public String getNode() {
        return node;
    }
}
