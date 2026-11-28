-- ============================================================================
-- HaatBodol (হাতবদল) Seed Data Script for XAMPP MySQL
-- ============================================================================

USE `haatbodol_db`;

-- Disable foreign key checks for clean truncation and seeding
SET FOREIGN_KEY_CHECKS = 0;

TRUNCATE TABLE `moderation_reports`;
TRUNCATE TABLE `user_reviews`;
TRUNCATE TABLE `transaction_orders`;
TRUNCATE TABLE `notifications`;
TRUNCATE TABLE `cart_items`;
TRUNCATE TABLE `watchlist_items`;
TRUNCATE TABLE `direct_chat_messages`;
TRUNCATE TABLE `offer_rounds`;
TRUNCATE TABLE `negotiation_sessions`;
TRUNCATE TABLE `auto_drop_configs`;
TRUNCATE TABLE `listing_images`;
TRUNCATE TABLE `product_listings`;
TRUNCATE TABLE `categories`;
TRUNCATE TABLE `users`;

SET FOREIGN_KEY_CHECKS = 1;

-- ----------------------------------------------------------------------------
-- 1. USERS SEED (1 Admin, 4 Realistic Standard Users)
-- Password for all seed accounts is: Password123!
-- Bcrypt hash ($2a$10$wwBGR.pSYdIr24A4S5qUiuAbvcPiopu/rnQMIDdM8WMKDiCxGjmt6)
-- ----------------------------------------------------------------------------
INSERT INTO `users` (
  `user_id`, `full_name`, `email`, `phone_number`, `institutional_email`,
  `password_hash`, `residential_address`, `campus_area`, `is_campus_verified`,
  `active_role`, `account_type`, `account_status`, `average_rating`, `total_reviews`, `created_at`
) VALUES
(
  1,
  'HaatBodol Super Admin',
  'admin@haatbodol.com',
  '+8801700000000',
  'admin@haatbodol.com',
  '$2a$10$wwBGR.pSYdIr24A4S5qUiuAbvcPiopu/rnQMIDdM8WMKDiCxGjmt6',
  'Level 5, ICT Innovation Center, Agargaon',
  'Dhaka Central',
  1,
  'BUYER',
  'ADMIN',
  'ACTIVE',
  5.00,
  0,
  NOW() - INTERVAL 60 DAY
),
(
  2,
  'Tanvir Ahmed',
  'tanvir@northsouth.edu',
  '+8801711000001',
  'tanvir@northsouth.edu',
  '$2a$10$wwBGR.pSYdIr24A4S5qUiuAbvcPiopu/rnQMIDdM8WMKDiCxGjmt6',
  'House 14, Road 7, Block D, Bashundhara R/A',
  'Bashundhara R/A (NSU/IUB)',
  1,
  'SELLER',
  'USER',
  'ACTIVE',
  4.90,
  14,
  NOW() - INTERVAL 45 DAY
),
(
  3,
  'Nusrat Jahan',
  'nusrat@bracu.ac.bd',
  '+8801811000002',
  'nusrat@bracu.ac.bd',
  '$2a$10$wwBGR.pSYdIr24A4S5qUiuAbvcPiopu/rnQMIDdM8WMKDiCxGjmt6',
  'Cha-72, Pragati Sarani, Merul Badda',
  'Merul Badda / Mohakhali (BRACU)',
  1,
  'BUYER',
  'USER',
  'ACTIVE',
  4.80,
  8,
  NOW() - INTERVAL 30 DAY
),
(
  4,
  'Rafiul Islam',
  'rafiul.dhaka@gmail.com',
  '+8801911000003',
  NULL,
  '$2a$10$wwBGR.pSYdIr24A4S5qUiuAbvcPiopu/rnQMIDdM8WMKDiCxGjmt6',
  'Flat 4B, House 22, Road 9/A, Dhanmondi',
  'Dhanmondi (UIU/DIU Area)',
  0,
  'SELLER',
  'USER',
  'ACTIVE',
  4.50,
  5,
  NOW() - INTERVAL 20 DAY
),
(
  5,
  'Sadia Rahman',
  'sadia@du.ac.bd',
  '+8801611000004',
  'sadia@du.ac.bd',
  '$2a$10$wwBGR.pSYdIr24A4S5qUiuAbvcPiopu/rnQMIDdM8WMKDiCxGjmt6',
  'Ruqayyah Hall, Dhaka University Campus',
  'Nilkhet / Shahbagh (DU Campus)',
  1,
  'BUYER',
  'USER',
  'ACTIVE',
  5.00,
  11,
  NOW() - INTERVAL 15 DAY
);

