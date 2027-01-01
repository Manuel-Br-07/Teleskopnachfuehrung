#include "MotionPlanner.h"
#include <Arduino.h>
#include <FastAccelStepper.h>
#include <TMCStepper.h>
#include <queue>

// PAN-Motor: STEP / DIR / ENABLE:
constexpr int PAN_STEP = 14;
constexpr int PAN_DIR = 27;
constexpr int PAN_EN = 26;

// TILT-Motor: STEP / DIR / ENABLE:
constexpr int TILT_STEP = 25;
constexpr int TILT_DIR = 33;
constexpr int TILT_EN = 32;

// Endstop-Sensoren: PAN / TILT:
constexpr int PAN_endstop1 = 18;
constexpr int PAN_endstop2 = 19;
constexpr int TILT_endstop = 21;

// UART zum TMC2209:
constexpr int UART_RX = 16;
constexpr int UART_TX = 17;

// Treiberadressen:
constexpr float R_SENSE = 0.11f; // Beispielwert: 0,11 Ohm
constexpr float PAN_DRIVER_ADDRESS = 0b00;
constexpr float TILT_DRIVER_ADDRESS = 0b01;

// Strom in mA RMS
constexpr float MOTOR_CURRENT = 600;
constexpr int MICROSTEPS = 256; // Microsteps pro Vollschritt (z.B. 256 für TMC2209)

// Treiberinitialisierung:
TMC2209Stepper PAN_driver(&Serial2, R_SENSE, PAN_DRIVER_ADDRESS);
TMC2209Stepper TILT_driver(&Serial2, R_SENSE, TILT_DRIVER_ADDRESS);

FastAccelStepperEngine stepperEngine;
FastAccelStepper *panStepper = nullptr;
FastAccelStepper *tiltStepper = nullptr;

constexpr int MAX_SPEED = 12;                                              // Maximalgeschwindigkeit in Grad pro Sekunde
constexpr float STEP_PER_DEGREE = (200 * MICROSTEPS * 6.6666666667) / 360; // anzahl microsteps(265) * 1,8° * Untersetzung(6,66666) / 360° = Schritte pro Grad
constexpr float MIN_POSITION_PAN = -258.33;                                // Minimaler Pan-Winkel in Grad
constexpr float MAX_POSITION_PAN = 659.23 + MIN_POSITION_PAN;              // Maximaler Pan-Winkel in Grad
constexpr float MAX_POSITION_TILT = 228.97;                                // Maximaler Tilt-Winkel in Grad
constexpr float MIN_POSITION_TILT = -(280.16 - MAX_POSITION_TILT);         // Minimaler Tilt-Winkel in Grad

bool Homed = false;       // Flag, das angibt, ob das Teleskop bereits referenziert wurde (Homing durchgeführt).
int HomingState = 0;      // Zustand der Referenzfahrt: 0 = Homing abgeschlossen; 1 = Initialisierung; 2 = PAN-Endstop freifahren, warten; 3 = TILT-Endstop freifahren, warten; 10–14 = PAN-Referenzfahrt; 20–24 = TILT-Referenzfahrt; 30 = Referenzfahrt abgeschlossen, Position auf Null setzen.
int FolowState = 0;       // Zustand der Automatischen bewegung: 0 = Standby; 1 = Lese Befehl; 2 = Warten bis Befehl ausgeführt
bool GotoActive = false;  // Flag, das angibt, ob eine gotoPosition()-Bewegung aktiv ist.
bool MoveActive = false;  // Flag, das angibt, ob eine manuelle Bewegung aktiv ist.
bool FolowActive = false; // Flag, das angibt, dass die gesteuerte Bewegung aktiv ist.

float speed = 5;         // Geschwindigkeit in Grad pro Sekunde
float acceleration = 10; // Beschleunigung in Grad pro Sekunde^2

