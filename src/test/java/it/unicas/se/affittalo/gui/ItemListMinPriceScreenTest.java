package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import it.unicas.se.affittalo.error.InvalidSearchException;
import it.unicas.se.affittalo.service.AuthService;
import it.unicas.se.affittalo.service.CatalogService;
import it.unicas.se.affittalo.service.SearchFilters;
import it.unicas.se.affittalo.service.SearchService;
import javafx.application.Platform;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;

/**
 * «Prezzo minimo» in the filter bar of the list, and the dates typed in
 * «Dal» and «Al». The screen is loaded from elenco.fxml with JavaFX started by
 * Monocle headless (no window); the services are Mockito stubs.
 */
@DisplayName("List screen: minimum price and typed dates")
class ItemListMinPriceScreenTest {

    private static final long TIMEOUT_SECONDS = 10;

    @BeforeAll
    static void startJavaFx() throws InterruptedException {
        System.setProperty("glass.platform", "Monocle");
        System.setProperty("monocle.platform", "Headless");
        System.setProperty("prism.order", "sw");
        System.setProperty("java.awt.headless", "true");
        CountDownLatch started = new CountDownLatch(1);
        try {
            Platform.startup(() -> started.countDown());
        } catch (IllegalStateException alreadyStarted) {
            started.countDown();
        }
        assertTrue(started.await(TIMEOUT_SECONDS, TimeUnit.SECONDS), "JavaFX did not start");
        Platform.setImplicitExit(false);
    }

    @Test
    @DisplayName("the minimum price typed in the field reaches the search, with comma or point")
    void minPriceSearched() throws Exception {
        SearchService search = search();
        ItemListController controller = load(search);

        onFx(() -> {
            text(controller, "minPriceField").setText("10,50");
            text(controller, "maxPriceField").setText("30");
            return null;
        });

        SearchFilters last = lastFilters(search);
        assertEquals(0, new BigDecimal("10.50").compareTo(last.minPrice()));
        assertEquals(0, new BigDecimal("30").compareTo(last.maxPrice()));
    }

    @Test
    @DisplayName("a word in «Prezzo minimo»: the message under the filters and the red border on that field")
    void minPriceNotANumber() throws Exception {
        ItemListController controller = load(search());

        onFx(() -> {
            text(controller, "minPriceField").setText("dieci");
            return null;
        });

        Label error = (Label) ReflectionTestUtils.getField(controller, "searchError");
        assertTrue(error.isVisible());
        assertEquals(ItemListController.PRICE_NOT_A_NUMBER, error.getText());
        assertTrue(text(controller, "minPriceField").getStyleClass().contains(Forms.ERROR_STYLE));
        assertFalse(text(controller, "maxPriceField").getStyleClass().contains(Forms.ERROR_STYLE));
    }

    @Test
    @DisplayName("«Azzera filtri» empties «Prezzo minimo» too")
    void resetClearsMin() throws Exception {
        SearchService search = search();
        ItemListController controller = load(search);

        onFx(() -> {
            text(controller, "minPriceField").setText("12");
            ReflectionTestUtils.invokeMethod(controller, "onResetFilters");
            return null;
        });

        assertEquals("", text(controller, "minPriceField").getText());
        assertNull(lastFilters(search).minPrice());
    }

    @Test
    @DisplayName("«Dal» and «Al» accept a date typed «gg/mm/aaaa»")
    void typedDates() throws Exception {
        SearchService search = search();
        ItemListController controller = load(search);

        onFx(() -> {
            picker(controller, "fromPicker").getEditor().setText("10/12/2026");
            picker(controller, "toPicker").getEditor().setText("12/12/2026");
            return null;
        });

        SearchFilters last = lastFilters(search);
        assertEquals(LocalDate.of(2026, 12, 10), last.from());
        assertEquals(LocalDate.of(2026, 12, 12), last.to());
    }

    // =================================================================== helpers

    private static SearchService search() throws InvalidSearchException {
        SearchService search = mock(SearchService.class);
        when(search.search(any())).thenReturn(List.of());
        when(search.coverThumbnails(any())).thenReturn(Map.of());
        return search;
    }

    private static ItemListController load(SearchService search) throws Exception {
        CatalogService catalog = mock(CatalogService.class);
        when(catalog.categories()).thenReturn(List.of());
        when(catalog.cities()).thenReturn(List.of());
        AuthService auth = mock(AuthService.class);
        when(auth.currentUser()).thenReturn(Optional.empty());
        ItemListController controller = new ItemListController(search, catalog, auth, item -> { });
        onFx(() -> Navigator.load(ItemListController.FXML_FILE, controller));
        return controller;
    }

    private static SearchFilters lastFilters(SearchService search) throws InvalidSearchException {
        ArgumentCaptor<SearchFilters> filters = ArgumentCaptor.forClass(SearchFilters.class);
        verify(search, atLeastOnce()).search(filters.capture());
        return filters.getValue();
    }

    private static TextField text(ItemListController controller, String name) {
        return (TextField) ReflectionTestUtils.getField(controller, name);
    }

    private static DatePicker picker(ItemListController controller, String name) {
        return (DatePicker) ReflectionTestUtils.getField(controller, name);
    }

    private static <T> T onFx(Callable<T> work) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(work.call());
            } catch (Throwable failure) {
                result.completeExceptionally(failure);
            }
        });
        return result.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }
}
