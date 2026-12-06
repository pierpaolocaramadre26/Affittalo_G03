package it.unicas.se.affittalo.service;

import java.math.BigDecimal;
import java.time.LocalDate;

import it.unicas.se.affittalo.model.Item;

public record BookingSummary(Item item, LocalDate startDate, LocalDate endDate, long days,
                             BigDecimal pricePerDay, BigDecimal rentalTotal, BigDecimal deposit,
                             BigDecimal totalToPay) {
}
