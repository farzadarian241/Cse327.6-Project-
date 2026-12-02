# Project Implementation Plan: HaatBodol (হাতবদল) — Peer-to-Peer Campus Used Goods Marketplace

---

## 1. Project Overview and Objectives

### 1.1 Project Background
**HaatBodol (হাতবদল)**—which translates from Bangla to *"changing hands"*—is a peer-to-peer (P2P) second-hand e-commerce web application built for university students and local residents to buy and sell pre-owned **Electronic Devices**, **Furniture**, and **Clothing** (organized across hierarchical subcategories and campus meetup zones).

General classifieds and social media buy/sell groups suffer from inconsistent pricing, unrealistic lowball offers, stagnant unsold listings, and premature exposure of personal phone numbers and home addresses. HaatBodol addresses these problems by combining a structured commercial marketplace UI with automated pricing, constrained bargaining, automated Dutch-auction markdowns, privacy-protected contact unmasking, and 10 Gang of Four (GoF) Java design patterns.

### 1.2 Core Project Objectives
1. **Fair & Transparent Pricing (Dynamic Depreciation Estimator):** Compute a recommended resale price window (`suggestedMin`, `suggestedMax`, `baselinePrice`, `depreciationPercentage`, and human-readable explanation) from category, original retail price, age in months, and physical condition (`Like New`, `Good`, `Fair`, `Needs Repair`).
2. **Structured, Anti-Lowball Bargaining ("Make an Offer" Slider):** Constrain Round 1 buyer offers strictly between **70% and 85%** of `current_asking_price` (`15%–30%` discount) and enforce a maximum of **3 negotiation rounds** (`INITIAL_OFFER` → `COUNTER_OFFER` → final response).
3. **Automated Clearance of Stagnant Inventory (Auto-Drop Dutch Auction Engine):** Allow sellers to enable automated periodic markdowns with a mandatory **Minimum Reserve Price** (`min_reserve_price < current_asking_price`). Every scheduled cycle (default 168-hour interval, 5% drop), due `AVAILABLE` listings drop in price, clamp at the reserve floor (`is_halted = 1` when reached), and notify watchlisted buyers across in-app and email channels.
4. **Privacy-First Deal Locking & Community Trust:** Mask `seller_phone`, `seller_email`, and exact `seller_address` on public listing pages (`GET /api/listings/{id}`). Unlock full contact details and Direct Chat only for the listing owner, an active `ADMIN`, or a matched buyer with an `ACCEPTED` negotiation or `transaction_orders` record. Support `.edu` / `.edu.bd` institutional email verification (**Campus Verified** badge) and mutual **1–5 star** post-handover reviews.
5. **Dual-Role & Multi-Channel E-Commerce Flow:** Allow standard accounts to toggle between `BUYER` and `SELLER` roles without logging out, browse hierarchical category and campus-zone trees, manage a Watchlist and seller-grouped Shopping Cart, check out with multiple payment adapters (`CASH_ON_HANDOVER`, `MOBILE_BANKING`, `CARD`), track orders, and administer reports/users/auctions via `/admin`.

### 1.3 User Roles
- **Sellers:** Publish categorized listings with up to 5 `Thumbnailator`-compressed images, consult the Strategy-based Depreciation Estimator, configure Auto-Drop reserve prices, respond to 3-round offers, confirm order handovers (`SOLD`), and rate buyers.
- **Buyers:** Browse faceted search results, inspect hierarchical category/location trees, bookmark items to Watchlist, submit 70%–85% slider offers or buy directly via Cart/Checkout, chat with matched sellers, and rate sellers.
- **Administrators (`account_type = 'ADMIN'`):** Monitor platform KPIs, review and resolve `moderation_reports` (`DISMISSED` or `ACTION_TAKEN` hiding listings via `ListingAccessProxy`), suspend/ban/reactivate user accounts, and manually run or time-simulate Auto-Drop cycles.

---

## 2. Technology Stack and Architecture

