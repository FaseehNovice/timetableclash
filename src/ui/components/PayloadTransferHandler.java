package ui.components;

import javax.swing.JComponent;
import javax.swing.TransferHandler;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.Transferable;
import java.util.function.Supplier;

/** Exports a text payload (see {@code ui.DragPayload}) when a drag starts. */
public final class PayloadTransferHandler extends TransferHandler {
    private final Supplier<String> payload;
    private final int actions;
    private final Runnable onDone;

    public PayloadTransferHandler(Supplier<String> payload, int actions, Runnable onDone) {
        this.payload = payload;
        this.actions = actions;
        this.onDone = onDone;
    }

    @Override
    public int getSourceActions(JComponent component) {
        return actions;
    }

    @Override
    protected Transferable createTransferable(JComponent component) {
        String value = payload.get();
        return value == null ? null : new StringSelection(value);
    }

    @Override
    protected void exportDone(JComponent source, Transferable data, int action) {
        if (onDone != null) {
            onDone.run();
        }
    }
}
