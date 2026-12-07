# Datenschicht

> **Zweck:** Wie die App Daten lokal speichert und berechnet, wie das spätere Backend-Vertragsmodell aufgebaut ist und welche Zustände es gibt.

## Eine Schnittstelle

`FinanceRepository` liefert je Ansicht einen `Flow<ViewState<Modell>>` und bekommt den heutigen Kalendertag in Stevens Zeitzone (`todayFlow` liefert den Tag und wechselt um Mitternacht, das ViewModel fragt dann neu). Außerdem bietet die Schnittstelle Schreiboperationen (`updateSettings`, `saveAccount`, `setAccountActive`, `savePocket`, `setPocketActive`, `saveBudgetItem`, `setBudgetItemActive`, `saveDebt`, `setDebtActive`, `saveHouseholdMember`, `setHouseholdMemberActive`, `recordStands`, `setHintWaived`, `saveTransaction`, `confirmTransactionDraft`, `setTransactionStatus`, `ingestRevolutDraft`, `importCsvTransactions`), den Tilgungsplan (`debtSchedule`), den lokalen Bestand (`records()`), JSON-Export/-Import (Schema v2, abwärtskompatibel zu v1, in der Oberfläche standardmäßig über `BackupCrypto` verschlüsselt) sowie das Laden/Zurücksetzen anonymer Beispieldaten.

Aktuelle Implementierungen:

- `LocalFinanceRepository` (`data/local/`, aktiv in Debug und Release): speichert lokal in Room/SQLite (`AccuraDatabase` v2 mit getesteter `MIGRATION_1_2` und Tabellen `transactions` sowie `merchant_rules`, unverändertes Schema v2), validiert Eingaben über `Validation` und rechnet über den reinen Kotlin-Kern (`data/kern/`). Schreibaufrufe prüfen optionale `expected`-Schnappschüsse für optimistische Konflikterkennung; `recordStands` und `importCsvTransactions` buchen atomar in einer Transaktion. `ingestRevolutDraft` und `importCsvTransactions` deduplizieren über `dedupeHash` (Unique-Index + Vorabprüfung); `CsvTransactionParser` erkennt zusätzlich weiche Dubletten gegen vorhandene Revolut-Push-Buchungen (`±1` Tag, gleicher Betrag, normalisierter Händler-Match) und wendet `merchant_rules` als Kategorie-Vorschlag an.
- `FakeFinanceRepository` (`src/debug`): liest JSON aus den Assets für den Entwicklungs-Szenario- und Vertragstest-Pfad (`supportsEdits = false`).
- `NotConnectedFinanceRepository`: Platzhalter ohne Verbindung (`Error(NOT_CONNECTED)`).

Ein späterer Convex-Client mit Clerk-Token lässt sich direkt hinter `FinanceRepository` und `AuthGateway` einsetzen; die lokale Oberfläche benötigt bis dahin keine Anmeldung (`LocalAuthGateway`, `canSignOut = false`).

## Modelle und Rechenkern

`data/model/` spiegelt die Fachmodelle (`OverviewModel` inkl. optionalem `weeklyAllowance` & `daysUntilSalary`, `SpendingModel` inkl. `monthlyComparison`, `BudgetModel`, `DebtsModel`, `UpcomingModel`, `HintsModel`, `DebtScheduleModel`, `EditableRecords`) und die Kennzahl `Metric` mit Wert, Art (`MetricKind`: `RECORDED`, `PLANNED`, `ESTIMATED`, `CALCULATED`), Status, Datenalter und Rechenweg (`Step`). `data/kern/` setzt den Rechenkern in reinem Kotlin um (inkl. `AllowanceKern` für Wochen-/Tagesrahmen bis Gehalt, `SpendingKern` mit Cent-genauen Monatssummen, Kategorie-Prozenten per größtem Rest, Budget-vs.-Ist-Vergleich, Monatsvergleich gegen Vormonat & 3-Monats-Schnitt und Monatsverlauf, `RevolutNotificationParser` für DE/EN-Pushs mit 2-Minuten-Deduplizierung, `CsvTransactionParser` für Revolut DE/EN & DKB Giro/Karte, `BackupCrypto` mit `PBKDF2WithHmacSHA256` + `AES/GCM/NoPadding`, sowie Audit 20.10.: Gehaltstag-Regel, aufgelaufene Zinsen bei Ablösesumme, `netWorth` als `ESTIMATED`, abgezahlte Kredite ohne Datenalter-Einfluss, Tilgungsplan und Einspar-Hinweise mit BGB §§ 187, 188 und Fingerabdruck für „Bewusst so“). Alle Modelle sind `@Serializable` (kotlinx.serialization):

