# Aufbau der App

> **Zielgruppe:** Agenten und Steven beim Weiterbauen.
> **Zweck:** Wo was liegt und warum. Nur Gebautes.

Stand: Lokaler Modus mit Room-Persistenz (Schema v2 inkl. `MIGRATION_1_2`), lokalem Kotlin-Rechenkern (inkl. Wochen-/Tagesrahmen und Monatsvergleich), täglichen Ausgaben & Eingängen samt Revolut-Benachrichtigungs-Mitleser und Revolut/DKB-CSV-Import, Biometrie-/PIN-Sperre, verschlüsseltem Backup, Datenalter-Erinnerung sowie Einspar-Hinweisen (Aufträge 0312, 0313 & 0316).

Paket `app.kiumu.accura` im Modul `app`. Es gibt ein einziges Gradle-Modul. Theme und Bausteinkatalog sind klar abgegrenzte Pakete (`ui/theme`, `ui/katalog`), kein eigenes Modul: Ein zweites Modul brächte Build-Aufwand ohne Nutzen (AGENTS.md: einfach vor clever).

| Paket | Inhalt |
| --- | --- |
| `data/` | `FinanceRepository` (eine Schnittstelle für Lesen, Schreiben, Stände, tägliche Buchungen, Export/Import), `EditResult`, `ViewState`, `ErrorKind`, `FinanceJson`, `todayFlow` (Tageswechsel) |
| `data/model/` | Kotlin-Modelle (`OverviewModel`, `SpendingModel`, `BudgetModel`, `DebtsModel`, `DebtScheduleModel`, `UpcomingModel`, `HintsModel`, `EditableRecords`, `Metric`), siehe [datenschicht.md](datenschicht.md) |
| `data/kern/` | Reiner lokaler Rechenkern in Kotlin (Cent in `Long`, Wochen-/Tagesrahmen `AllowanceKern`, Ausgaben-, Budget-vs.-Ist- & Monatsvergleich-Kern `SpendingKern`, Revolut-Parser `RevolutNotificationParser`, Revolut/DKB-CSV-Parser `CsvTransactionParser`, Passwort-Verschlüsselung `BackupCrypto`, Tilgungsplan, BGB-Kündigungsfristen, Einspar-Hinweise, Validierung, JSON-Export/-Import v2) |
| `data/local/` | Room-Datenbank v2 (`AccuraDatabase` mit `MIGRATION_1_2`, `AccuraDao`, `Entities` inkl. `transactions` & `merchant_rules`) und `LocalFinanceRepository` (inkl. atomarem CSV-Batch-Import) |
| `security/` | Biometrie-/Geräte-PIN-Sperre (`AppLockController`, `DefaultAppLockController`, `AndroidAppLockController`, `BiometricUnlockLauncher` über `androidx.biometric`) |
| `reminder/` | Optionale datensparsame Datenalter-Erinnerung (`DataAgeReminderController`, `DataAgeReminderEvaluator`, `DataAgeReminderWorker` über `WorkManager`) |
| `revolut/` | Streng freiwilliger `RevolutNotificationListenerService` (`BIND_NOTIFICATION_LISTENER_SERVICE`, nur `com.revolut.revolut`) und `RevolutReaderController` (`AndroidRevolutReaderController`) |
| `auth/` | `AuthGateway` (`LocalAuthGateway` für den direkten Start ohne Login-Schranke im lokalen Modus; `FakeAuthGateway` für Tests) |
| `ui/theme/` | `AccuraTheme` (Material 3 Expressive, Dynamic Color, „Animationen entfernen“), feste Farbrollen `AccuraColors`, Rückfall-Schema `RueckfallFarben` (erzeugt), Schrift und Skala `Typografie`, Abstände und Radien `Raster` und `AccuraShapes` |
| `ui/katalog/` | Bausteine nach dem Leitfaden: Hauptzahl-Karte, Kennzahl, „So gerechnet“, Liste, Hinweis, Einspar-Hinweis, Leerzustand, Datenalter-Chip und Art, Betragsfeld, Auswahl, Schrittanzeige, Aufteilungsbalken, Expressive-Zeichen (`Expressive.kt`), Navigationsleiste (`Navigation.kt`), Lade-, Fehler- und Veraltet-Zustand, `Bausteinkatalog`. Dazu aus Runde 2: Kachel, Wert-Kachel, Blatt und Pillen-Knopf (`Kacheln.kt`), Ring und Anteil-Pille (`Aufteilung.kt`), Listengruppe (`Gruppe.kt`), Zeitleiste (`Zeitleiste.kt`), Diagramme mit Canvas (`Diagramme.kt`) |
| `ui/format/` | Anzeigeformate (Cent, Prozent, Datum, Achsengrenzen für Diagramme, `parseBetrag`), reine Funktionen ohne eigene Prozent-Rundung |
| `ui/screens/` | Übersicht (inkl. Wochen- & Tagesrahmen), Ausgaben (`AusgabenScreen` mit Monatsvergleich, `TransactionEditSheet`, `CsvImportSheet`), Demnächst, Budget, Schulden (inkl. Tilgungsplan), Einspar-Hinweise (`HinweiseScreen`), „Stände aktualisieren“ (`StaendeScreen`), Verwalten (`VerwaltenScreen`), Ersterfassung (`ErsterfassungScreen`), Einstellungen/Sicherung inkl. Biometrie-Sperre, Erinnerungen, verschlüsseltem Backup & Revolut-Mitleser (`EinstellungenScreen`), Sperrbildschirm (`SperrScreen`), Editier-Blätter (`EditSheets`), Debug-Menü inkl. Revolut-Push-Simulator (`DebugScreen`) |
| `ui/anmeldung/` | Anmeldeseite und ihr ViewModel (für spätere Clerk-Anbindung erhalten) |
| `ui/navigation/` | die fünf Hauptziele (`Übersicht`, `Ausgaben`, `Demnächst`, `Budget`, `Schulden`) und die Pflege-/Hinweis-Routen |
| `src/debug/` | `createAppGraph` mit `LocalAuthGateway` und `LocalFinanceRepository` (`allowSampleData = true`, `requireSecureWindow = false`) sowie Debug-Werkzeugen (`Bausteinkatalog`, anonyme Beispieldaten) |
| `src/release/` | `createAppGraph` im lokalen Modus (`LocalAuthGateway`, `LocalFinanceRepository` mit `allowSampleData = false` und `requireSecureWindow = true` für `FLAG_SECURE`) |