float Zykluszeit = 500;               // Zykluszeit in Millisekunden für die Bewegungsplanung
unsigned long letzteZykluszeit = 0;   // Zeitstempel der letzten Zyklusausführung
unsigned long letzteAktuelleZeit = 0; // Zeitstempel der letzten aktuellen Zeit
float aktuelleZeit = 0;               // Aktuelle Zeit für Nachführung

struct MotionPoint // Strukturiert die inputs für die Queue
{
    float startTime;
    float endTime;
    float pan;
    float tilt;
};

std::queue<MotionPoint> motionQueue;

// Initialisierung der Motoren, Sensoren und internen Zustände.
void MotionPlanner::begin()
{
    initializeDrivers();
    initializeSteppers();
}

// Nicht blockierende Bewegungsplanung; regelmäßig aus loop() aufrufen.
void MotionPlanner::update()
{
    // TODO: Bewegungszustand fortschreiben und Motoren aktualisieren.
    homingLogic();   // Referenzfahrt-Logik aufrufen
    gotoMoveLogic(); // GOTO-Logik aufrufen (kontrolliert die Bewegung und resettet die Flags, wenn die Bewegung abgeschlossen ist)
    followLogic();   // Fuehrt die Follow-Logik aus.
    zyklusLogic();   // Fuehrt die Zyklusarbeit im festgelegten Intervall aus.
    // kontrollLogic(); // kontrolliert, ob die Bewegungen in dem definiertern Bereich erfolgen
}

void MotionPlanner::zyklusUpdate()
{
    // Für spätere zyklische Aufgaben reserviert.
    Serial.println("PAN: " + String(getCurrentPosPan(), 6) + " TILT: " + String(getCurrentPosTilt(), 6));
    sendStatus();
}