### 2.1 Technology Stack
| Layer | Technology / Tool | Specification |
| :--- | :--- | :--- |
| **Frontend Framework** | **Next.js `14.2.15` (App Router)** | JavaScript-only (`src/app/`), running on `http://localhost:3000`. `next.config.mjs` rewrites `/api/:path*` to `http://127.0.0.1:8080/api/:path*` (configurable via `BACKEND_API_URL`) and sets `images: { unoptimized: true }`. |
| **Frontend Library** | **React `18.3.1`** | Functional components, React Hooks, `AuthContext`, and `CartContext`. |
| **Frontend Language** | **JavaScript (ES6+)** | Strictly `.js` and `.jsx` files in `src/` with `jsconfig.json` (`@/*` → `./src/*`). Zero TypeScript files. |
| **Styling & Icons** | **Tailwind CSS `3.4.14` + `lucide-react`** | Utility-first styling (`tailwind.config.js`, `postcss.config.js`, `src/app/globals.css`). |
| **Backend Framework** | **Java 17 + Spring Boot `3.4.5`** | Located in `backend/`, built via Maven Wrapper (`./mvnw`), running on `http://localhost:8080`. Excludes `DataSourceAutoConfiguration` so `DatabasePool` owns JDBC pooling exclusively. |
| **Database & Pooling** | **MySQL (`haatbodol_db`) + `mysql-connector-j` + HikariCP** | 14 relational InnoDB tables on `127.0.0.1:3306`. Parameterized JDBC `PreparedStatement` queries managed via the `DatabasePool` Singleton (`maxPoolSize = 10`). |
| **Security & Auth** | **`spring-security-crypto` + `jjwt` `0.12.6`** | BCrypt password hashing (`PasswordService`) and stateless HS256 JWT tokens (`JwtService`) stored in an HTTP-only cookie (`haatbodol_session`). |
| **Image Processing** | **`Thumbnailator` `0.4.20`** | Server-side image validation, resizing, and compression (`ImageUploadService`) writing to `public/uploads/listings/`. |
| **Backend Testing** | **JUnit 5 + Mockito (`spring-boot-starter-test`)** | 11 test classes (47 unit tests) covering all 10 design patterns and security services. |
| **Dev Launcher** | **`start.py` (Python 3)** | Checks MySQL (`127.0.0.1:3306`), installs `node_modules` if absent, launches Spring Boot (`:8080`) and Next.js (`:3000`), and opens the browser. |

### 2.2 High-Level Architecture
```text
Browser (React UI, .jsx)
   │  Fetch API (/api/*)
   ▼
Next.js App Router (:3000)  ── next.config.mjs rewrite (/api/:path*) ──▶  Spring Boot REST API (:8080)
                                                                              │
                                                                 12 @RestController classes
                                                                              │
                                                                 10 GoF Design Pattern Packages
                                                                 (backend/src/main/java/com/haatbodol/patterns/*)
                                                                              │
                                                                 DatabasePool (HikariCP Singleton)
                                                                              ▼
                                                                 MySQL Database (haatbodol_db, 14 tables)
```

### 2.3 Core Architectural Policies
- **Strict English UI Policy (Bangla Brand Logo Only):** All navigation, labels, forms, categories, validation messages, notifications, and admin tools are written in English. Only the brand logo in the header/footer uses the Bangla name **`হাতবদল`** alongside `HaatBodol`.
- **Frontend/Backend Separation:** All REST APIs, JWT/BCrypt security, image compression, and all 10 GoF Java design patterns reside exclusively in `backend/`; `src/` holds only JavaScript React UI pages, components, and contexts.
- **No Heavy ORM:** Direct parameterized JDBC (`PreparedStatement`) is used across controllers, subsystems, and builders to keep SQL transparent, injection-safe, and aligned with the GoF pattern boundaries.

---

## 3. Implemented Design Patterns (10 GoF Patterns)

All 10 GoF design patterns live under `backend/src/main/java/com/haatbodol/patterns/` and follow textbook GoF roles:

