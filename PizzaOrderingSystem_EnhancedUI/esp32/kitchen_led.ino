#include <Wire.h>
#include <LiquidCrystal_I2C.h>

const int LED_PIN = 2;
const int I2C_SDA = 21;
const int I2C_SCL = 22;
const uint8_t LCD_COLS = 16;
const uint8_t LCD_ROWS = 2;

const unsigned long BLINK_INTERVAL_MS = 1000;
const unsigned long SCROLL_STEP_MS = 400;
const unsigned long SCROLL_PAUSE_MS = 1200;

bool pendingMode = false;
bool ledState = false;
unsigned long previousBlinkMillis = 0;

LiquidCrystal_I2C* lcd = nullptr;
bool lcdAvailable = false;

String line1Text = "Slice & Serve";
String line2Text = "Waiting for PC..";
int line1Offset = 0;
int line2Offset = 0;
unsigned long lastScrollMillis = 0;
unsigned long scrollPauseUntil = 0;

String serialBuffer = "";

uint8_t detectLcdAddress() {
  const uint8_t commonAddrs[] = {0x27, 0x3F};
  for (uint8_t i = 0; i < 2; i++) {
    Wire.beginTransmission(commonAddrs[i]);
    if (Wire.endTransmission() == 0) {
      return commonAddrs[i];
    }
  }
  for (uint8_t addr = 0x20; addr <= 0x3F; addr++) {
    Wire.beginTransmission(addr);
    if (Wire.endTransmission() == 0) {
      return addr;
    }
  }
  return 0;
}

void renderLcdRow(uint8_t row, const String& text, int offset) {
  if (!lcdAvailable || lcd == nullptr) return;

  char window[LCD_COLS + 1];
  int len = text.length();
  for (uint8_t i = 0; i < LCD_COLS; i++) {
    int idx = offset + i;
    if (idx >= 0 && idx < len) {
      char ch = text.charAt(idx);
      window[i] = (ch >= 32 && ch <= 126) ? ch : ' ';
    } else {
      window[i] = ' ';
    }
  }
  window[LCD_COLS] = '\0';

  lcd->setCursor(0, row);
  lcd->print(window);
}

void setLcdContent(const String& newLine1, const String& newLine2) {
  line1Text = newLine1;
  line2Text = newLine2;
  line1Offset = 0;
  line2Offset = 0;
  unsigned long now = millis();
  lastScrollMillis = now;
  scrollPauseUntil = now + SCROLL_PAUSE_MS;

  renderLcdRow(0, line1Text, 0);
  renderLcdRow(1, line2Text, 0);
}

void updateLcdScroll() {
  if (!lcdAvailable) return;

  bool needScroll1 = line1Text.length() > LCD_COLS;
  bool needScroll2 = line2Text.length() > LCD_COLS;
  if (!needScroll1 && !needScroll2) return;

  unsigned long now = millis();
  if (now < scrollPauseUntil) return;
  if (now - lastScrollMillis < SCROLL_STEP_MS) return;

  lastScrollMillis = now;
  bool hitEnd = false;

  if (needScroll1) {
    int maxOffset1 = line1Text.length() - LCD_COLS;
    if (line1Offset < maxOffset1) {
      line1Offset++;
    } else {
      line1Offset = 0;
      hitEnd = true;
    }
    renderLcdRow(0, line1Text, line1Offset);
  }

  if (needScroll2) {
    int maxOffset2 = line2Text.length() - LCD_COLS;
    if (line2Offset < maxOffset2) {
      line2Offset++;
    } else {
      line2Offset = 0;
      hitEnd = true;
    }
    renderLcdRow(1, line2Text, line2Offset);
  }

  if (hitEnd) {
    scrollPauseUntil = now + SCROLL_PAUSE_MS;
  }
}

void handleCommand(String command) {
  command.trim();
  if (command.length() == 0) return;

  if (command == "PENDING") {
    if (!pendingMode) {
      pendingMode = true;
      previousBlinkMillis = millis();
      ledState = true;
      digitalWrite(LED_PIN, HIGH);
    }
    Serial.println("ACK:PENDING");
  } else if (command == "STOP") {
    pendingMode = false;
    ledState = false;
    digitalWrite(LED_PIN, LOW);
    Serial.println("ACK:STOP");
  } else if (command.startsWith("LCD|")) {
    int firstSep = command.indexOf('|');
    int secondSep = command.indexOf('|', firstSep + 1);
    String l1 = "";
    String l2 = "";
    if (secondSep >= 0) {
      l1 = command.substring(firstSep + 1, secondSep);
      l2 = command.substring(secondSep + 1);
    } else {
      l1 = command.substring(firstSep + 1);
    }
    setLcdContent(l1, l2);
    Serial.println("ACK:LCD");
  } else if (command == "CLEAR_LCD") {
    setLcdContent("", "");
    Serial.println("ACK:CLEAR_LCD");
  }
}

void setup() {
  Serial.begin(115200);
  pinMode(LED_PIN, OUTPUT);
  digitalWrite(LED_PIN, LOW);

  Wire.begin(I2C_SDA, I2C_SCL);
  uint8_t addr = detectLcdAddress();
  if (addr != 0) {
    lcd = new LiquidCrystal_I2C(addr, LCD_COLS, LCD_ROWS);
    lcd->init();
    lcd->backlight();
    lcdAvailable = true;
    setLcdContent("Slice & Serve", "Waiting for PC..");
    Serial.print("LCD_ADDR:0x");
    Serial.println(addr, HEX);
  } else {
    Serial.println("LCD_NOT_FOUND");
  }

  // Brief startup blink (2x) to confirm ESP32 and LED wiring are working
  for (int i = 0; i < 2; i++) {
    digitalWrite(LED_PIN, HIGH);
    delay(150);
    digitalWrite(LED_PIN, LOW);
    delay(150);
  }

  Serial.println("ESP32_READY");
}

void loop() {
  while (Serial.available() > 0) {
    char c = (char)Serial.read();
    if (c == '\n') {
      handleCommand(serialBuffer);
      serialBuffer = "";
    } else if (c != '\r') {
      if (serialBuffer.length() < 160) {
        serialBuffer += c;
      }
    }
  }

  if (pendingMode && (millis() - previousBlinkMillis >= BLINK_INTERVAL_MS)) {
    previousBlinkMillis = millis();
    ledState = !ledState;
    digitalWrite(LED_PIN, ledState ? HIGH : LOW);
  }

  updateLcdScroll();
}