void MotionPlanner::gotoPosition(float azimuth, float altitude, float time)
{
    // TODO: Zielposition planen.
    if (Homed)
    {
        // ==========================================
        // 1. Voraussetzungen prüfen
        // ==========================================

        if (GotoActive ||
            panStepper->isRunning() ||
            tiltStepper->isRunning() || MoveActive)
        {
            Serial.println("Bewegung bereits aktiv!");
            return;
        }

        if (speed <= 0 || acceleration <= 0 || time < 0)
        {
            Serial.println("GOTO: Ungueltige Parameter!");
            return;
        }

        // ==========================================
        // 2. Zielpositionen überprüfen
        // ==========================================

        if (azimuth < MIN_POSITION_PAN ||
            azimuth > MAX_POSITION_PAN ||
            altitude < MIN_POSITION_TILT ||
            altitude > MAX_POSITION_TILT)
        {
            Serial.println("GOTO: Zielposition ausserhalb der Grenzen!");
            return;
        }

        // ==========================================
        // 3. Aktuelle und Zielpositionen in Steps
        // ==========================================

        int32_t currentPAN = panStepper->getCurrentPosition();
        int32_t currentTILT = tiltStepper->getCurrentPosition();

        int32_t targetPAN = lroundf(azimuth * STEP_PER_DEGREE);
        int32_t targetTILT = lroundf(altitude * STEP_PER_DEGREE);

        // ==========================================
        // 4. Bewegungsstrecken berechnen
        // ==========================================

        int32_t distancePAN = abs(targetPAN - currentPAN);
        int32_t distanceTILT = abs(targetTILT - currentTILT);

        int32_t maxDistance = max(distancePAN, distanceTILT);

        if (maxDistance == 0)
            return;

        // ==========================================
        // 5. Verhältnis der Bewegungsstrecken
        // ==========================================

        float factorPAN = (float)distancePAN / maxDistance;
        float factorTILT = (float)distanceTILT / maxDistance;

        // ==========================================
        // 6. Geschwindigkeit und Beschleunigung
        // ==========================================

        // Maximale Geschwindigkeit in Steps/s
        float maxSpeedSteps = MAX_SPEED * STEP_PER_DEGREE;

        // Gewünschte Geschwindigkeit in Steps/s
        float gotoSpeed = min(speed, (float)MAX_SPEED);

        float baseSpeedSteps = gotoSpeed * STEP_PER_DEGREE;

        // Beschleunigung in Steps/s²
        float baseAcceleration = acceleration * STEP_PER_DEGREE;

        // ==========================================
        // 7. Geschwindigkeit anhand der Zeit berechnen
        // ==========================================

        if (time > 0)
        {
            float distance = (float)maxDistance;

            // Berechnung der benötigten Spitzengeschwindigkeit
            // für Beschleunigungs- und Bremsphase

            float discriminant =
                time * time -
                (4.0f * distance / baseAcceleration);

            // Prüfen, ob die gewünschte Zeit überhaupt
            // mit der eingestellten Beschleunigung erreichbar ist

            if (discriminant < 0)
            {
                Serial.println("GOTO: Gewuenschte Zeit zu kurz!");
                return;
            }
            // Nicht erreichbar
            // Benötigte Spitzengeschwindigkeit berechnen
            baseSpeedSteps =
                (baseAcceleration / 2.0f) *
                (time - sqrtf(discriminant));

            // Prüfen, ob MAX_SPEED überschritten wird
            if (baseSpeedSteps > maxSpeedSteps)
            {
                Serial.println("GOTO: Maximale Geschwindigkeit ueberschritten!");
                return;
            }
        }

        // ==========================================
        // 8. Geschwindigkeit und Beschleunigung
        //    auf beide Achsen verteilen
        // ==========================================

        uint32_t speedPAN = max(1L, lroundf(
                                        baseSpeedSteps * factorPAN));

        uint32_t speedTILT = max(1L, lroundf(
                                         baseSpeedSteps * factorTILT));

        uint32_t accelPAN = max(1L, lroundf(
                                        baseAcceleration * factorPAN));

        uint32_t accelTILT = max(1L, lroundf(
                                         baseAcceleration * factorTILT));

        // ==========================================
        // 9. Stepper konfigurieren
        // ==========================================

        if (distancePAN > 0)
        {
            panStepper->setAcceleration(accelPAN);
            panStepper->setSpeedInHz(speedPAN);
        }

        if (distanceTILT > 0)
        {
            tiltStepper->setAcceleration(accelTILT);
            tiltStepper->setSpeedInHz(speedTILT);
        }

        // ==========================================
        // 10. Bewegung starten
        // ==========================================

        GotoActive = true;

        if (distancePAN > 0)
            panStepper->moveTo(targetPAN);

        if (distanceTILT > 0)
            tiltStepper->moveTo(targetTILT);

        return;
    }
    else
    {
        Serial.println("Teleskop nicht referenziert!");
    }
}

void MotionPlanner::move(float startTime, float endTime, float azimuth, float altitude)
{
    if (Homed)
    {
        if (startTime > endTime || azimuth < 0 || altitude < 0 || azimuth > MAX_POSITION_TILT || altitude > MAX_POSITION_PAN)
        {
            Serial.println("Ungültiger Bewegungsbefehl!");
            return;
        }
        MotionPoint point;

        point.startTime = startTime;
        point.endTime = endTime;
        point.pan = azimuth;
        point.tilt = altitude;

        motionQueue.push(point);
    }
    else
    {
        Serial.println("Teleskop nicht referenziert!");
    }
}

void MotionPlanner::startHome()
{
    // TODO: Referenzfahrt starten.
    ::HomingState = 1; // Referenzfahrt starten
}

void MotionPlanner::moveUp(float tempSpeed)
{
    if (Homed)
    {
        if (::GotoActive)
        {
            Serial.println("Bewegung bereits aktiv!");
            return;
        }

        ::MoveActive = true;
        if (tempSpeed > MAX_SPEED)
        {
            tempSpeed = MAX_SPEED;
        }
        tiltStepper->setSpeedInHz(tempSpeed * STEP_PER_DEGREE);
        tiltStepper->moveTo(MAX_POSITION_TILT * STEP_PER_DEGREE);
        delay(100); // Kurze Verzögerung, um sicherzustellen, dass die Geschwindigkeit gesetzt wurde
        tiltStepper->setSpeedInHz(speed * STEP_PER_DEGREE);
    }
    else
    {
        Serial.println("Teleskop nicht referenziert!");
    }
}

