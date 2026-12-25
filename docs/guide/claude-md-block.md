## Fehler nach Guard4j

Regeln für Fehler in dieser Anwendung (Guard4j 1.0). Der Architekturtest prüft die Regeln 1, 3, 4 (Messages von
Exceptions) und 6 mit `Guard4jRules`.

1. Fehler sind Enums mit dem Postfix `Error`: je Bounded Context eines (`{Bc}Error`), dazu höchstens ein
   anwendungsweites (`AppError`). Technische Fehler kommen aus `CoreError`; eigene Kopien davon gibt es nicht.
2. Eine fachliche Regel ist eine eigene Konstante, kein allgemeiner Fehler mit Text:
   `RadarError.TAKE_REQUIRED`, nicht `BUSINESS_RULE_VIOLATION` mit `expose("rule", "TAKE_REQUIRED")`.
3. Geworfen wird `Guard4jException` oder eine Unterklasse davon. Andere Exception-Klassen tragen keinen
   Guard4j-Fehler. Es gibt sie nur, wo gezielt gefangen wird, und sie verlassen den Bounded Context nicht.
4. `expose` geht an den Client. Erlaubt sind die Kennung des betroffenen Objekts unter dem Namen ihres Felds in der API
   (`slug`, `id`, `datei`), fachliche Befunde als Records oder Listen davon, Werte fachlicher Enums und feste
   Begründungen. Nie: Messages von Exceptions, Pfad oder Header des Requests, Konfiguration, Status oder Antworten
   fremder Systeme, Interna wie Git-Refs, personenbezogene Daten anderer Personen.
5. `log` geht nur in die Logzeile des Fehlers: technischer Kontext für den Betrieb, etwa der Status eines fremden
   Systems oder der Name eines Claims. Die Message einer Exception nur, wenn sie keine Fach- oder Personendaten
   enthalten kann.
6. Eine Cause wird übergeben, wenn ihr Stacktrace bei der Diagnose hilft. Wird ein Fehler der
   Kategorie SYSTEM, INTERNAL oder EXTERNAL oder ohne Kategorie auf ERROR geloggt, erscheint ihr Stacktrace mit allen
   Messages im Log; über `guard4j.level-overrides` kann jeder davon auf ERROR steigen, ohne dass sich der Code ändert. Kann eine dieser Messages vertrauliche Daten enthalten, etwa Antworten
   oder Eingaben einer KI, geparste Inhalte von Benutzern oder entschlüsselte Werte, dann ohne Cause und mit einer
   festen Begründung. Die Pakete, in denen das immer gilt, nennt der Architekturtest mit
   `Guard4jRules.noCauseIn(...)`.
7. Validierungsfehler: `field(code, path)` mit dem einfachen Namen des Constraints (`NotBlank`, `Size`), wie bei
   `@Valid`. Felder nie über `expose`.
8. Business-Events gehen über den `Emitter`, Fehler nie.