-- ----------------------------------------------------------------------------
-- 1B. HIERARCHICAL CATEGORIES SEED (3-Level Composite Category Tree)
-- ----------------------------------------------------------------------------
INSERT INTO `categories` (`category_id`, `parent_id`, `name`, `slug`, `description`) VALUES
-- Top-Level Root Strategy Categories
(1, NULL, 'Electronic Devices', 'electronic-devices', 'Laptops, smartphones, tablets, monitors, and accessories'),
(2, NULL, 'Furniture', 'furniture', 'Study desks, ergonomic chairs, bookshelves, and dorm storage'),
(3, NULL, 'Clothing', 'clothing', 'Outerwear, footwear, traditional wear, and casual apparel'),

-- Mid-Tier Composite Groups under Electronic Devices
(4, 1, 'Laptops', 'laptops', 'Apple MacBooks and Windows ultrabooks'),
(5, 1, 'Mobile & Tablets', 'mobile-tablets', 'Smartphones and student note-taking tablets'),
(6, 1, 'Monitors & Peripherals', 'monitors-peripherals', '4K displays, ANC headphones, mice, and keyboards'),

-- Leaf Sub-Categories under Electronic Devices
(7, 4, 'MacBooks', 'macbooks', 'Apple Silicon & Intel MacBooks'),
(8, 4, 'Windows & Ultrabooks', 'windows-ultrabooks', 'Dell XPS, ThinkPad, Asus ZenBook'),
(9, 5, 'Smartphones', 'smartphones', 'Android & iOS phones'),
(10, 5, 'Tablets & E-Readers', 'tablets-ereaders', 'iPads, Galaxy Tabs, Kindles'),
(11, 6, 'Monitors & Displays', 'monitors-displays', 'External monitors & stands'),
(12, 6, 'Headphones & Audio', 'headphones-audio', 'Wireless ANC headphones & speakers'),
(13, 6, 'Mice & Keyboards', 'mice-keyboards', 'Mechanical keyboards & ergonomic mice'),

-- Mid-Tier Composite Groups under Furniture
(14, 2, 'Desks & Tables', 'desks-tables', 'Full study desks and bedside laptop tables'),
(15, 2, 'Seating & Storage', 'seating-storage', 'Chairs, bookshelves, and dorm wardrobes'),

-- Leaf Sub-Categories under Furniture
(16, 14, 'Study Desks', 'study-desks', 'Solid wood and student study desks'),
(17, 14, 'Laptop & Bedside Tables', 'laptop-bedside-tables', 'Adjustable and compact bed desks'),
(18, 15, 'Ergonomic Chairs', 'ergonomic-chairs', 'Mesh office and study chairs'),
(19, 15, 'Bookshelves & Storage', 'bookshelves-storage', 'Bookshelves and dorm wardrobes'),

-- Mid-Tier Composite Groups under Clothing
(20, 3, 'Outerwear & Hoodies', 'outerwear-hoodies', 'Winter down jackets and campus fleece hoodies'),
(21, 3, 'Footwear & Everyday Wear', 'footwear-everyday-wear', 'Sneakers, traditional sets, and denim'),

-- Leaf Sub-Categories under Clothing
(22, 20, 'Winter Jackets', 'winter-jackets', 'Down and windproof winter jackets'),
(23, 20, 'Hoodies & Sweatshirts', 'hoodies-sweatshirts', 'University zip hoodies & pullovers'),
(24, 21, 'Sneakers & Footwear', 'sneakers-footwear', 'Running and casual campus sneakers'),
(25, 21, 'Traditional & Formal', 'traditional-formal', 'Silk kurtas and formal wear'),
(26, 21, 'Casual & Denim', 'casual-denim', 'Jeans and everyday shirts');

