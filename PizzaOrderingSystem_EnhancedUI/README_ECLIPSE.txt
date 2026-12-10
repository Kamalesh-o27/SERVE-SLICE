SLICE & SERVE — ENHANCED PIZZA ORDERING + KITCHEN DASHBOARD
=========================================================

PROJECT CONTENTS
----------------
src/DB.java                 MySQL connection settings
src/PizzaData.java          Pizza and topping menu/prices
src/Theme.java              Shared UI colours and styles
src/CustomerOrderApp.java   Customer ordering UI
src/KitchenDashboard.java   Kitchen order dashboard + ESP32 LED/LCD serial control
database/setup.sql          Creates the two databases and tables
esp32/kitchen_led.ino       ESP32 slow-blink LED + 16x2 I2C LCD firmware

REQUIREMENTS
------------
1. JDK 8 or later (JDK 11+ recommended)
2. Eclipse IDE for Java
3. MySQL Server + MySQL Workbench
4. MySQL Connector/J JAR
5. jSerialComm JAR
6. ESP32 board + LED + 220/330 ohm resistor + 16x2 I2C LCD (PCF8574) + jumper wires
   (Optional/recommended: 3.3V-to-5V bidirectional I2C logic level shifter)

SETUP
-----
1. Extract this ZIP.
2. Open MySQL Workbench and connect to your local MySQL server.
3. Open database/setup.sql and execute it once.
4. Open src/DB.java and update URL, USER, and PASSWORD if needed.
5. Open Eclipse: File > Import > Existing Projects into Workspace.
   Choose the extracted PizzaOrderingSystem_EnhancedUI folder.
6. Right-click project > Build Path > Configure Build Path > Libraries.
   Add External JARs:
      - MySQL Connector/J
      - jSerialComm
7. In Arduino IDE, install the "LiquidCrystal I2C" library (Library Manager),
   open esp32/kitchen_led.ino, select your ESP32 board/port, and upload it.
8. Close Arduino Serial Monitor and Serial Plotter before running Java.
9. Run CustomerOrderApp.java and KitchenDashboard.java as Java Applications.
   If your ESP32 is on another COM port, pick it from the port dropdown in KitchenDashboard.

RUN ORDER
---------
- Start MySQL Server.
- Connect ESP32 by USB (LED blinks twice on boot).
- Run CustomerOrderApp.
- Run KitchenDashboard.
- Place a test order.
- Kitchen Dashboard polls every 2.5 seconds.
- LED blinks slowly while one or more orders are pending.
- Accept/Decline updates the kitchen database.
- LED stops when there are no pending orders.
- 16x2 I2C LCD shows the order ID + status on Line 1 and ordered item(s) on Line 2
  (auto-scrolls if longer than 16 characters, and cycles across active orders).

DATABASE DESIGN
---------------
pizza_customer_db.customer_orders:
  customer_name, phone, delivery_address, created_at

pizza_kitchen_db.kitchen_orders:
  order_id, pizza_name, pizza_description, quantity, base_price,
  toppings_total, total, accepted, declined, created_at

pizza_kitchen_db.kitchen_order_toppings:
  order_id, topping_name, topping_price

Phone number and delivery address are stored only in the customer database.
Both databases are on the same MySQL server. The order ID generated in the
customer database is reused as the kitchen order ID.

LED CIRCUIT WIRING (ESP32 + LED + 220 OHM RESISTOR + JUMPER WIRES)
------------------------------------------------------------------
  1. ESP32 GPIO2 (D2)  -->  220 ohm resistor  -->  LED long leg (+ / anode)
  2. LED short leg (- / cathode)  -->  ESP32 GND

  Note: If using a breadboard, plug the LED legs into two separate rows,
  bridge one row to GPIO2 through the 220 ohm resistor, and bridge the
  other row to ESP32 GND with a jumper wire.

I2C LCD WIRING (16x2 LCD WITH IN-BUILT I2C BACKPACK)
---------------------------------------------------
  1. LCD VCC  -->  ESP32 VIN / 5V pin (powered from PC USB)
  2. LCD GND  -->  ESP32 GND
  3. LCD SDA  -->  ESP32 GPIO 21  (recommended via 3.3V <-> 5V level shifter)
  4. LCD SCL  -->  ESP32 GPIO 22  (recommended via 3.3V <-> 5V level shifter)

  Note: The firmware auto-detects common I2C addresses (0x27 and 0x3F). If the
  display powers on without visible text, turn the blue potentiometer screw on
  the back of the I2C module to adjust LCD contrast.

TROUBLESHOOTING
---------------
- "Unknown database": execute setup.sql.
- "Access denied": verify DB.java username/password.
- "No suitable driver": add MySQL Connector/J JAR to Build Path.
- "COM port busy": close Arduino Serial Monitor and any other app using it.
- "Port not found": verify the ESP32 COM port in Device Manager/Arduino IDE.
- LED not blinking: check LED polarity (long leg + to resistor/GPIO2, short leg - to GND),
  baud rate 115200, and selected COM port in KitchenDashboard.