- Geld ist `Long` in Cent, Anteile `Int` in Basispunkten. Kein `Float`, kein `Double`.
- Tage und Monate sind `LocalDate` und `YearMonth` (Format `JJJJ-MM-TT`, `JJJJ-MM`). Ein ungültiges Datum ist ein Lesefehler, kein Absturz.
- Enums tragen die Namen des Backends per `@SerialName`. Ein unbekannter Wert lässt sich nicht lesen, es wird nie still ein Standard angenommen.
- Im Betrieb ignoriert `FinanceJson.lenient` unbekannte Felder. Der Vertragstest liest streng.
- `salaryStatus` (`SalaryStatus.SET`/`MISSING`) in `OverviewModel` und `UpcomingModel` ist ein Pflichtfeld ohne Standardwert: Fehlt es, ist die Antwort unlesbar, die App nimmt nie still „gesetzt“ an. Bei `MISSING` haben „Bis Gehalt verfügbar“, Tagesrahmen und „Fällig bis zum Gehalt“ keine Zahl; die Ansichten zeigen dort ruhig „Gehaltstag eintragen“. Der Kontostand bleibt sichtbar.

## Zustände

`ViewState` ist ein `sealed interface`: `Loading`, `Empty`, `Error(kind)`, `Data(model)`, `Stale(model, fetchedAt, reason)`. „Veraltet“ meint hier den letzten bekannten Stand ohne frische Daten (zum Beispiel ohne Netz). Davon getrennt ist das Alter der Zahlen selbst: Es steht im Modell (`Metric.status = stale`, `Stand.stale`) und erscheint als Datenalter-Chip. `ErrorKind` enthält nie Beträge, Namen oder Tokens.

`Empty` entscheidet das Modell (`OverviewModel.isEmpty`, `BudgetStatus.EMPTY`, keine Kredite), nicht die App. „Demnächst“ ist nie `Empty`: Ein fehlender Gehaltstag steht im Modell, die Ansicht sagt „Es fehlt: Gehaltstag“.

## Vertragstest

`src/test/resources/vertrag/<ansicht>-<szenario>.json` sind **Ausgaben des echten Rechenkerns** (`toWire(buildOverview(...))` usw.) für die ausgedachten Testdaten des Backends, in fünf Szenarien: `standard`, `leer`, `negativ`, `veraltet`, `ohne-gehaltstag` (Standarddaten ohne Gehaltstag). Erzeugt mit `scripts/vertragsbeispiele.ts`; der Kopf der Datei erklärt den Aufruf, im selben Repo oder mit einem Backend-Worktree als Quelle, ohne diesen zu ändern. Stand der Beispiele: Backend-Commit `bffc0bc` (PR #2).

`VertragsTest` liest jede Datei **streng**, prüft Kernzahlen gegen die Erwartungen der Convex-Tests (zum Beispiel 904,30 € bis Gehalt, Tagesrahmen 53,19 €), dass negative Stände negativ bleiben, dass „leer“ nichts erfindet, und dass unbekannte Felder und Statuswerte erkannt werden. Ergänzt das Backend ein Feld, schlägt der Test fehl, bis das Modell es kennt.

Die int64-Werte stehen in den Beispielen als JSON-Zahl (Cent liegen weit unter 2^53). Wie der Convex-Client int64 an Kotlin liefert, ist noch nicht geprüft; die Zuordnung gehört in die spätere Convex-Implementierung des Repositories, die Modelle bleiben gleich.
