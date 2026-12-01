package org.natmp3.controller.services.conversion;

import java.util.function.Consumer;

/**
 * ConversionBatch tracks the status of a batch of conversions.
 */
final class ConversionBatch {
    private final String name;
    private final Consumer<ConversionResult> listener;
    private int pending;
    private int completed;
    private int failed;
    private int cancelled;
    private boolean closed;

    /**
     * Constructor for ConversionBatch
     * 
     * @param name     - Name of the conversion batch
     * @param listener - Listener to handle conversion results
     */
    ConversionBatch(String name, Consumer<ConversionResult> listener) {
        this.name = name;
        this.listener = listener;
    }

    /**
     * Registers a new conversion in the batch.
     */
    synchronized void register() {
        pending++;
    }

    /**
     * Marks a conversion as finished.
     * 
     * @param success      - True if the conversion was successful
     * @param wasCancelled - True if the conversion was cancelled
     */
    synchronized void finish(boolean success, boolean wasCancelled) {
        pending--;
        if (wasCancelled)
            cancelled++;
        else if (success)
            completed++;
        else
            failed++;
        notifyIfFinished();
    }

    /**
     * Closes the conversion batch, indicating no more conversions will be
     * registered.
     */
    synchronized void close() {
        closed = true;
        notifyIfFinished();
    }

    /**
     * Notifies the listener if the batch is finished.
     */
    private void notifyIfFinished() {
        if (closed && pending == 0 && (completed > 0 || failed > 0 || cancelled > 0)) {
            closed = false;
            listener.accept(new ConversionResult(name, completed, failed, cancelled, true));
        }
    }
}