-- ----------------------------------------------------------------------------
-- 2. PRODUCT LISTINGS SEED (22 Listings across Hierarchical Sub-Categories)
--    19 AVAILABLE + 3 historical SOLD listings for multi-user Order History
-- ----------------------------------------------------------------------------
INSERT INTO `product_listings` (
  `listing_id`, `seller_id`, `title`, `description`, `category`,
  `original_price`, `age_in_months`, `item_condition`, `suggested_min_price`,
  `suggested_max_price`, `current_asking_price`, `pickup_location`,
  `listing_status`, `is_negotiable`, `auto_drop_enabled`, `published_at`
) VALUES
-- 1. MacBooks
(
  1, 2,
  'MacBook Air M1 8GB/256GB - Space Gray',
  'Used for 14 months for computer science coursework. Excellent battery health (92%), original 30W USB-C charger and box included. No body dents, crisp Retina display.',
  'MacBooks',
  88000.00, 14, 'Like New', 54000.00, 62000.00, 58000.00,
  'North South University Gate 8, Bashundhara R/A, Dhaka',
  'AVAILABLE', 1, 1, NOW() - INTERVAL 4 DAY
),
-- 2. Headphones & Audio (Auto-Drop DUE NOW)
(
  2, 4,
  'Sony WH-1000XM4 Wireless Noise Cancelling Headphones',
  'Flagship active noise cancelling over-ear headphones. Great for studying in university libraries or noisy dorms. Includes audio jack cable, airplane adapter, and travel case.',
  'Headphones & Audio',
  32000.00, 8, 'Good', 18000.00, 22000.00, 19500.00,
  'Dhanmondi 27 (near Cafe Mango), Dhaka',
  'AVAILABLE', 1, 1, NOW() - INTERVAL 8 DAY
),
-- 3. Smartphones
(
  3, 2,
  'Samsung Galaxy S22 5G (Phantom Black, 128GB)',
  'Compact flagship smartphone. Clean display with glass protector applied from day one. Single hand used with Spigen rugged armor case. Minor cosmetic paint wear near USB port.',
  'Smartphones',
  75000.00, 20, 'Fair', 30000.00, 36000.00, 33500.00,
  'Bashundhara R/A Block C, Dhaka',
  'AVAILABLE', 1, 1, NOW() - INTERVAL 10 DAY
),
-- 4. Tablets & E-Readers (SOLD - Order #1)
(
  4, 3,
  'iPad 9th Gen 64GB WiFi with Apple Pencil 1st Gen',
  'Perfect student tablet bundle for lecture annotations and reading PDFs. Matte paperlike screen protector already installed. Light scratch on back casing, screen is flawless.',
  'Tablets & E-Readers',
  44000.00, 16, 'Good', 24000.00, 29000.00, 26000.00,
  'BRAC University New Campus Gate, Merul Badda, Dhaka',
  'SOLD', 1, 0, NOW() - INTERVAL 12 DAY
),
-- 5. Study Desks
(
  5, 4,
  'Solid Segun Wood Student Study Desk with 3 Drawers',
  'Heavy handcrafted solid mahogany/segun study table. Built-in cable management hole and lockable drawers. Sturdy build, ideal for dual laptop and monitor setup.',
  'Study Desks',
  14500.00, 18, 'Good', 7500.00, 9500.00, 8500.00,
  'Dhanmondi Road 8/A, Dhaka',
  'AVAILABLE', 1, 1, NOW() - INTERVAL 6 DAY
),
-- 6. Ergonomic Chairs
(
  6, 2,
  'Otobi Ergonomic High-Back Mesh Office Chair',
  'Breathable mesh back with adjustable lumbar support, 2D armrests, and smooth tilt mechanism. Clean pneumatic cylinder with zero height-sagging.',
  'Ergonomic Chairs',
  11000.00, 10, 'Like New', 6500.00, 8200.00, 7400.00,
  'Bashundhara R/A Block D, Dhaka',
  'AVAILABLE', 1, 0, NOW() - INTERVAL 3 DAY
),
-- 7. Bookshelves & Storage
(
  7, 5,
  'Compact 4-Tier Engineered Wood Bookshelf',
  'Lightweight space-saving bookshelf designed for university student dorms and bachelor apartments. Holds up to 60 standard textbooks and binders.',
  'Bookshelves & Storage',
  5200.00, 22, 'Fair', 2100.00, 2800.00, 2400.00,
  'Dhaka University Curzon Hall / Shahidullah Hall Gate, Dhaka',
  'AVAILABLE', 1, 1, NOW() - INTERVAL 5 DAY
),
-- 8. Laptop & Bedside Tables
(
  8, 3,
  'Adjustable Metal Frame Bedside Laptop Table',
  'Wheeled multi-angle height adjustable bed desk. Great for studying in bed or beside a sofa. Wheels lock properly. Minor scuffs on corner edge.',
  'Laptop & Bedside Tables',
  3800.00, 12, 'Needs Repair', 1200.00, 1700.00, 1400.00,
  'Mohakhali Wireless Gate, Dhaka',
  'AVAILABLE', 1, 0, NOW() - INTERVAL 7 DAY
),
-- 9. Winter Jackets
(
  9, 2,
  'North Face Windproof Thermal Winter Down Jacket (Size L)',
  'Authentic waterproof breathable goose down jacket with detachable fleece hood. Worn during one semester abroad. Kept in dry cleaner condition.',
  'Winter Jackets',
  16500.00, 12, 'Like New', 7000.00, 9200.00, 7900.00,
  'NSU Campus Plaza, Bashundhara R/A, Dhaka',
  'AVAILABLE', 1, 0, NOW() - INTERVAL 4 DAY
),
-- 10. Sneakers & Footwear
(
  10, 4,
  'Nike Air Max 270 Running Shoes (Size UK 9 / EU 43)',
  'Triple black colorway. Cushioned large volume Max Air unit heel. Sole grip in 85% condition, freshly washed and deodorized. Very comfortable university walk.',
  'Sneakers & Footwear',
  13500.00, 15, 'Good', 4800.00, 6500.00, 5400.00,
  'Dhanmondi Lakefront (Rabindra Sarobar), Dhaka',
  'AVAILABLE', 1, 0, NOW() - INTERVAL 9 DAY
),
-- 11. Traditional & Formal
(
  11, 3,
  'Aarong Formal Heritage Silk Kurta & Pajama Set (Size 40)',
  'Festive Eid collection kurta set worn only twice. Hand-embroidered neckline, premium silk blend fabric. Professionally dry-cleaned.',
  'Traditional & Formal',
  8900.00, 6, 'Like New', 3800.00, 4900.00, 4200.00,
  'BRAC University Merul Badda Campus, Dhaka',
  'AVAILABLE', 1, 0, NOW() - INTERVAL 11 DAY
),
-- 12. Casual & Denim
(
  12, 5,
  'Levis 511 Slim Fit Selvedge Denim Jeans (Waist 32 / Length 32)',
  'Dark indigo wash, classic 5-pocket styling with brass rivets. Clean hems, slight vintage fade on knees. Premium raw denim character.',
  'Casual & Denim',
  6200.00, 24, 'Fair', 2000.00, 2700.00, 2300.00,
  'Dhaka University Arts Building (Kala Bhaban), Dhaka',
  'AVAILABLE', 1, 0, NOW() - INTERVAL 14 DAY
),
-- 13. Monitors & Displays
(
  13, 2,
  'Dell UltraSharp 27-inch 4K USB-C Hub Monitor (U2720Q)',
  'Crisp 4K IPS display with 90W USB-C power delivery so a single cable charges your laptop and drives the monitor. Zero dead pixels, height-adjustable stand included.',
  'Monitors & Displays',
  54000.00, 16, 'Like New', 31000.00, 37000.00, 34500.00,
  'Bashundhara R/A Block D, NSU Main Gate, Dhaka',
  'AVAILABLE', 1, 1, NOW() - INTERVAL 2 DAY
),
-- 14. Mice & Keyboards
(
  14, 5,
  'Logitech MX Master 3S Wireless Ergonomic Mouse',
  'Quiet clicks, MagSpeed electromagnetic scroll wheel, 8K DPI sensor working even on glass desks. Multi-device Bluetooth + Logi Bolt receiver included.',
  'Mice & Keyboards',
  11500.00, 7, 'Like New', 7500.00, 9200.00, 8200.00,
  'Nilkhet / Dhaka University TSC Gate, Dhaka',
  'AVAILABLE', 1, 0, NOW() - INTERVAL 1 DAY
),
-- 15. Windows & Ultrabooks
(
  15, 3,
  'Asus ZenBook 14 OLED Ryzen 7 / 16GB / 512GB Ultrabook',
  'Ultra-thin 1.39kg student ultrabook with vibrant 2.8K OLED screen, backlit keyboard, and 10-hour battery life. Ideal for programming and thesis work.',
  'Windows & Ultrabooks',
  96000.00, 11, 'Like New', 62000.00, 72000.00, 67500.00,
  'BRAC University Merul Badda Gate, Dhaka',
  'AVAILABLE', 1, 1, NOW() - INTERVAL 2 DAY
),
-- 16. Mice & Keyboards
(
  16, 4,
  'Keychron K2 V2 75% Wireless Mechanical Keyboard (Brown Switches)',
  'Tactile Gateron Brown switches, Mac & Windows keycaps included, Bluetooth 5.1 + USB-C wired mode, white backlight. Freshly cleaned keycaps.',
  'Mice & Keyboards',
  9500.00, 10, 'Good', 5400.00, 6600.00, 6000.00,
  'Dhanmondi 15 Bus Stand / Star Kabab, Dhaka',
  'AVAILABLE', 1, 0, NOW() - INTERVAL 3 DAY
),
-- 17. Bookshelves & Storage
(
  17, 2,
  'Minimalist Light Oak 2-Door Dorm Wardrobe & Shelf Cabinet',
  'Compact engineered-oak storage wardrobe with hanging rail and 4 open cubbies for books and folded clothes. Fits easily in shared bachelor flats or dorm rooms.',
  'Bookshelves & Storage',
  16000.00, 14, 'Good', 9500.00, 11800.00, 10500.00,
  'Bashundhara R/A Block G, Dhaka',
  'AVAILABLE', 1, 1, NOW() - INTERVAL 4 DAY
),
-- 18. Ergonomic Chairs
(
  18, 3,
  'ErgoPro Breathable Mesh Swivel Study Chair',
  'Supportive lumbar mesh backrest with high-density foam seat cushion and smooth 360-degree caster wheels. Great condition for long coding sessions.',
  'Ergonomic Chairs',
  9200.00, 9, 'Good', 5800.00, 7100.00, 6400.00,
  'Mohakhali TB Gate / BRACU Area, Dhaka',
  'AVAILABLE', 1, 0, NOW() - INTERVAL 5 DAY
),
-- 19. Sneakers & Footwear
(
  19, 5,
  'Adidas Ultraboost 22 Running Sneakers (UK 8.5 / EU 42.5)',
  'Primeknit breathable upper with responsive Boost midsole. Worn lightly for morning campus walks. Original box available.',
  'Sneakers & Footwear',
  15500.00, 10, 'Like New', 6200.00, 7900.00, 6900.00,
  'Dhaka University Central Library Plaza, Dhaka',
  'AVAILABLE', 1, 0, NOW() - INTERVAL 6 DAY
),
-- 20. Hoodies & Sweatshirts
(
  20, 4,
  'Heavyweight Navy Fleece Full-Zip Campus Hoodie (Size M)',
  'Warm brushed cotton-fleece zip hoodie with metal zipper and deep pockets. Zero pilling, worn a handful of times last winter.',
  'Hoodies & Sweatshirts',
  3600.00, 8, 'Like New', 1500.00, 2000.00, 1750.00,
  'Dhanmondi 27 (UIU/DIU Zone), Dhaka',
  'AVAILABLE', 1, 0, NOW() - INTERVAL 2 DAY
),
-- 21. Windows & Ultrabooks (SOLD - Order #2 for Tanvir/Rafiul history)
(
  21, 4,
  'HP Pavilion 15 Core i5 11th Gen / 8GB / 512GB NVMe',
  'Reliable everyday campus laptop with anti-glare 1080p IPS display and numeric keypad. Original HP 65W charger included.',
  'Windows & Ultrabooks',
  68000.00, 20, 'Good', 33000.00, 39000.00, 36000.00,
  'Dhanmondi 9/A, Dhaka',
  'SOLD', 1, 0, NOW() - INTERVAL 18 DAY
),
-- 22. Laptop & Bedside Tables (SOLD - Order #3 for Nusrat/Tanvir history)
(
  22, 2,
  'Foldable Bamboo Laptop Tray & Bed Study Desk',
  'Smooth bamboo desktop with tilting stand, cup slot, and side drawer. Folds flat under a dorm bed.',
  'Laptop & Bedside Tables',
  3200.00, 6, 'Like New', 1900.00, 2400.00, 2100.00,
  'NSU Gate 8, Bashundhara R/A, Dhaka',
  'SOLD', 1, 0, NOW() - INTERVAL 15 DAY
);

-- ----------------------------------------------------------------------------
-- 3. LISTING IMAGES SEED (Pointing to /uploads/products/*.jpg & /uploads/defaults/*.jpg)
-- ----------------------------------------------------------------------------
INSERT INTO `listing_images` (`image_id`, `listing_id`, `image_url`, `display_order`, `is_compressed`) VALUES
(1, 1, '/uploads/products/macbook-air-m1.jpg', 1, 1),
(2, 2, '/uploads/products/sony-wh1000xm4.jpg', 1, 1),
(3, 3, '/uploads/products/samsung-s22.jpg', 1, 1),
(4, 4, '/uploads/products/ipad-9th-gen.jpg', 1, 1),
(5, 5, '/uploads/products/wooden-study-desk.jpg', 1, 1),
(6, 6, '/uploads/products/ergonomic-office-chair.jpg', 1, 1),
(7, 7, '/uploads/products/compact-bookshelf.jpg', 1, 1),
(8, 8, '/uploads/products/bedside-laptop-table.jpg', 1, 1),
(9, 9, '/uploads/products/north-face-jacket.jpg', 1, 1),
(10, 10, '/uploads/products/nike-air-max-270.jpg', 1, 1),
(11, 11, '/uploads/products/aarong-silk-kurta.jpg', 1, 1),
(12, 12, '/uploads/products/levis-511-jeans.jpg', 1, 1),
(13, 13, '/uploads/products/dell-4k-monitor.jpg', 1, 1),
(14, 14, '/uploads/products/logitech-mx-master-3s.jpg', 1, 1),
(15, 15, '/uploads/products/windows-ultrabook.jpg', 1, 1),
(16, 16, '/uploads/products/mechanical-keyboard.jpg', 1, 1),
(17, 17, '/uploads/products/dorm-wardrobe.jpg', 1, 1),
(18, 18, '/uploads/products/ergonomic-mesh-chair.jpg', 1, 1),
(19, 19, '/uploads/products/adidas-ultraboost.jpg', 1, 1),
(20, 20, '/uploads/products/campus-hoodie.jpg', 1, 1),
(21, 21, '/uploads/defaults/laptop.jpg', 1, 1),
(22, 22, '/uploads/defaults/study-desk.jpg', 1, 1);

-- ----------------------------------------------------------------------------
-- 4. AUTO-DROP DUTCH AUCTION CONFIGS (8 Listings with Auto-Drop)
-- ----------------------------------------------------------------------------
INSERT INTO `auto_drop_configs` (
  `config_id`, `listing_id`, `min_reserve_price`, `drop_percentage`,
  `interval_hours`, `last_drop_at`, `next_drop_at`, `is_halted`
) VALUES
(1, 1, 48000.00, 5.00, 168, NULL, NOW() + INTERVAL 4 DAY, 0),
(2, 2, 15000.00, 5.00, 168, NOW() - INTERVAL 7 DAY, NOW() - INTERVAL 1 HOUR, 0),
(3, 3, 25000.00, 5.00, 168, NULL, NOW() + INTERVAL 3 DAY, 0),
(4, 5, 6000.00, 5.00, 168, NULL, NOW() + INTERVAL 5 DAY, 0),
(5, 7, 1800.00, 5.00, 168, NULL, NOW() + INTERVAL 2 DAY, 0),
(6, 13, 29000.00, 5.00, 168, NULL, NOW() + INTERVAL 5 DAY, 0),
(7, 15, 58000.00, 5.00, 168, NULL, NOW() + INTERVAL 6 DAY, 0),
(8, 17, 8500.00, 5.00, 168, NULL, NOW() + INTERVAL 3 DAY, 0);

-- ----------------------------------------------------------------------------
-- 5. NEGOTIATION SESSIONS & OFFER ROUNDS (1 Active 2-Round Session)
-- ----------------------------------------------------------------------------
INSERT INTO `negotiation_sessions` (
  `session_id`, `listing_id`, `buyer_id`, `round_count`,
  `min_slider_price`, `max_slider_price`, `current_offer_amount`,
  `last_offered_by_id`, `session_status`, `created_at`, `updated_at`
) VALUES (
  1, 6, 3, 2, 5180.00, 6290.00, 6200.00, 2, 'COUNTERED',
  NOW() - INTERVAL 24 HOUR, NOW() - INTERVAL 6 HOUR
);

INSERT INTO `offer_rounds` (
  `round_id`, `session_id`, `offered_by_id`, `round_number`,
  `offer_amount`, `action_type`, `created_at`
) VALUES
(1, 1, 3, 1, 5800.00, 'INITIAL_OFFER', NOW() - INTERVAL 24 HOUR),
(2, 1, 2, 2, 6200.00, 'COUNTER_OFFER', NOW() - INTERVAL 6 HOUR);

-- ----------------------------------------------------------------------------
-- 6. WATCHLIST ITEMS (Sample Bookmarks)
-- ----------------------------------------------------------------------------
INSERT INTO `watchlist_items` (`watchlist_id`, `user_id`, `listing_id`, `added_at`) VALUES
(1, 3, 1, NOW() - INTERVAL 3 DAY),
(2, 3, 2, NOW() - INTERVAL 2 DAY),
(3, 5, 2, NOW() - INTERVAL 1 DAY),
(4, 5, 6, NOW() - INTERVAL 2 DAY),
(5, 4, 9, NOW() - INTERVAL 1 DAY),
(6, 2, 15, NOW() - INTERVAL 1 DAY);

-- ----------------------------------------------------------------------------
-- 7. CART ITEMS (Sample Shopping Cart grouped by seller for Composite demo!)
--    Sadia (#5) has 2 items from Tanvir (#2) + 1 item from Rafiul (#4)
--    Nusrat (#3) has 1 item from Rafiul (#4) + 1 item from Tanvir (#2)
-- ----------------------------------------------------------------------------
INSERT INTO `cart_items` (`cart_item_id`, `user_id`, `listing_id`, `agreed_price`, `session_id`, `added_at`) VALUES
(1, 5, 1, 58000.00, NULL, NOW() - INTERVAL 1 DAY),
(2, 5, 13, 34500.00, NULL, NOW() - INTERVAL 20 HOUR),
(3, 5, 5, 8500.00, NULL, NOW() - INTERVAL 10 HOUR),
(4, 3, 5, 8500.00, NULL, NOW() - INTERVAL 12 HOUR),
(5, 3, 9, 7900.00, NULL, NOW() - INTERVAL 6 HOUR);

-- ----------------------------------------------------------------------------
-- 8. TRANSACTION ORDERS & MUTUAL USER REVIEWS (3 Previous Completed Orders)
-- ----------------------------------------------------------------------------
INSERT INTO `transaction_orders` (
  `order_id`, `invoice_number`, `listing_id`, `buyer_id`, `seller_id`,
  `session_id`, `final_agreed_price`, `payment_method`, `payment_status`,
  `delivery_method`, `delivery_status`, `shipping_address`, `completed_at`
) VALUES
(
  1, 'HB-20261114-001', 4, 5, 3, NULL, 25000.00,
  'CASH_ON_HANDOVER', 'PAID', 'CAMPUS_MEETUP', 'DELIVERED',
  'BRAC University New Campus Gate, Merul Badda, Dhaka',
  NOW() - INTERVAL 2 DAY
),
(
  2, 'HB-20261110-4A7C', 21, 2, 4, NULL, 34500.00,
  'MOBILE_BANKING', 'PAID', 'CAMPUS_MEETUP', 'DELIVERED',
  'Dhanmondi 9/A Campus Hub, Dhaka',
  NOW() - INTERVAL 7 DAY
),
(
  3, 'HB-20261112-8F2K', 22, 3, 2, NULL, 2100.00,
  'CARD', 'PAID', 'LOCAL_COURIER', 'DELIVERED',
  'Cha-72, Pragati Sarani, Merul Badda, Dhaka',
  NOW() - INTERVAL 5 DAY
);

INSERT INTO `user_reviews` (
  `review_id`, `order_id`, `reviewer_id`, `reviewee_id`, `star_rating`, `feedback_text`, `created_at`
) VALUES
(
  1, 1, 5, 3, 5,
  'The iPad was in pristine condition, exactly as described! On-time handover at the campus gate. Highly recommended verified seller.',
  NOW() - INTERVAL 1 DAY
),
(
  2, 1, 3, 5, 5,
  'Very polite, courteous, and punctual student buyer. Smooth cash handover at campus. Would love to trade again!',
  NOW() - INTERVAL 1 DAY
),
(
  3, 2, 2, 4, 5,
  'Laptop worked smoothly out of the box and battery holds a solid charge. Quick bKash settlement after inspection.',
  NOW() - INTERVAL 6 DAY
),
(
  4, 3, 3, 2, 5,
  'Well-packed bamboo study desk arrived the next day. Great communication!',
  NOW() - INTERVAL 4 DAY
);

-- ----------------------------------------------------------------------------
-- 9. NOTIFICATIONS SEED (Sample Alerts)
-- ----------------------------------------------------------------------------
INSERT INTO `notifications` (
  `notification_id`, `user_id`, `listing_id`, `notification_type`,
  `delivery_channel`, `title`, `message_body`, `action_url`, `is_read`, `sent_at`
) VALUES
(
  1, 3, 6, 'OFFER_COUNTERED', 'IN_APP',
  'Counter-Offer Received (Round 2/3)',
  'Tanvir Ahmed has countered your offer with ৳6,200 for "Otobi Ergonomic High-Back Mesh Office Chair".',
  '/dashboard', 0, NOW() - INTERVAL 6 HOUR
),
(
  2, 2, 6, 'OFFER_RECEIVED', 'IN_APP',
  'New Offer Received (৳5,800)',
  'Nusrat Jahan placed an initial offer of ৳5,800 on "Otobi Ergonomic High-Back Mesh Office Chair".',
  '/dashboard', 1, NOW() - INTERVAL 24 HOUR
),
(
  3, 5, 4, 'OFFER_ACCEPTED', 'IN_APP',
  'Order Completed & Delivered',
  'Your order HB-20261114-001 for "iPad 9th Gen 64GB WiFi with Apple Pencil 1st Gen" is fulfilled. Please leave a review!',
  '/orders', 1, NOW() - INTERVAL 2 DAY
);

-- ----------------------------------------------------------------------------
-- 10. MODERATION REPORTS SEED (Sample Open Report for Admin Review)
-- ----------------------------------------------------------------------------
INSERT INTO `moderation_reports` (
  `report_id`, `listing_id`, `reporter_id`, `admin_id`, `reason`,
  `details`, `report_status`, `created_at`, `resolved_at`
) VALUES (
  1, 8, 2, NULL, 'Misleading condition description',
  'Item is tagged as Needs Repair, but description indicates broken table leg brackets that might be hazardous for laptops.',
  'OPEN', NOW() - INTERVAL 1 DAY, NULL
);
