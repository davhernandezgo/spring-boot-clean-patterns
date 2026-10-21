package com.davhernandezgo.cleanpatterns.domain.model;

import java.util.Objects;
import java.util.UUID;

public class OrderItem {
    private final String id;
    private final String productId;
    private final String productName;
    private final Money unitPrice;
    private final int quantity;

    public OrderItem(String id, String productId, String productName, Money unitPrice, int quantity) {
        this.id = id != null ? id : UUID.randomUUID().toString();
        this.productId = Objects.requireNonNull(productId, "ProductId cannot be null");
        this.productName = Objects.requireNonNull(productName, "ProductName cannot be null");
        this.unitPrice = Objects.requireNonNull(unitPrice, "UnitPrice cannot be null");
        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantity must be greater than zero");
        }
        this.quantity = quantity;
    }

    public Money calculateSubtotal() {
        return unitPrice.multiply(quantity);
    }

    public String getId() { return id; }
    public String getProductId() { return productId; }
    public String getProductName() { return productName; }
    public Money getUnitPrice() { return unitPrice; }
    public int getQuantity() { return quantity; }
}
