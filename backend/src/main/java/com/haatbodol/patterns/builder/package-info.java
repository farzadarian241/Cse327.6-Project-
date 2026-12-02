/**
 * <h2>Pattern 6: Builder Pattern</h2>
 *
 * <p>Textbook Gang of Four (GoF) Creational Builder pattern matching Lecture 15:</p>
 * <ul>
 *   <li><strong>Builder:</strong> {@link com.haatbodol.patterns.builder.SqlQueryBuilder}</li>
 *   <li><strong>ConcreteBuilders:</strong> {@link com.haatbodol.patterns.builder.ListingQueryBuilder}
 *       (public {@code AVAILABLE} scope) and
 *       {@link com.haatbodol.patterns.builder.ModerationListingQueryBuilder} (all-status moderation scope)</li>
 *   <li><strong>Director:</strong> {@link com.haatbodol.patterns.builder.ListingQueryDirector}</li>
 *   <li><strong>Product:</strong> {@link com.haatbodol.patterns.builder.BuiltSqlQuery}</li>
 * </ul>
 */
package com.haatbodol.patterns.builder;
