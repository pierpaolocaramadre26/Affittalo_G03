package it.unicas.se.affittalo.gui;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.function.Consumer;

import it.unicas.se.affittalo.model.Item;
import javafx.geometry.Rectangle2D;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;

public class ItemCard extends VBox {

    static final double WIDTH = 220;
    static final double COVER_HEIGHT = 150;

    static final String CARD_STYLE = "scheda-annuncio";

    private static final double TEXT_PADDING = 24;
    private static final double CORNER = 24;

    private static final NumberFormat EURO = NumberFormat.getCurrencyInstance(Locale.ITALY);

    private final Item item;
    private final ImageView coverView = new ImageView();
    private final VBox text;

    public ItemCard(Item item, Image cover) {
        this.item = item;

        coverView.setFitWidth(WIDTH);
        coverView.setFitHeight(COVER_HEIGHT);
        coverView.setPreserveRatio(true);
        coverView.setSmooth(true);
        Rectangle clip = new Rectangle(WIDTH, COVER_HEIGHT);
        clip.setArcWidth(CORNER);
        clip.setArcHeight(CORNER);
        coverView.setClip(clip);
        setCover(cover);

        Label title = new Label(item.getTitle());
        title.getStyleClass().add("titolo-scheda");
        title.setWrapText(true);
        title.setMaxWidth(WIDTH - TEXT_PADDING);

        Label price = new Label(formatPricePerDay(item.getPricePerDay()));
        price.getStyleClass().add("prezzo-scheda");

        Label city = new Label(item.getCity().toString());
        city.getStyleClass().add("citta-scheda");

        text = new VBox(4, title, price, city);
        text.getStyleClass().add("testo-scheda");

        getChildren().addAll(coverView, text);
        getStyleClass().add(CARD_STYLE);
        setPrefWidth(WIDTH);
        setMinWidth(WIDTH);
        setMaxWidth(WIDTH);
        setCursor(Cursor.HAND);
    }

    public Item getItem() {
        return item;
    }

    public void setCover(Image cover) {
        coverView.setImage(cover);
        if (cover == null || cover.getWidth() <= 0 || cover.getHeight() <= 0) {
            coverView.setViewport(null);
            return;
        }
        coverView.setViewport(topViewport(cover.getWidth(), cover.getHeight(), WIDTH, COVER_HEIGHT));
    }

    public void setOnItemSelected(Consumer<Item> handler) {
        setOnMouseClicked(click -> handler.accept(item));
    }

    public void addAction(Node action) {
        text.getChildren().add(action);
    }

    static Image toImage(byte[] bytes, Image placeholder) {
        if (bytes == null || bytes.length == 0) {
            return placeholder;
        }
        Image image = new Image(new ByteArrayInputStream(bytes));
        // Bytes that are not a readable image: the placeholder is shown instead.
        if (image.isError() || image.getWidth() <= 0) {
            return placeholder;
        }
        return image;
    }

    static Rectangle2D topViewport(double imageWidth, double imageHeight, double boxWidth, double boxHeight) {
        double scale = Math.max(boxWidth / imageWidth, boxHeight / imageHeight);
        double width = boxWidth / scale;
        double height = boxHeight / scale;
        return new Rectangle2D((imageWidth - width) / 2, 0, width, height);
    }

    static String formatEuro(BigDecimal amount) {
        return EURO.format(amount);
    }

    static String formatPricePerDay(BigDecimal amount) {
        return formatEuro(amount) + " al giorno";
    }
}
