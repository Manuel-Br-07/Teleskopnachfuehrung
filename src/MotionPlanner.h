#pragma once

#include <stdint.h>

// - Bewegungsplanung des Teleskops
// - Winkel: Grad
class MotionPlanner
{
public:
    void begin();
    // - Pro loop()-Durchlauf aufrufen
    void update();

    void gotoPosition(float azimuth, float altitude, float speed);
    void move(float startTime, float endTime, float azimuth, float altitude);
    void startHome();

    void moveUp(float speed);
    void moveDown(float speed);
    void moveLeft(float speed);
    void moveRight(float speed);

    void stopMotion();
    void emergencyStop();
    void setSpeed(float speed);

    bool isBusy() const;
    bool isHomed() const;
    void getPosition(float &azimuth, float &altitude) const;
    void sendStatus() const; // - Status ausgeben
    void sendParams() const; // - Parameter ausgeben

    // - Nur aus begin() aufrufen
    void initializeDrivers();  // - Treiber und Endschalter
    void initializeSteppers(); // - STEP/DIR verbinden

    float getCurrentPosPan();
    float getCurrentPosTilt();

    void homingLogic();   // - Referenzfahrt
    void gotoMoveLogic(); // - Bewegungsende
    void followLogic();   // - Zeitgesteuerte Warteschlange
    void zyklusLogic();   // - Regelmäßige Aufgaben
    void zyklusUpdate();
    void kontrollLogik(); // - Sicherheitsgrenzen
};