void MotionPlanner::moveDown(float tempSpeed)
{
    if (Homed)
    {
        if (::GotoActive)
        {
            Serial.println("Bewegung bereits aktiv!");
            return;
        }

        ::MoveActive = true;
        if (tempSpeed > MAX_SPEED)
        {
            tempSpeed = MAX_SPEED;
        }
        tiltStepper->setSpeedInHz(tempSpeed * STEP_PER_DEGREE);
        tiltStepper->moveTo(MIN_POSITION_TILT * STEP_PER_DEGREE);
        delay(100); // Kurze Verzögerung, um sicherzustellen, dass die Geschwindigkeit gesetzt wurde
        tiltStepper->setSpeedInHz(speed * STEP_PER_DEGREE);
    }
    else
    {
        Serial.println("Teleskop nicht referenziert!");
    }
}

void MotionPlanner::moveLeft(float tempSpeed)
{
    if (Homed)
    {
        if (::GotoActive)
        {
            Serial.println("Bewegung bereits aktiv!");
            return;
        }

        ::MoveActive = true;
        if (tempSpeed > MAX_SPEED)
        {
            tempSpeed = MAX_SPEED;
        }
        panStepper->setSpeedInHz(tempSpeed * STEP_PER_DEGREE);
        panStepper->moveTo(MIN_POSITION_PAN * STEP_PER_DEGREE);
        delay(100); // Kurze Verzögerung, um sicherzustellen, dass die Geschwindigkeit gesetzt wurde
        panStepper->setSpeedInHz(speed * STEP_PER_DEGREE);
    }
    else
    {
        Serial.println("Teleskop nicht referenziert!");
    }
}

void MotionPlanner::moveRight(float tempSpeed)
{
    if (Homed)
    {
        if (::GotoActive)
        {
            Serial.println("Bewegung bereits aktiv!");
            return;
        }
        ::MoveActive = true;
        if (tempSpeed > MAX_SPEED)
        {
            tempSpeed = MAX_SPEED;
        }
        panStepper->setSpeedInHz(tempSpeed * STEP_PER_DEGREE);
        panStepper->moveTo(MAX_POSITION_PAN * STEP_PER_DEGREE);
        delay(100); // Kurze Verzögerung, um sicherzustellen, dass die Geschwindigkeit gesetzt wurde
        panStepper->setSpeedInHz(speed * STEP_PER_DEGREE);
    }
    else
    {
        Serial.println("Teleskop nicht referenziert!");
    }
}

void MotionPlanner::stopMotion()
{
    tiltStepper->stopMove();
    panStepper->stopMove();

    ::GotoActive = false;
    ::MoveActive = false;

    while (!motionQueue.empty())
    {
        motionQueue.pop();
    }
}

void MotionPlanner::emergencyStop()
{
    // TODO: Motoren sofort sicher anhalten.
    tiltStepper->forceStop();
    panStepper->forceStop();

    digitalWrite(PAN_EN, HIGH);
    digitalWrite(TILT_EN, HIGH);

    ::Homed = false;
    ::HomingState = 0;

    ::GotoActive = false;
    ::MoveActive = false;

    while (!motionQueue.empty())
    {
        motionQueue.pop();
    }
}

void MotionPlanner::setSpeed(float speed)
{
    // TODO: globale Geschwindigkeit setzen.
    if (speed < MAX_SPEED)
    {
        tiltStepper->setSpeedInHz(speed * STEP_PER_DEGREE);
        panStepper->setSpeedInHz(speed * STEP_PER_DEGREE);
        ::speed = speed;
    }
}

bool MotionPlanner::isBusy() const
{
    // TODO: tatsächlichen Bewegungszustand zurückgeben.
    return panStepper->isRunning() || tiltStepper->isRunning();
}

