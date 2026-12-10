CREATE DATABASE IF NOT EXISTS pizza_customer_db;
CREATE DATABASE IF NOT EXISTS pizza_kitchen_db;

USE pizza_customer_db;
CREATE TABLE IF NOT EXISTS customer_orders (
    order_id BIGINT PRIMARY KEY AUTO_INCREMENT,
    customer_name VARCHAR(100) NOT NULL,
    phone VARCHAR(15) NOT NULL,
    delivery_address TEXT NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_customer_phone (phone)
);

USE pizza_kitchen_db;
CREATE TABLE IF NOT EXISTS kitchen_orders (
    order_id BIGINT PRIMARY KEY,
    pizza_name VARCHAR(100) NOT NULL,
    pizza_description VARCHAR(255),
    quantity INT NOT NULL,
    base_price DECIMAL(10,2) NOT NULL,
    toppings_total DECIMAL(10,2) NOT NULL DEFAULT 0,
    discount_amount DECIMAL(10,2) NOT NULL DEFAULT 0,
    gst_amount DECIMAL(10,2) NOT NULL DEFAULT 0,
    promo_code VARCHAR(32) NULL,
    total DECIMAL(10,2) NOT NULL,
    status ENUM('PENDING','ACCEPTED','PREPARING','READY','COMPLETED','DECLINED') NOT NULL DEFAULT 'PENDING',
    accepted BOOLEAN NOT NULL DEFAULT FALSE,
    declined BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT chk_kitchen_decision CHECK (NOT (accepted = TRUE AND declined = TRUE))
);

CREATE TABLE IF NOT EXISTS kitchen_order_items (
    item_id BIGINT PRIMARY KEY AUTO_INCREMENT,
    order_id BIGINT NOT NULL,
    pizza_name VARCHAR(100) NOT NULL,
    size_name VARCHAR(30) NOT NULL DEFAULT 'Regular',
    crust_name VARCHAR(40) NOT NULL DEFAULT 'Classic Hand-Tossed',
    quantity INT NOT NULL DEFAULT 1,
    unit_base_price DECIMAL(10,2) NOT NULL,
    unit_toppings_price DECIMAL(10,2) NOT NULL DEFAULT 0,
    line_total DECIMAL(10,2) NOT NULL,
    toppings_summary VARCHAR(255) NOT NULL DEFAULT '',
    CONSTRAINT fk_kitchen_items_order
      FOREIGN KEY (order_id) REFERENCES kitchen_orders(order_id)
      ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS kitchen_order_toppings (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    order_id BIGINT NOT NULL,
    item_id BIGINT NULL,
    topping_name VARCHAR(100) NOT NULL,
    topping_price DECIMAL(10,2) NOT NULL DEFAULT 0,
    CONSTRAINT fk_kitchen_toppings_order
      FOREIGN KEY (order_id) REFERENCES kitchen_orders(order_id)
      ON DELETE CASCADE
);
