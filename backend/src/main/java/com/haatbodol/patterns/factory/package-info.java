/**
 * <h2>Pattern 4: Factory Method Pattern</h2>
 *
 * <p>Textbook Gang of Four (GoF) Creational Factory Method pattern matching Lecture 12:</p>
 * <ul>
 *   <li><strong>Product:</strong> {@link com.haatbodol.patterns.factory.MarketplaceNotification}</li>
 *   <li><strong>ConcreteProducts:</strong> {@link com.haatbodol.patterns.factory.PriceDropNotification},
 *       {@link com.haatbodol.patterns.factory.OfferNotification},
 *       {@link com.haatbodol.patterns.factory.DealLockedNotification},
 *       {@link com.haatbodol.patterns.factory.ModerationNotification}</li>
 *   <li><strong>Creator:</strong> {@link com.haatbodol.patterns.factory.NotificationCreator}</li>
 *   <li><strong>ConcreteCreators:</strong> {@code PriceDropNotificationCreator},
 *       {@code OfferReceivedNotificationCreator}, {@code OfferCounteredNotificationCreator},
 *       {@code OfferAcceptedNotificationCreator}, {@code OfferRejectedNotificationCreator},
 *       {@code ModerationNotificationCreator}</li>
 *   <li><strong>Factory Registry (Singleton):</strong> {@link com.haatbodol.patterns.factory.NotificationFactoryRegistry}</li>
 * </ul>
 */
package com.haatbodol.patterns.factory;