| # | Pattern | Classification | Package (`com.haatbodol.patterns.*`) | GoF Participants & Implemented Classes |
| :- | :--- | :--- | :--- | :--- |
| **1** | **Singleton** | Creational | `singleton/` | **Singletons:** `DatabasePool` (HikariCP pool, DCL `getInstance()`), `AutoDropScheduler` (pure GoF DCL Singleton with private constructor & `AtomicBoolean` lock) + `AutoDropSchedulerSpringBridge` (`@Component` wiring Spring `@Scheduled` and `MarketplaceEventSubject` into `AutoDropScheduler.getInstance()`). |
| **2** | **Strategy** | Behavioral | `strategy/` | **Strategy:** `DepreciationStrategy` (`interface`) • **ConcreteStrategies:** `ElectronicsDepreciationStrategy`, `FurnitureDepreciationStrategy`, `ClothingDepreciationStrategy` (implement `DepreciationStrategy` directly, sharing math via `DepreciationValuationHelper`) • **Context:** `DepreciationContext` (`setStrategy`, `getStrategy`, `calculate`) • **Resolver:** `DepreciationStrategyResolver`. |
| **3** | **Observer** | Behavioral | `observer/` | **Subject:** `MarketplaceSubject` (`interface`) • **ConcreteSubject:** `MarketplaceEventSubject` (`CopyOnWriteArrayList`, Spring auto-wires all `MarketplaceObserver` beans) • **Observer:** `MarketplaceObserver` (`interface`) • **ConcreteObservers:** `InAppNotificationObserver` (writes `IN_APP` rows to MySQL `notifications`), `EmailGatewayObserver` (logs simulated `EMAIL` dispatches). |
| **4** | **Factory Method** | Creational | `factory/` | **Product:** `MarketplaceNotification` (`interface`), `AbstractMarketplaceNotification` • **ConcreteProducts:** `PriceDropNotification`, `OfferNotification`, `DealLockedNotification`, `ModerationNotification` • **Creator:** `NotificationCreator` (`abstract class` with `factoryMethod(...)`) • **ConcreteCreators:** `PriceDropNotificationCreator`, `OfferReceivedNotificationCreator`, `OfferCounteredNotificationCreator`, `OfferAcceptedNotificationCreator`, `OfferRejectedNotificationCreator`, `ModerationNotificationCreator` • **Singleton Registry:** `NotificationFactoryRegistry` + thin delegate `NotificationFactory`. |
| **5** | **Facade** | Structural | `facade/` | **Facade:** `DealCheckoutFacade` (`acceptOfferAndLockDeal`, `completeOrderCheckout`, `DealCheckoutException`) • **Subsystems:** `NegotiationSubsystem`, `ListingInventorySubsystem`, `CartSubsystem`, `DirectChatSubsystem`, `OrderRecordSubsystem`, plus `PaymentGatewayRegistry` and `MarketplaceEventSubject`. |
| **6** | **Builder** | Creational | `builder/` | **Builder:** `SqlQueryBuilder` (`interface`) • **ConcreteBuilders:** `ListingQueryBuilder` (`AVAILABLE` marketplace scope), `ModerationListingQueryBuilder` (all-status moderation scope), sharing assembly via `ListingSqlAssemblySupport` • **Director:** `ListingQueryDirector` (`setBuilder`, `constructDefaultBrowse`, `constructAutoDropFeed`, `constructFilteredSearch`) • **Product:** `BuiltSqlQuery` + criteria `ListingSearchCriteria`. |
| **7** | **Proxy** | Structural | `proxy/` | **Subject:** `ListingAccessService` (`interface`) • **RealSubject:** `RealListingAccessService` • **Protection Proxy:** `ListingAccessProxy` (`@Primary`, hides `HIDDEN` listings, masks `seller_phone`/`seller_address`/`seller_email` unless owner/admin/matched buyer, guards `updateListing`/`deleteListing` with 401/403) • **Exception:** `ListingAccessException`. |
| **8** | **Decorator** | Structural | `decorator/` | **Component:** `ListingPresentationComponent` (`interface`) • **ConcreteComponent:** `BaseListingComponent` (empty decorators map, field normalization, photographic category image fallback) • **Decorator:** `ListingPresentationDecorator` (`abstract class` delegating to `wrappedComponent`) • **ConcreteDecorators:** `SavingsBadgeDecorator`, `AutoDropCountdownDecorator`, `CampusVerifiedDecorator` (overriding `getDecorators()` directly via `super.getDecorators()`) • **Pipeline:** `ListingDecoratorPipeline`. |
| **9** | **Composite** | Structural | `composite/` | **Cart Tree (9A):** `CartComponent` (`interface`), `SingleListingCartItem` (`Leaf`), `CartBundleComposite` (`Composite` with cycle detection & bundle discount support), `CartHierarchyAssembler` • **Catalog & Location Tree (9B):** `CategoryNode` (`interface`), `LeafCategory` (`Leaf`), `CompositeCategory` (`Composite`), `CatalogHierarchyService`. |
| **10** | **Adapter** | Structural | `adapter/` | **Target:** `PaymentGateway` (`interface`), `PaymentReceipt` (`record`) • **Adaptees:** `BkashMerchantApi`, `CardProcessorClient`, `CashHandoverLedger` • **Object Adapters:** `MobileBankingPaymentAdapter`, `CardPaymentAdapter`, `CashOnHandoverAdapter` • **Registry:** `PaymentGatewayRegistry`. |

