/*
 * ESP32 BLE bridge for the Edge-AI ECG monitor.
 *
 * STM32 (NUCLEO-F446RE) --UART 115200, newline-terminated JSON--> ESP32 --BLE (Nordic UART Service)--> Android app
 *
 * Wiring (3.3 V logic on both boards, no level shifter needed):
 *   STM32 PA9  (USART1 TX)  ->  ESP32 GPIO16 (RX_PIN below)
 *   STM32 PA10 (USART1 RX)  <-  ESP32 GPIO17 (TX_PIN below)   (reserved for future commands)
 *   STM32 GND               --  ESP32 GND                      (common ground is required)
 *
 * BLE layout (must match the app, see docs/ESP32_CONTRACT.md):
 *   Device name : "ECG-Monitor"
 *   Service     : 6E400001-B5A3-F393-E0A9-E50E24DCCA9E  (Nordic UART Service)
 *   TX (notify) : 6E400003-B5A3-F393-E0A9-E50E24DCCA9E  ESP32 -> phone
 *   RX (write)  : 6E400002-B5A3-F393-E0A9-E50E24DCCA9E  phone -> ESP32 (reserved)
 *
 * Each complete JSON line is sent as one or more notifications, chunked to the
 * negotiated MTU, and always ends with '\n'. The app re-assembles the line.
 *
 * Board: any ESP32 dev board, Arduino-ESP32 core 2.x or 3.x, built-in "BLE" library.
 * Set FAKE_DATA_MODE to 1 to send a fake JSON line every 5 s (test the app without the STM32).
 */

#include <Arduino.h>
#include <BLEDevice.h>
#include <BLEServer.h>
#include <BLEUtils.h>
#include <BLE2902.h>

// ---------------- Configuration ----------------
#define FAKE_DATA_MODE 0          // 1 = generate fake readings, ignore the STM32
static const int RX_PIN = 16;     // ESP32 pin connected to STM32 PA9 (TX)
static const int TX_PIN = 17;     // ESP32 pin connected to STM32 PA10 (RX)
static const uint32_t UART_BAUD = 115200;
static const int LED_PIN = 2;     // on-board LED on most ESP32 dev boards
static const char *DEVICE_NAME = "ECG-Monitor";
static const size_t MAX_LINE = 512;

#define NUS_SERVICE_UUID "6E400001-B5A3-F393-E0A9-E50E24DCCA9E"
#define NUS_RX_UUID      "6E400002-B5A3-F393-E0A9-E50E24DCCA9E"
#define NUS_TX_UUID      "6E400003-B5A3-F393-E0A9-E50E24DCCA9E"

// ---------------- State ----------------
HardwareSerial StmSerial(2);
BLEServer *server = nullptr;
BLECharacteristic *txChar = nullptr;
volatile bool deviceConnected = false;
bool wasConnected = false;
volatile uint16_t connId = 0;
char lineBuf[MAX_LINE + 2];
size_t lineLen = 0;
bool lineOverflow = false;
unsigned long lastBlink = 0;
unsigned long ledOffAt = 0;

class ServerCallbacks : public BLEServerCallbacks {
  void onConnect(BLEServer *s, esp_ble_gatts_cb_param_t *param) override {
    connId = param->connect.conn_id;
    deviceConnected = true;
  }
  void onDisconnect(BLEServer *s) override {
    deviceConnected = false;
  }
};

class RxCallbacks : public BLECharacteristicCallbacks {
  void onWrite(BLECharacteristic *c) override {
    // Reserved for future phone -> device commands. Forward to the STM32 as-is.
    String v = c->getValue().c_str();
    if (v.length() > 0) StmSerial.print(v);
  }
};

/** Payload bytes per notification = negotiated MTU - 3 (ATT header). */
size_t chunkSize() {
  uint16_t mtu = server ? server->getPeerMTU(connId) : 23;
  if (mtu < 23) mtu = 23;
  return mtu - 3;
}

/** Sends one line (adds '\n') as MTU-sized notifications. */
void sendLine(const char *data, size_t len) {
  if (!deviceConnected || txChar == nullptr) return;
  static uint8_t out[MAX_LINE + 2];
  memcpy(out, data, len);
  out[len++] = '\n';
  size_t step = chunkSize();
  for (size_t off = 0; off < len; off += step) {
    size_t n = (len - off < step) ? (len - off) : step;
    txChar->setValue(out + off, n);
    txChar->notify();
    delay(4);  // give the BLE stack time between packets
  }
  digitalWrite(LED_PIN, HIGH);  // short flash per forwarded line
  ledOffAt = millis() + 40;
}