bool MotionPlanner::isHomed() const
{
    // TODO: tatsächlichen Referenzstatus zurückgeben.
    return ::Homed;
}

void MotionPlanner::getPosition(float &azimuth, float &altitude) const
{
    // TODO: gemessene oder berechnete Position zurückgeben.
    azimuth = panStepper->getCurrentPosition() / STEP_PER_DEGREE;
    altitude = tiltStepper->getCurrentPosition() / STEP_PER_DEGREE;
}

void MotionPlanner::sendStatus() const
{
    Serial.println("+STATUS");
    boolean gotoActive = ::GotoActive;
    Serial.println("Homed: " + String(::Homed));
    if (::FolowActive)
    {
        gotoActive = false;
    }
    Serial.println("GotoActive: " + String(gotoActive));
    Serial.println("MoveActive: " + String(::MoveActive));
    Serial.println("FollowActive: " + String(::FolowActive));
    Serial.println("HomingActive: " + String(::HomingState != 0));
}

void MotionPlanner::sendParams() const
{
    Serial.println("+PARAMS");
    Serial.println("MAX_SPEED: " + String(MAX_SPEED) + " Grad/s");
    Serial.println("Speed: " + String(speed) + " Grad/s");
    Serial.println("Acceleration: " + String(acceleration) + " Grad/s²");
    Serial.println("MinPosPan: " + String(MIN_POSITION_PAN) + " Grad");
    Serial.println("MaxPosPan: " + String(MAX_POSITION_PAN) + " Grad");
    Serial.println("MinPosTilt: " + String(MIN_POSITION_TILT) + " Grad");
    Serial.println("MaxPosTilt: " + String(MAX_POSITION_TILT) + " Grad");
    Serial.println("StepPerDegree: " + String(STEP_PER_DEGREE) + " Schritte/Grad");
}

// Konfiguriert die gemeinsamen UART-Einstellungen und beide TMC2209-Treiber.
void MotionPlanner::initializeDrivers()
{
    pinMode(PAN_STEP, OUTPUT);
    pinMode(PAN_DIR, OUTPUT);
    pinMode(PAN_EN, OUTPUT);
    pinMode(PAN_endstop1, INPUT_PULLUP);
    pinMode(PAN_endstop2, INPUT_PULLUP);
    digitalWrite(PAN_STEP, LOW);
    digitalWrite(PAN_DIR, LOW);
    digitalWrite(PAN_EN, HIGH); // Treiber zunächst deaktiviert

    pinMode(TILT_STEP, OUTPUT);
    pinMode(TILT_DIR, OUTPUT);
    pinMode(TILT_EN, OUTPUT);
    pinMode(TILT_endstop, INPUT_PULLUP);
    digitalWrite(TILT_STEP, LOW);
    digitalWrite(TILT_DIR, LOW);
    digitalWrite(TILT_EN, HIGH); // Treiber zunächst deaktiviert

    // Beide Treiber teilen sich UART2.
    Serial2.begin(115200, SERIAL_8N1, UART_RX, UART_TX);
    delay(500);

    // Für beide Treiber identische TMC2209-Konfiguration.
    PAN_driver.begin();
    PAN_driver.rms_current(MOTOR_CURRENT);
    PAN_driver.microsteps(256);
    PAN_driver.intpol(false);
    PAN_driver.en_spreadCycle(false);
    PAN_driver.pwm_autoscale(true);
    PAN_driver.toff(4);
    PAN_driver.blank_time(24);

    TILT_driver.begin();
    TILT_driver.rms_current(MOTOR_CURRENT);
    TILT_driver.microsteps(256);
    TILT_driver.intpol(false);
    TILT_driver.en_spreadCycle(false);
    TILT_driver.pwm_autoscale(true);
    TILT_driver.toff(4);
    TILT_driver.blank_time(24);
}

