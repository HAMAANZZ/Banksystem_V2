package com.banking.backend.user;

import com.banking.backend.account.model.Account;
import com.banking.backend.account.service.AccountService;
import com.banking.backend.support.BackendApiTest;
import com.banking.backend.user.model.Role;
import com.banking.backend.user.model.User;
import com.banking.backend.user.model.UserStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Prüft die Benutzerverwaltung und die zugehörigen Kontodaten. */
class UserApiTest extends BackendApiTest {

    @Autowired
    private AccountService accountService;

    @Test
    void createsUserWithHashedPasswordAndBankAccount() throws Exception {
        mvc.perform(registration("alex", "alex@example.test"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.username").value("alex"))
                .andExpect(jsonPath("$.email").value("alex@example.test"))
                .andExpect(jsonPath("$.firstName").value("Alex"))
                .andExpect(jsonPath("$.lastName").value("Test"))
                .andExpect(jsonPath("$.geburtstag").value("01.01.2000"))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.createdAt").isString())
                .andExpect(jsonPath("$.password").doesNotExist());

        // Das Konto und der Passwort-Hash müssen nach dem Request gespeichert sein.
        User user = userRepository.findByUsername("alex").orElseThrow();
        assertThat(user.getPassword()).isNotEqualTo(TEST_PASSWORD);
        assertThat(passwordEncoder.matches(TEST_PASSWORD, user.getPassword())).isTrue();
        Account account = storedAccount(user.getId());
        assertThat(account.getAccountNumber()).matches("BK[0-9A-F]{12}");
        assertThat(account.getBalance()).isEqualByComparingTo("0.00");
    }

    @ParameterizedTest
    @CsvSource({
            "existing, other@example.test, Benutzername existiert bereits.",
            "other, existing@example.test, E Mail Adresse existiert bereits."
    })
    void rejectsDuplicateUsernamesAndEmails(String username, String email, String message) throws Exception {
        createUser("existing");

        mvc.perform(registration(username, email))
                .andExpect(status().isConflict())
                .andExpect(content().string(message));

        assertThat(userRepository.count()).isEqualTo(1);
        assertThat(accountRepository.count()).isEqualTo(1);
    }

    @Test
    void listsUsersWithoutPasswords() throws Exception {
        createUser("alex");
        createUser("kim");

        mvc.perform(get("/api/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].username", containsInAnyOrder("alex", "kim")))
                .andExpect(jsonPath("$[0].password").doesNotExist())
                .andExpect(jsonPath("$[1].password").doesNotExist());
    }

    @Test
    void returnsEmptyListWhenNoUsersExist() throws Exception {
        mvc.perform(get("/api/users"))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void disablesAndReactivatesUser() throws Exception {
        long userId = createUser("alex");

        mvc.perform(patch("/api/users/{userId}/disable", userId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISABLED"));
        assertThat(storedUser(userId).getStatus()).isEqualTo(UserStatus.DISABLED);

        mvc.perform(patch("/api/users/{userId}/activate", userId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        assertThat(storedUser(userId).getStatus()).isEqualTo(UserStatus.ACTIVE);
    }

    @Test
    void deletesOnlyTheRequestedUserAccountAndTransactions() throws Exception {
        long userId = createUser("alex");
        long otherUserId = createUser("kim");
        accountService.deposit(userId, new BigDecimal("25.00"));
        accountService.deposit(otherUserId, new BigDecimal("15.00"));
        long accountId = storedAccount(userId).getId();
        long otherAccountId = storedAccount(otherUserId).getId();

        mvc.perform(delete("/api/users/{userId}", userId))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        assertThat(userRepository.findById(userId)).isEmpty();
        assertThat(accountRepository.findById(accountId)).isEmpty();
        assertThat(transactionRepository.findAllByAccountIdOrderByCreatedAtDesc(accountId)).isEmpty();

        // Daten des anderen Benutzers bleiben erhalten.
        assertThat(userRepository.existsById(otherUserId)).isTrue();
        assertThat(storedAccount(otherUserId).getBalance()).isEqualByComparingTo("15.00");
        assertThat(transactionRepository.findAllByAccountIdOrderByCreatedAtDesc(otherAccountId)).hasSize(1);
    }

    @Test
    void deletesUserWithoutBankAccount() throws Exception {
        long userId = createUser("alex");
        accountRepository.delete(storedAccount(userId));

        mvc.perform(delete("/api/users/{userId}", userId))
                .andExpect(status().isNoContent());

        assertThat(userRepository.existsById(userId)).isFalse();
    }

    @ParameterizedTest
    @CsvSource({
            "PATCH, /disable",
            "PATCH, /activate",
            "DELETE, ''"
    })
    void returnsNotFoundForUnknownUsers(String method, String action) throws Exception {
        mvc.perform(request(HttpMethod.valueOf(method), "/api/users/{userId}" + action, Long.MAX_VALUE))
                .andExpect(status().isNotFound())
                .andExpect(content().string("Benutzer wurde nicht gefunden."));
    }

    @ParameterizedTest
    @CsvSource({
            "PATCH, /disable, Ein Administrator kann nicht deaktiviert werden.",
            "PATCH, /activate, Der Administrator muss nicht aktiviert werden.",
            "DELETE, '', Ein Administrator kann nicht gelöscht werden."
    })
    void protectsAdministratorsFromTheseOperations(String method, String action, String message) throws Exception {
        long userId = createUser("admin-test");
        User admin = storedUser(userId);
        admin.setRole(Role.ADMIN);
        userRepository.save(admin);

        mvc.perform(request(HttpMethod.valueOf(method), "/api/users/{userId}" + action, userId))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(message));

        assertThat(storedUser(userId).getRole()).isEqualTo(Role.ADMIN);
        assertThat(storedUser(userId).getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(accountRepository.findByUserId(userId)).isPresent();
    }

    private MockHttpServletRequestBuilder registration(String username, String email) {
        return post("/api/users")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "username": "%s",
                          "email": "%s",
                          "password": "%s",
                          "firstName": "Alex",
                          "lastName": "Test",
                          "geburtstag": "01.01.2000"
                        }
                        """.formatted(username, email, TEST_PASSWORD));
    }
}
