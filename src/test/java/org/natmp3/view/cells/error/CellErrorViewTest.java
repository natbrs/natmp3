package org.natmp3.view.cells.error;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.Locale;
import java.util.ResourceBundle;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;
import org.natmp3.controller.models.ConversionEntry;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.geometry.Bounds;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.layout.StackPane;

/**
 * Unit tests for CellErrorView
 */
public class CellErrorViewTest {

    /**
     * Starts the JavaFX platform for testing.
     * 
     * @throws Exception - if JavaFX platform startup fails
     */
    @BeforeClass
    public static void startJavaFx() throws Exception {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        Assume.assumeTrue(!os.contains("linux") || System.getenv("DISPLAY") != null);
        CountDownLatch started = new CountDownLatch(1);
        try {
            Platform.startup(() -> {
                Platform.setImplicitExit(false);
                started.countDown();
            });
        } catch (IllegalStateException alreadyStarted) {
            started.countDown();
        }
        assertTrue("JavaFX startup timed out", started.await(20, TimeUnit.SECONDS));
    }

    /**
     * Tests that the retry button and logs link stay inside the list cell at different widths.
     * 
     * @throws Exception if the test fails
     */
    @Test
    public void retryAndLogsFitInListAcrossWidths() throws Exception {
        FutureTask<Void> test = new FutureTask<>(() -> {
            for (double width : new double[] { 260, 360, 480 }) {
                ConversionEntry entry = new ConversionEntry("https://example.com");
                entry.setTitle("ERROR: " + "A long conversion error message ".repeat(20));
                entry.setErrorLog("error details");
                ListView<ConversionEntry> list = new ListView<>(FXCollections.observableArrayList(entry));
                list.setCellFactory(ignored -> new ListCell<>() {
                    private final CellErrorView view = new CellErrorView();

                    /**
                     * Updates the cell's graphic based on the provided item and empty state.
                     * 
                     * @param item  - The ConversionEntry item for this cell
                     * @param empty - Whether the cell is empty
                     */
                    @Override
                    protected void updateItem(ConversionEntry item, boolean empty) {
                        super.updateItem(item, empty);
                        if (empty || item == null) {
                            setGraphic(null);
                        } else {
                            view.setError(item, null, () -> {}, null,
                                    ResourceBundle.getBundle("i18n.msg", Locale.ENGLISH));
                            view.updateForCell(this);
                            setGraphic(view.getNode());
                        }
                    }
                });
                StackPane root = new StackPane(list);
                Scene scene = new Scene(root, width, 180);
                for (String css : new String[] { "/styles/buttons.css", "/styles/listview.css" })
                    scene.getStylesheets().add(CellErrorViewTest.class.getResource(css).toExternalForm());
                root.applyCss();
                root.layout();
                Button retry = (Button) list.lookup(".retry-btn");
                Label logs = (Label) list.lookup(".view-logs-link");
                assertNotNull("retry at width " + width, retry);
                assertNotNull("logs at width " + width, logs);
                assertTrue(logs.isVisible());
                Bounds listBounds = list.localToScene(list.getBoundsInLocal());
                Bounds retryBounds = retry.localToScene(retry.getBoundsInLocal());
                Bounds iconBounds = retry.getGraphic().localToScene(retry.getGraphic().getBoundsInLocal());
                Bounds logsBounds = logs.localToScene(logs.getBoundsInLocal());
                assertTrue("retry overflows at " + width, retryBounds.getMaxX() <= listBounds.getMaxX() + 0.5);
                assertTrue("icon overflows at " + width, iconBounds.getMaxX() <= retryBounds.getMaxX() + 0.5);
                assertTrue("logs overlap retry at " + width, logsBounds.getMaxX() <= retryBounds.getMinX());
            }
            return null;
        });
        Platform.runLater(test);
        test.get(30, TimeUnit.SECONDS);
    }
}