// Initialisiert FastAccelStepper und FasTimed für PAN und TILT.
void MotionPlanner::initializeSteppers()
{
    stepperEngine.init();

    panStepper = stepperEngine.stepperConnectToPin(PAN_STEP);
    if (panStepper != nullptr)
    {
        panStepper->setDirectionPin(PAN_DIR);
        // panStepper->setEnablePin(PAN_EN);
        // panStepper->setAutoEnable(true);
    }

    tiltStepper = stepperEngine.stepperConnectToPin(TILT_STEP);
    if (tiltStepper != nullptr)
    {
        tiltStepper->setDirectionPin(TILT_DIR);
        // tiltStepper->setEnablePin(TILT_EN);
        // tiltStepper->setAutoEnable(true);
    }

    MotionPlanner::setSpeed(5);
    tiltStepper->setAcceleration(acceleration * STEP_PER_DEGREE);
    panStepper->setAcceleration(acceleration * STEP_PER_DEGREE);
}

// Gibt die aktuelle Position des Pan-Motors in Grad zurück.
float MotionPlanner::getCurrentPosPan()
{
    return panStepper->getCurrentPosition() / STEP_PER_DEGREE;
}

// Gibt die aktuelle Position des Tilt-Motors in Grad zurück.
float MotionPlanner::getCurrentPosTilt()
{
    return tiltStepper->getCurrentPosition() / STEP_PER_DEGREE;
}