---

## 4. Database Schema (14 MySQL Tables)

Defined in `database/schema.sql` (`haatbodol_db`, `utf8mb4_unicode_ci`, `InnoDB`, `ON DELETE CASCADE` on listing/user children, `ON DELETE SET NULL` on category hierarchy parent):

1. `users` — Accounts, BCrypt `password_hash`, `institutional_email`, `is_campus_verified`, `active_role` (`BUYER`/`SELLER`), `account_type` (`USER`/`ADMIN`), `account_status` (`ACTIVE`/`SUSPENDED`/`BANNED`), `average_rating`, `total_reviews`.
2. `categories` — Adjacency list (`category_id`, `parent_id`, `name`, `slug`, `description`) powering `CatalogHierarchyService`.
3. `product_listings` — Listing metadata, `category`, `original_price`, `age_in_months`, `item_condition`, `suggested_min_price`, `suggested_max_price`, `current_asking_price`, `pickup_location`, `listing_status` (`AVAILABLE`/`RESERVED`/`SOLD`/`HIDDEN`), `is_negotiable`, `auto_drop_enabled`.
4. `listing_images` — Up to 5 image URLs per listing (`display_order`, `is_compressed`).
5. `auto_drop_configs` — 1:1 Dutch auction config (`min_reserve_price`, `drop_percentage`, `interval_hours`, `last_drop_at`, `next_drop_at`, `is_halted`).
6. `negotiation_sessions` — 3-round bargaining sessions (`round_count`, `min_slider_price`, `max_slider_price`, `current_offer_amount`, `last_offered_by_id`, `session_status`).
7. `offer_rounds` — Audit trail of each round (`INITIAL_OFFER`, `COUNTER_OFFER`, `ACCEPTED`, `REJECTED`).
8. `direct_chat_messages` — Direct messages unlocked upon offer acceptance (`is_contact_revealed`).
9. `watchlist_items` — Unique `(user_id, listing_id)` buyer bookmarks.
10. `cart_items` — Unique `(user_id, listing_id)` cart items with optional `agreed_price` and `session_id`.
11. `notifications` — Multi-channel alerts (`notification_type`, `delivery_channel`, `title`, `message_body`, `action_url`, `is_read`).
12. `transaction_orders` — Orders (`invoice_number`, unique `listing_id`, `payment_method`, `payment_status`, `delivery_method`, `delivery_status`, `shipping_address`).
13. `user_reviews` — Mutual 1–5 star ratings per order (`uq_review_order_reviewer`).
14. `moderation_reports` — User-submitted listing reports (`OPEN`, `DISMISSED`, `ACTION_TAKEN`).

