# UML-Klassendiagramm für Banksystem V2

Das Diagramm zeigt, welche Klassen bei Login, Benutzerverwaltung und Kontobewegungen zusammenarbeiten. Die Pfeile zwischen JavaFX und Spring Boot stehen für HTTP-Anfragen mit JSON. Die Pfeile im Backend zeigen, welche Klassen einander verwenden.

```mermaid
classDiagram
    direction TB

    namespace JavaFX {
        class LoginController
        class AdminStartseiteController
        class CreateUserController
        class StartseiteController
    }

    namespace REST_API {
        class AuthController
        class UserController
        class AccountController
    }

    namespace Services {
        class AuthService {
            +login()
        }
        class UserService {
            +getAllUsers()
            +createUser()
            +activateUser()
            +disableUser()
            +deleteUser()
        }
        class AccountService {
            +getAccountByUserId()
            +deposit()
            +withdraw()
            +transfer()
        }
        class TransactionService {
            +getTransactionsByUserId()
        }
    }

    namespace Spring_Data_JPA {
        class UserRepository {
            <<interface>>
        }
        class AccountRepository {
            <<interface>>
        }
        class TransactionRepository {
            <<interface>>
        }
    }

    namespace Datenmodell {
        class User {
            -Long id
            -String username
            -Role role
            -UserStatus status
        }
        class Account {
            -Long id
            -String accountNumber
            -BigDecimal balance
        }
        class BankTransaction {
            -Long id
            -TransactionType type
            -BigDecimal amount
            -BigDecimal balanceAfter
            -LocalDateTime createdAt
        }
    }

    LoginController ..> AuthController : Login
    AdminStartseiteController ..> UserController : verwaltet Benutzer
    CreateUserController ..> UserController : legt Benutzer an
    StartseiteController ..> AccountController : Konto und Historie

    AuthController --> AuthService
    UserController --> UserService
    AccountController --> AccountService
    AccountController --> TransactionService

    AuthService --> UserRepository
    UserService --> UserRepository
    UserService --> AccountRepository
    UserService --> TransactionRepository
    AccountService --> AccountRepository
    AccountService --> TransactionRepository
    TransactionService --> AccountRepository
    TransactionService --> TransactionRepository

    UserRepository ..> User
    AccountRepository ..> Account
    TransactionRepository ..> BankTransaction

    Account "0..1" --> "1" User : gehört zu
    BankTransaction "0..*" --> "1" Account : gehört zu
```

## Wie die Teile zusammenarbeiten

- **Login.** `AuthService` lädt den Benutzer über `UserRepository`, vergleicht das Passwort mit dem gespeicherten Hash und prüft, ob der Status `ACTIVE` ist. Der `LoginController` öffnet anhand der zurückgegebenen Rolle die normale Startseite oder die Admin-Startseite.
- **Benutzerverwaltung.** `UserService` legt Benutzer an, aktiviert, deaktiviert und löscht sie. Beim Anlegen erzeugt der Service in derselben Datenbanktransaktion ein Konto mit Startguthaben null. Beim Löschen entfernt er zuerst die Buchungen des Kontos, danach das Konto und dann den Benutzer.
- **Kontobewegungen.** `AccountService` verarbeitet Einzahlungen, Auszahlungen und Überweisungen. Eine Überweisung ändert beide Kontostände und speichert zwei Buchungen, `TRANSFER_OUT` beim Absender und `TRANSFER_IN` beim Empfänger. Die Änderungen gehören zu einer Datenbanktransaktion. Anschließend aktualisiert `StartseiteController` den angezeigten Kontostand und lädt die Historie neu.
- **Transaktionshistorie.** `AccountController` delegiert das Lesen der Historie an `TransactionService`. Dieser ermittelt das Konto und liefert dessen Buchungen mit der neuesten zuerst. Die Repositories greifen über Spring Data JPA auf PostgreSQL zu.

`0..1` bedeutet, dass die Datenbank pro Benutzer höchstens ein Konto zulässt. Jedes Konto muss genau einem Benutzer gehören. `0..*` bedeutet, dass ein Konto beliebig viele Buchungen haben kann, auch null. Jede Buchung gehört genau zu einem Konto.