void setupBle() {
  BLEDevice::init(DEVICE_NAME);
  BLEDevice::setMTU(247);
  server = BLEDevice::createServer();
  server->setCallbacks(new ServerCallbacks());

  BLEService *service = server->createService(NUS_SERVICE_UUID);
  txChar = service->createCharacteristic(NUS_TX_UUID, BLECharacteristic::PROPERTY_NOTIFY);
  txChar->addDescriptor(new BLE2902());
  BLECharacteristic *rxChar = service->createCharacteristic(
      NUS_RX_UUID, BLECharacteristic::PROPERTY_WRITE | BLECharacteristic::PROPERTY_WRITE_NR);
  rxChar->setCallbacks(new RxCallbacks());
  service->start();

  BLEAdvertising *adv = BLEDevice::getAdvertising();
  adv->addServiceUUID(NUS_SERVICE_UUID);
  adv->setScanResponse(true);  // name goes into the scan response (128-bit UUID + name do not fit in 31 bytes)
  adv->setMinPreferred(0x06);
  BLEDevice::startAdvertising();
}

void handleConnectionChanges() {
  if (!deviceConnected && wasConnected) {
    delay(300);                 // let the stack finish the disconnect
    BLEDevice::startAdvertising();  // become visible again so the app can auto-reconnect
    wasConnected = false;
  }
  if (deviceConnected && !wasConnected) {
    wasConnected = true;
  }
}

void readStm() {
  while (StmSerial.available()) {
    char c = (char)StmSerial.read();
    if (c == '\r') continue;
    if (c == '\n') {
      if (!lineOverflow && lineLen > 0) sendLine(lineBuf, lineLen);
      lineLen = 0;
      lineOverflow = false;
    } else if (!lineOverflow) {
      if (lineLen < MAX_LINE) {
        lineBuf[lineLen++] = c;
      } else {
        lineOverflow = true;  // drop over-long garbage until the next newline
      }
    }
  }
}

#if FAKE_DATA_MODE
unsigned long lastFake = 0;
uint32_t fakeSeq = 0;

void sendFake() {
  if (millis() - lastFake < 5000) return;
  lastFake = millis();
  // Cycle: 12 normal, 4 noisy, 2 lead-off, 8 AF windows.
  uint32_t i = fakeSeq % 26;
  bool leadOff = (i >= 16 && i < 18);
  const char *quality = (i >= 12 && i < 16) ? "Bad" : (leadOff ? "Bad" : "Good");
  const char *rhythm = (i >= 18) ? "AF" : ((i >= 12 && i < 18) ? "Other" : "Normal");
  int hr = (i >= 18) ? 100 + (int)random(0, 30) : 68 + (int)random(0, 10);
  int v = (i % 5 == 0) ? 1 : 0;
  char json[220];
  int n = snprintf(json, sizeof(json),
      "{\"v\":1,\"seq\":%lu,\"t\":%lu,\"lead_off\":%s,"
      "\"quality\":{\"label\":\"%s\",\"conf\":0.95},"
      "\"rhythm\":{\"label\":\"%s\",\"conf\":0.85},"
      "\"beats\":{\"N\":%d,\"S\":0,\"V\":%d},\"hr\":%d}",
      (unsigned long)fakeSeq, (unsigned long)millis(), leadOff ? "true" : "false",
      quality, rhythm, leadOff ? 0 : hr * 5 / 60 - v, leadOff ? 0 : v, leadOff ? 0 : hr);
  fakeSeq++;
  Serial.println(json);
  sendLine(json, (size_t)n);
}
#endif

void updateLed() {
  unsigned long now = millis();
  if (ledOffAt && now > ledOffAt) {
    digitalWrite(LED_PIN, LOW);
    ledOffAt = 0;
  }
  if (!deviceConnected && now - lastBlink > 500) {  // slow blink while advertising
    lastBlink = now;
    digitalWrite(LED_PIN, !digitalRead(LED_PIN));
  }
}

void setup() {
  pinMode(LED_PIN, OUTPUT);
  Serial.begin(115200);
  StmSerial.begin(UART_BAUD, SERIAL_8N1, RX_PIN, TX_PIN);
  setupBle();
  Serial.println("ECG BLE bridge ready, advertising as ECG-Monitor");
}

void loop() {
  handleConnectionChanges();
#if FAKE_DATA_MODE
  sendFake();
#else
  readStm();
#endif
  updateLed();
  delay(2);
}