## Verdrahtung

`AccuraApplication` hält einen `AppGraph` (Anmeldung, Datenquelle, Uhr in Europe/Berlin). `createAppGraph` startet sowohl im Debug- als auch im Release-Build direkt im lokalen Modus ohne Clerk-Login-Schranke in die lokale Room-Datenbank (`accura-local.db`). Die `FinanceRepository`-Schnittstelle trennt Oberfläche und Datenhaltung sauber, sodass Convex und ein MCP-Backend später ohne UI-Umbau andocken können.

## Anmeldung und Navigation

- `AuthGateway` bleibt als Schnittstelle erhalten; `LocalAuthGateway` liefert direkt `Session.SignedIn` (`canSignOut = false`).
- Angemeldet: `Scaffold` mit Titel, Schnellzugriff auf „Einspar-Hinweise“, Konto-/Verwaltungs-Menü („Stände aktualisieren“, „Einspar-Hinweise“, „Daten verwalten“, „Ersterfassung“, „Einstellungen & Sicherung“, im Debug-Build „Entwicklung“), `AccuraNavigationsleiste` (`ShortNavigationBar` im Bausteinkatalog) mit den fünf Hauptansichten (Compose Navigation) und einer Snackbar. Die Leiste begrenzt die Schrift-Skalierung bei fünf Zielen (`TextAutoSize` + max. 100 %), damit kein Tab-Name abgeschnitten wird; der Seiteninhalt skaliert voll.
- Die Hauptaktionen „Stände aktualisieren“ (Übersicht), „Gehaltstag eintragen“ (Demnächst) und „Erste Stände eintragen“ (Leerzustand) öffnen direkt die echten Erfassungs- und Pflege-Flows.

## Material 3 und Version

Das Projekt nutzt `androidx.compose.material3:material3` **1.5.0-beta01**, `androidx.room` **2.8.5** mit KSP **2.3.12**, `androidx.biometric:biometric` **1.4.0** sowie `androidx.work:work-runtime-ktx` **2.12.0**, jeweils fest gepinnt im Version Catalog. `@OptIn(ExperimentalMaterial3ExpressiveApi)` steht ausschließlich in `ui/theme` und `ui/katalog` (`Zustaende.kt`, `Expressive.kt`, `Kacheln.kt`, `Navigation.kt`).

Farben: Dynamic Color als Grundstimmung (`dynamicLightColorScheme`/`dynamicDarkColorScheme`). Ohne Dynamic Color gilt das Rückfall-Schema „tonalSpot“ aus Petrol `#2F667A`, erzeugt mit `scripts/rueckfall-farben.mjs`. Feste Rollen **Frei**, **Rücklage**, **Achtung**, **Schulden** in `AccuraColors`, Hell und Dunkel, Werte aus dem Design-Leitfaden. Schrift: Google Sans Flex (variabel, lokal in `res/font`, OFL-Lizenz in `assets/lizenzen/`), Skala nach dem Leitfaden in `Typografie.kt`, deutsche Silbentrennung. Einzelheiten: [prototyp.md](prototyp.md).

## Regeln im Code

