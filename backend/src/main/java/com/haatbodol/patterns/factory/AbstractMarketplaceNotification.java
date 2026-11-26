package com.haatbodol.patterns.factory;

/**
 * <h2>Pattern 4: Factory Pattern — {@code AbstractMarketplaceNotification}</h2>
 *
 * <p>Shared base class for concrete {@link MarketplaceNotification} products,
 * enforcing field normalization and column length invariants for MySQL persistence.</p>
 */
public abstract class AbstractMarketplaceNotification implements MarketplaceNotification {

    private static final int MAX_TITLE_LENGTH = 160;
    private static final int MAX_ACTION_URL_LENGTH = 255;

    private final Long userId;
    private final Long listingId;
    private final String notificationType;
    private final String deliveryChannel;
    private final String title;
    private final String messageBody;
    private final String actionUrl;

    protected AbstractMarketplaceNotification(
            Long userId,
            Long listingId,
            String notificationType,
            String deliveryChannel,
            String title,
            String messageBody,
            String actionUrl
    ) {
        this.userId = userId;
        this.listingId = listingId;
        this.notificationType = notificationType != null ? notificationType.trim() : "GENERAL";
        this.deliveryChannel = "EMAIL".equalsIgnoreCase(deliveryChannel) ? "EMAIL" : "IN_APP";
        this.title = clamp(title, MAX_TITLE_LENGTH, "Marketplace Notification");
        this.messageBody = (messageBody != null && !messageBody.isBlank())
                ? messageBody.trim()
                : "You have a new update on HaatBodol.";
        this.actionUrl = clamp(actionUrl, MAX_ACTION_URL_LENGTH, "/dashboard");
    }

    @Override
    public Long getUserId() {
        return userId;
    }

    @Override
    public Long getListingId() {
        return listingId;
    }

    @Override
    public String getNotificationType() {
        return notificationType;
    }

    @Override
    public String getDeliveryChannel() {
        return deliveryChannel;
    }

    @Override
    public String getTitle() {
        return title;
    }

    @Override
    public String getMessageBody() {
        return messageBody;
    }

    @Override
    public String getActionUrl() {
        return actionUrl;
    }

    private static String clamp(String value, int maxLen, String fallback) {
        String text = (value != null && !value.isBlank()) ? value.trim() : fallback;
        if (text.length() <= maxLen) {
            return text;
        }
        return text.substring(0, maxLen - 3) + "...";
    }
}
