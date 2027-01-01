# ESP32-Teleskopprotokoll

## Allgemein

- Verbindung: `115200 Baud`
- Eine Anfrage pro Zeile: `LF` oder `CR/LF`
- Groß- und Kleinschreibung der Befehle ist egal.
- Argumente werden mit Leerzeichen oder Tabulatoren getrennt.
- Maximale Zeilenlänge: 95 Zeichen ohne Zeilenende
- Ungültige Syntax oder unbekannte Befehle: `-ERR`

## Antworten

- `+OK` – Befehl wurde angenommen.
- `+DONE` – Goto- oder manuelle Bewegung beendet.
- `+HOMED` – Referenzfahrt beendet.
- `Pan: <Azimut> Tilt: <Höhe>` – aktuelle Position in Grad.
- `+STATUS` – Statusblock folgt.
- `+PARAMS` – Parameterblock folgt.

`Pos` und `Status`wird alle 500 ms wiederholend gesendet

## Befehle

| Anfrage PC → ESP | Direkte Antwort ESP → PC | Spätere Antwort / Hinweis |
| --- | --- | --- |
| `Goto <Azimut> <Höhe> [Zeit]` | `+OK` | `+DONE` nach Bewegungsende. `Zeit` ist optional und wird in Sekunden angegeben. |
| `Move <Startzeit> <Endzeit> <Azimut> <Höhe>` | `+OK` | Fügt einen zeitgesteuerten Fahrpunkt zur Warteschlange hinzu; `+DONE` nach Bewegungsende. Zeiten in Sekunden. |
| `Home` | `+OK` | `+HOMED` nach erfolgreicher Referenzfahrt. |
| `Auf <Geschwindigkeit>` | `+OK` | Fährt die TILT-Achse nach oben; `+DONE` am Ende. |
| `Ab <Geschwindigkeit>` | `+OK` | Fährt die TILT-Achse nach unten; `+DONE` am Ende. |
| `Links <Geschwindigkeit>` | `+OK` | Fährt die PAN-Achse nach links; `+DONE` am Ende. |
| `Rechts <Geschwindigkeit>` | `+OK` | Fährt die PAN-Achse nach rechts; `+DONE` am Ende. |
| `Stop` | `+OK` | Hält die Bewegung kontrolliert an und leert die Bewegungswarteschlange. |
| `E-Stop` | `+OK` | Stoppt sofort, deaktiviert die Treiber und löscht den Homing-Status. |
| `Pos` | `Pan: <Azimut> Tilt: <Höhe>` | Eine Antwort pro Anfrage, nicht periodisch. |
| `Status` | `+STATUS` | Statusblock, siehe unten. |
| `Params` | `+PARAMS` | Parameterblock, danach `+OK`. |
| `Speed <Geschwindigkeit>` | `+OK` | Setzt die Standardgeschwindigkeit für beide Achsen. |

## Statusblock

Auf `Status` folgt:

```text
+STATUS
Homed: <0|1>
GotoActive: <0|1>
MoveActive: <0|1>
FollowActive: <0|1>
HomingActive: <0|1>
```

`FollowActive` zeigt eine aktive zeitgesteuerte Bewegung an.

## Parameterblock

Auf `Params` folgt:

```text
+PARAMS
MAX_SPEED: 12 Grad/s
Speed: 5.00 Grad/s
Acceleration: 10.00 Grad/s²
MinPosPan: -258.33 Grad
MaxPosPan: 400.90 Grad
MinPosTilt: -51.19 Grad
MaxPosTilt: 228.97 Grad
StepPerDegree: 948.15 Schritte/Grad
+OK
```

`Speed` kann sich durch `Speed <Geschwindigkeit>` ändern. Die übrigen Werte stammen aus den aktuellen Konstanten im Sketch.

## Fehlermeldungen aus der Bewegungslogik

| Situation | Meldung |
| --- | --- |
| Vor Homing bewegen | `Teleskop nicht referenziert!` |
| Bewegung läuft bereits | `Bewegung bereits aktiv!` |
| Ungültiger Move-Befehl | `Ungültiger Bewegungsbefehl!` |
| Goto-Ziel außerhalb der Grenzen | `GOTO: Zielposition ausserhalb der Grenzen!` |
| Goto-Zeit zu kurz | `GOTO: Gewuenschte Zeit zu kurz!` |
| Sicherheitsgrenze verletzt | `Position außerhalb des Bewegungsbereichs!` |

> Hinweis: Die Bewegungsfunktionen geben derzeit Textmeldungen direkt aus. Der Befehlsparser sendet anschließend weiterhin `+OK`; die Textmeldung ist deshalb für die Fehlerauswertung maßgeblich.