- Composables rechnen nichts Finanzielles nach. Anzeigeformate (`ui/format`) setzen Zahlen nur zusammen, ohne Kommazahlen und ohne eigene Prozent-Rundung. „Leer“ entscheidet das Modell (`isEmpty`, Status `empty`, keine Kredite).
- Anteile des Einkommens zeigt die App so, wie der Rechenkern sie liefert (`sharePercent`, ganze Prozent, zusammen 100). Im Minusfall zeigt der Ring `überplant` in der Rolle „Achtung“.
- Beträge stehen einzeilig mit tabellarischen Ziffern und geschütztem Leerzeichen vor dem Euro-Zeichen. Die große Zahl schrumpft (`TextAutoSize`), statt abgeschnitten zu werden. Bei Schrift ab 130 % stehen Kennzahlen und Listenzeilen gestapelt.
- Datenalter-Chip: Uhr, gestrichelter Rand und das Wort „Alt“ tragen die Aussage, nicht nur die Farbe. Der Platzhalter-Chip „Kein Verlauf“ entfällt auf Wert-Kacheln, bis echte Verläufe vorliegen.
- Alle Texte stehen in `strings.xml`. Ausnahme: Beschriftungen und Beispieldaten des Bausteinkatalogs (nur Debug-Menü, nur Entwicklern sichtbar).
- `allowBackup=false` und `data_extraction_rules.xml` schließen jede Cloud-Sicherung und Geräteübertragung von App-Daten aus. Der Release-Build setzt zusätzlich `WindowManager.LayoutParams.FLAG_SECURE` (`requireSecureWindow = true` in `src/release/AppGraphFactory.kt`) und blendet Beispieldaten vollständig aus (`allowSampleData = false`).
- Die optionale Biometrie-/Geräte-PIN-Sperre (`AppLockController` + `BiometricPrompt` mit `BIOMETRIC_STRONG | BIOMETRIC_WEAK | DEVICE_CREDENTIAL` in `MainActivity : FragmentActivity`) schützt alle Finanzinhalte direkt beim Kaltstart und nach Ablauf des eingestellten Timeouts (`Sofort`, `1 Minute`, `5 Minuten`) durch den datensparsamen `SperrScreen`.
- Für Backups ist der passwort-verschlüsselte Export (`BackupCrypto`, `PBKDF2WithHmacSHA256` mit 210.000 Iterationen + `AES/GCM/NoPadding` 256-Bit im Container `accura-encrypted-backup-v1`) Standard; unverschlüsselte v1/v2-JSONs bleiben abwärtskompatibel importierbar.
- Die optionale Datenalter-Erinnerung (`DataAgeReminderWorker`) prüft periodisch über `WorkManager` das älteste Stand-Datum und sendet bei Überschreitung (7 oder 14 Tage) eine einzelne datensparsame Benachrichtigung streng ohne Beträge, Kontonamen oder Zahlen.

## Tests

| Ebene | Wo | Befehl |
| --- | --- | --- |
| Vertrag, Formate | `src/test` (JUnit) | `./gradlew :app:testDebugUnitTest` |
| Fake-Quelle, Anmeldung, ViewModel, Anmelde- und Navigationsablauf (Compose UI-Tests unter Robolectric) | `src/testDebug` | dito |
| Screenshots ohne Emulator (Roborazzi) | `src/testDebug/.../screenshots`, Referenzen in `src/test/screenshots` | `./gradlew :app:verifyRoborazziDebug`, neu aufnehmen mit `:app:recordRoborazziDebug` |
| Lint | | `./gradlew :app:lint` |

Screenshot-Tests: jede Ansicht in Hell, Dunkel, großer Schrift (200 %), leer, negativ, alte Stände, Offline-Kopie, Übersicht und Demnächst zusätzlich ohne Gehaltstag, jede Ansicht in voller Länge, dazu die ganze App mit Leiste, die Anmeldung und der Katalog (auch in voller Länge). Roborazzi vergleicht mit einer kleinen Toleranz (0,5 %).

Weitere Tests: `BarrierefreiheitTest` (48 dp, Namen, 200 % ohne abgeschnittene Texte, je Ansicht und Szenario), `BewegungTest` („Animationen entfernen“), `KontrastTest` (Farbrollen, Rückfall-Schema, Kacheln, Anteil-Pillen). `AppFlowTest` prüft auch das Blatt einer Kachel, den Platzhalter-Hinweis und die Tabelle zur Restschuldkurve.

Robolectric läuft mit Android 16 (API 36, `robolectric.properties`): Mit API 37 scheitert Espresso in Robolectric 4.17 (`InputManagerEventInjectionStrategy`). Die App selbst zielt auf API 37 und wurde im Emulator mit API 37 geprüft.

## Offen

- Clerk (`clerk-android-api`) und Convex-Client als optionale Synchronisation hinter `AuthGateway` und `FinanceRepository`, plus MCP-Anbindung.
- TalkBack-Durchgang von Hand auf dem echten Pixel-Gerät.
- CI für die App (Lint, Tests, `verifyRoborazziDebug`).