`database/seed.sql` seeds realistic users (`admin@haatbodol.com`, `tanvir@northsouth.edu`, `nusrat@bracu.ac.bd`, `rafiul.dhaka@gmail.com`, etc. — password `Password123!`), hierarchical `categories`, sample `product_listings`, `listing_images`, `auto_drop_configs` (including due items for immediate testing), `negotiation_sessions`, `watchlist_items`, `cart_items`, `transaction_orders`, `user_reviews`, `notifications`, and `moderation_reports`.

---

## 5. REST API Endpoints (`backend/src/main/java/com/haatbodol/controller/`)

| Controller | Endpoints |
| :--- | :--- |
| `HealthController` | `GET /api/health` |
| `AuthController` | `POST /api/auth/register`, `POST /api/auth/login`, `POST /api/auth/logout`, `GET /api/auth/me`, `PATCH /api/auth/role` |
| `CategoryController` | `GET /api/categories/tree` |
| `ListingController` | `POST /api/listings/estimate-price`, `GET /api/listings`, `GET /api/listings/{id}`, `PATCH /api/listings/{id}`, `DELETE /api/listings/{id}`, `POST /api/listings/{id}/report`, `POST /api/listings` |
| `OfferController` | `GET /api/offers`, `POST /api/offers`, `POST /api/offers/{sessionId}/counter`, `POST /api/offers/{sessionId}/accept`, `POST /api/offers/{sessionId}/reject` |
| `ChatController` | `GET /api/chat/{sessionId}`, `POST /api/chat/{sessionId}` |
| `WatchlistController` | `GET /api/watchlist`, `POST /api/watchlist`, `DELETE /api/watchlist/{listingId}`, `DELETE /api/watchlist` |
| `CartController` | `GET /api/cart`, `POST /api/cart`, `DELETE /api/cart/{listingId}`, `DELETE /api/cart` |
| `OrderController` | `GET /api/orders`, `POST /api/orders`, `PATCH /api/orders/{orderId}/complete`, `POST /api/orders/{orderId}/review` |
| `NotificationController` | `GET /api/notifications`, `PATCH /api/notifications`, `PATCH /api/notifications/{id}/read`, `PATCH /api/notifications/read-all` |
| `DashboardController` | `GET /api/dashboard` |
| `AdminController` | `GET /api/admin/overview`, `GET /api/admin/users`, `PATCH /api/admin/users/{userId}/status`, `GET /api/admin/reports`, `PATCH /api/admin/reports/{reportId}`, `POST /api/admin/autodrop/run`, `POST /api/admin/autodrop/simulate/{listingId}` |

---

## 6. Actual Project Folder Structure