// Homing-Logik für PAN und TILT
void MotionPlanner::homingLogic()
{
    float freifahrwinkel = 10; // in Grad
    float langsam = 2;         // in Grad/s
    float schnell_pan = 7;     // in Grad/s
    float schnell_tilt = 10;   // in Grad/s

    if (::HomingState == 0)
        return;

    switch (::HomingState)
    {
        // ==========================================
        // INITIALISIERUNG
        // ==========================================

    case 1:

        ::Homed = false;

        digitalWrite(PAN_EN, LOW);
        digitalWrite(TILT_EN, LOW);

        panStepper->setSpeedInHz(5 * STEP_PER_DEGREE);
        tiltStepper->setSpeedInHz(5 * STEP_PER_DEGREE);

        // PAN-Endstop bereits gedrückt?
        if (digitalRead(PAN_endstop2) == LOW)
        {
            panStepper->move(freifahrwinkel * STEP_PER_DEGREE);
            ::HomingState = 2;
            break;
        }

        // TILT-Endstop bereits gedrückt?
        if (digitalRead(TILT_endstop) == LOW)
        {
            tiltStepper->move(-freifahrwinkel * STEP_PER_DEGREE);
            ::HomingState = 3;
            break;
        }

        // PAN-Referenzfahrt starten
        ::HomingState = 10;
        panStepper->setSpeedInHz(schnell_pan * STEP_PER_DEGREE);
        panStepper->move(-(MAX_POSITION_PAN - MIN_POSITION_PAN + 10) * STEP_PER_DEGREE);

        break;

        // ==========================================
        // INITIAL: PAN-ENDSTOP FREIFAHREN
        // ==========================================

    case 2:

        if (!panStepper->isRunning())
        {
            // Anschließend TILT-Endstop prüfen
            if (digitalRead(TILT_endstop) == LOW)
            {
                tiltStepper->move(-10 * STEP_PER_DEGREE);
                ::HomingState = 3;
            }
            else
            {
                ::HomingState = 10;
                panStepper->setSpeedInHz(schnell_pan * STEP_PER_DEGREE);
                panStepper->move(-(MAX_POSITION_PAN - MIN_POSITION_PAN + 10) * STEP_PER_DEGREE);
            }
        }

        break;

        // ==========================================
        // INITIAL: TILT-ENDSTOP FREIFAHREN
        // ==========================================

    case 3:

        if (!tiltStepper->isRunning())
        {
            ::HomingState = 10;
            panStepper->move(-(MAX_POSITION_PAN - MIN_POSITION_PAN + 10) * STEP_PER_DEGREE);
        }

        break;

        // ==========================================
        // PAN: SCHNELLE REFERENZFAHRT
        // ==========================================

    case 10:

        if (digitalRead(PAN_endstop1) == LOW &&
            digitalRead(PAN_endstop2) == LOW)
        {
            panStepper->forceStop();
            ::HomingState = 11;
        }

        break;

    // Warten, bis PAN tatsächlich steht
    case 11:

        if (!panStepper->isRunning())
        {
            panStepper->setSpeedInHz(langsam * STEP_PER_DEGREE);
            panStepper->move(2 * STEP_PER_DEGREE);
            ::HomingState = 12;
        }

        break;

    // PAN: 2 Grad zurückfahren
    case 12:

        if (!panStepper->isRunning())
        {
            panStepper->move(-10 * STEP_PER_DEGREE);
            ::HomingState = 13;
        }

        break;

    // PAN: Langsame Referenzfahrt
    case 13:

        if (digitalRead(PAN_endstop1) == LOW &&
            digitalRead(PAN_endstop2) == LOW)
        {
            panStepper->forceStop();
            ::HomingState = 14;
        }

        break;

    // PAN: Stillstand abwarten und Nullpunkt setzen
    case 14:

        if (!panStepper->isRunning())
        {
            panStepper->setSpeedInHz(schnell_pan * STEP_PER_DEGREE);
            panStepper->setCurrentPosition(MIN_POSITION_PAN * STEP_PER_DEGREE);
            panStepper->moveTo(0);

            // TILT-Referenzfahrt starten
            tiltStepper->setSpeedInHz(schnell_tilt * STEP_PER_DEGREE);

            tiltStepper->move(
                (MAX_POSITION_TILT - MIN_POSITION_TILT + 10) * STEP_PER_DEGREE);

            ::HomingState = 20;
        }

        break;

        // ==========================================
        // TILT: SCHNELLE REFERENZFAHRT
        // ==========================================

    case 20:

        if (digitalRead(TILT_endstop) == LOW)
        {
            tiltStepper->forceStop();
            ::HomingState = 21;
        }

        break;

    // Warten, bis TILT tatsächlich steht
    case 21:

        if (!tiltStepper->isRunning())
        {
            tiltStepper->setSpeedInHz(langsam * STEP_PER_DEGREE);
            tiltStepper->move(-2 * STEP_PER_DEGREE);
            ::HomingState = 22;
        }

        break;

    // TILT: 2 Grad zurückfahren
    case 22:

        if (!tiltStepper->isRunning())
        {
            tiltStepper->move(10 * STEP_PER_DEGREE);
            ::HomingState = 23;
        }

        break;

    // TILT: Langsame Referenzfahrt
    case 23:

        if (digitalRead(TILT_endstop) == LOW)
        {
            tiltStepper->forceStop();
            ::HomingState = 24;
        }

        break;

    // TILT: Stillstand abwarten und Nullpunkt setzen
    case 24:

        if (!tiltStepper->isRunning())
        {
            tiltStepper->setSpeedInHz(schnell_tilt * STEP_PER_DEGREE);
            tiltStepper->setCurrentPosition(MAX_POSITION_TILT * STEP_PER_DEGREE);
            tiltStepper->moveTo(0);

            ::HomingState = 30;
        }
        break;

        // ==========================================
        // HOMING ABGESCHLOSSEN
        // ==========================================

    case 30:

        if (!(tiltStepper->isRunning() || panStepper->isRunning()))
        {
            ::HomingState = 0;
            ::Homed = true;

            panStepper->setSpeedInHz(::speed * STEP_PER_DEGREE);
            tiltStepper->setSpeedInHz(::speed * STEP_PER_DEGREE);

            Serial.println("+HOMED");
        }
    }
}

// Prüft bei jedem update(), ob eine gotoPosition()-Bewegung aktiv ist und ob sie abgeschlossen wurde.
void MotionPlanner::gotoMoveLogic()
{
    if (!GotoActive && !MoveActive)
        return;

    if (!panStepper->isRunning() &&
        !tiltStepper->isRunning())
    {
        GotoActive = false;
        MoveActive = false;

        Serial.println("+DONE");
    }
}

void MotionPlanner::followLogic()
{
    if (!::Homed)
    {
        return;
        Serial.println("Teleskop nicht referenziert!");
    }
    // Zustand der automatischen Nachführung:
    // 0 = Standby
    // 1 = Befehl lesen und starten
    // 2 = Warten, bis Bewegung abgeschlossen ist

    switch (::FolowState)
    {
        // ==========================================
        // Zustand 0: Standby
        // ==========================================

    case 0:

        if (!motionQueue.empty())
        {

            FolowActive = true;
            ::FolowState = 1;
        }

        break;

        // ==========================================
        // Zustand 1: Befehl lesen und starten
        // ==========================================

    case 1:
    {
        // Prüfen, ob noch ein Bewegungsbefehl vorhanden ist
        if (motionQueue.empty())
        {
            FolowActive = false;
            ::FolowState = 0;
            break;
        }

        // Warten, wenn eine andere Bewegung aktiv ist
        if (panStepper->isRunning() ||
            tiltStepper->isRunning() ||
            GotoActive || MoveActive)
        {
            break;
        }

        // Aktuellen Bewegungsbefehl auslesen
        MotionPoint current = motionQueue.front();

        if (current.startTime == 0) // Wenn ein neuer Bewegungszyklus gestartet wurde
        {
            letzteAktuelleZeit = aktuelleZeit;
            aktuelleZeit = 0;
        }

        // Warten, bis die Startzeit erreicht wurde
        if (current.startTime > aktuelleZeit)
        {
            break;
        }

        // Prüfen, ob die Endzeit bereits erreicht wurde
        if (current.endTime <= aktuelleZeit)
        {
            Serial.println("Folow: Bewegungszeit überschritten!");

            motionQueue.pop();
            ::FolowState = 0;
            break;
        }

        // Verbleibende Bewegungszeit bestimmen
        double bewegungszeit = current.endTime - aktuelleZeit;

        // Bewegung starten
        MotionPlanner::gotoPosition(
            current.pan,
            current.tilt,
            bewegungszeit);

        // Prüfen, ob gotoPosition die Bewegung angenommen hat
        if (!GotoActive)
        {
            Serial.println("FOLLOW: Bewegung konnte nicht gestartet werden!");
        }

        // In jedem Fall mit Zustand 2 fortfahren.
        // Bei einem Fehler wird der Befehl dort übersprungen.
        ::FolowState = 2;

        break;
    }

        // ==========================================
        // Zustand 2: Auf Abschluss warten
        // ==========================================

    case 2:

        if (!panStepper->isRunning() &&
            !tiltStepper->isRunning() &&
            !GotoActive)
        {
            // Abgeschlossenen Bewegungsbefehl entfernen
            if (!motionQueue.empty())
            {
                motionQueue.pop();
            }

            // Prüfen, ob weitere Bewegungen vorhanden sind
            if (motionQueue.empty())
            {
                FolowActive = false;
            }

            // Nächsten Bewegungsbefehl vorbereiten
            ::FolowState = 0;
        }

        break;
    }
}

// Prueft bei jedem update(), ob die Zykluszeit abgelaufen ist.
void MotionPlanner::zyklusLogic()
{
    unsigned long jetzt = millis();
    aktuelleZeit = millis() / 1000 - letzteAktuelleZeit;

    // Die Subtraktion bleibt auch beim Ueberlauf von millis() korrekt.
    if (jetzt - letzteZykluszeit >= Zykluszeit)
    {
        letzteZykluszeit = jetzt;
        zyklusUpdate();
    }
}

void MotionPlanner::kontrollLogik()
{
    if (MIN_POSITION_PAN > getCurrentPosPan() || MAX_POSITION_PAN < getCurrentPosPan() ||
        MIN_POSITION_TILT > getCurrentPosTilt() || MAX_POSITION_TILT < getCurrentPosTilt())
    {
        emergencyStop();
        Serial.println("Position außerhalb des Bewegungsbereichs!");
    }
}