```text
.
├── backend/
│   ├── mvnw, mvnw.cmd, pom.xml
│   └── src/
│       ├── main/
│       │   ├── resources/application.properties
│       │   └── java/com/haatbodol/
│       │       ├── HaatBodolApplication.java
│       │       ├── config/CorsConfig.java
│       │       ├── security/{AuthenticatedUser,JwtService,PasswordService}.java
│       │       ├── model/{DepreciationEstimate,ListingDto}.java
│       │       ├── service/ImageUploadService.java
│       │       ├── controller/{Admin,Auth,Cart,Category,Chat,Dashboard,Health,Listing,Notification,Offer,Order,Watchlist}Controller.java
│       │       └── patterns/
│       │           ├── singleton/{DatabasePool,AutoDropScheduler,AutoDropSchedulerSpringBridge}.java
│       │           ├── strategy/{DepreciationStrategy,DepreciationValuationHelper,ElectronicsDepreciationStrategy,FurnitureDepreciationStrategy,ClothingDepreciationStrategy,DepreciationContext,DepreciationStrategyResolver}.java
│       │           ├── observer/{MarketplaceSubject,MarketplaceObserver,MarketplaceEventSubject,InAppNotificationObserver,EmailGatewayObserver}.java
│       │           ├── factory/{MarketplaceNotification,AbstractMarketplaceNotification,PriceDropNotification,OfferNotification,DealLockedNotification,ModerationNotification,NotificationCreator,PriceDropNotificationCreator,OfferReceivedNotificationCreator,OfferCounteredNotificationCreator,OfferAcceptedNotificationCreator,OfferRejectedNotificationCreator,ModerationNotificationCreator,NotificationFactoryRegistry,NotificationFactory}.java
│       │           ├── facade/{DealCheckoutFacade,NegotiationSubsystem,ListingInventorySubsystem,CartSubsystem,DirectChatSubsystem,OrderRecordSubsystem}.java
│       │           ├── builder/{SqlQueryBuilder,ListingQueryBuilder,ModerationListingQueryBuilder,ListingSqlAssemblySupport,ListingQueryDirector,ListingSearchCriteria,BuiltSqlQuery}.java
│       │           ├── proxy/{ListingAccessService,RealListingAccessService,ListingAccessProxy,ListingAccessException}.java
│       │           ├── decorator/{ListingPresentationComponent,BaseListingComponent,ListingPresentationDecorator,SavingsBadgeDecorator,AutoDropCountdownDecorator,CampusVerifiedDecorator,ListingDecoratorPipeline}.java
│       │           ├── composite/{CartComponent,SingleListingCartItem,CartBundleComposite,CartHierarchyAssembler,CategoryNode,LeafCategory,CompositeCategory,CatalogHierarchyService}.java
│       │           └── adapter/{PaymentGateway,PaymentReceipt,PaymentGatewayRegistry,BkashMerchantApi,MobileBankingPaymentAdapter,CardProcessorClient,CardPaymentAdapter,CashHandoverLedger,CashOnHandoverAdapter}.java
│       └── test/java/com/haatbodol/
│           ├── patterns/adapter/PaymentAdapterTest.java
│           ├── patterns/builder/ListingQueryBuilderTest.java
│           ├── patterns/composite/{CartCompositeTest,CategoryCompositeTest}.java
│           ├── patterns/decorator/ListingDecoratorPipelineTest.java
│           ├── patterns/factory/NotificationFactoryTest.java
│           ├── patterns/observer/MarketplaceEventSubjectTest.java
│           ├── patterns/proxy/ListingAccessProxyTest.java
│           ├── patterns/singleton/SingletonPatternTest.java
│           ├── patterns/strategy/DepreciationStrategyTest.java
│           └── security/SecurityServicesTest.java
├── database/{schema.sql,seed.sql}
├── public/uploads/{defaults/,listings/,products/}
├── src/
│   ├── app/{layout,page,globals.css,error,global-error,not-found}.jsx
│   ├── app/{login,register,cart,checkout,watchlist,orders,admin}/page.jsx
│   ├── app/listings/{page,new/page,[id]/page}.jsx
│   ├── app/dashboard/{page,messages/[sessionId]/page}.jsx
│   ├── components/layout/{Navbar,Footer}.jsx
│   ├── components/listings/{ProductCard,FilterSidebar,OfferSliderModal,DepreciationBox}.jsx
│   ├── components/shared/{Badge,StarRating}.jsx
│   └── context/{AuthContext,CartContext}.jsx
├── jsconfig.json, next.config.mjs, package.json, postcss.config.js, tailwind.config.js, start.py
└── explanation of design pattern implementation.pdf
```

---

## 7. Build, Test, and Verification Commands

1. **Database Setup:** Import `database/schema.sql` and `database/seed.sql` into local MySQL (`haatbodol_db`).
2. **Backend Unit Tests:**
   ```bash
   cd backend && ./mvnw test
   ```
   Verifies all 11 JUnit 5 test classes (47 unit tests) across all pattern packages and security services.
3. **Frontend Production Build & Lint:**
   ```bash
   npm run build
   ```
   Compiles, lints, type-checks, and builds all 14 Next.js routes.
4. **Full-Stack Launch:**
   ```bash
   python3 start.py
   ```
   Starts Spring Boot (`:8080`) and Next.js (`:3000`) and verifies MySQL (`:3306`) availability.
