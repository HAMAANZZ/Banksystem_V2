package com.banking.backend.account;

import com.banking.backend.account.model.Account;
import com.banking.backend.account.service.AccountService;
import com.banking.backend.exception.InvalidAmountException;
import com.banking.backend.exception.InvalidTransferException;
import com.banking.backend.support.BackendApiTest;
import com.banking.backend.transaction.model.TransactionType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Prüft Kontostände und Buchungen bei Einzahlungen, Auszahlungen und Überweisungen. */
class AccountApiTest extends BackendApiTest {

    @Autowired
    private AccountService accountService;

    @Test
    void loadsAccountForUser() throws Exception {
        long userId = createUserWithBalance("alex", "42.50");
        Account account = storedAccount(userId);

        mvc.perform(get("/api/accounts/user/{userId}", userId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(account.getId()))
                .andExpect(jsonPath("$.userId").value(userId))
                .andExpect(jsonPath("$.accountNumber").value(account.getAccountNumber()))
                .andExpect(jsonPath("$.balance").value(42.50));
    }

    @Test
    void returnsNotFoundForUnknownAccount() throws Exception {
        mvc.perform(get("/api/accounts/user/{userId}", Long.MAX_VALUE))
                .andExpect(status().isNotFound())
                .andExpect(content().string("Konto wurde nicht gefunden."));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.01", "\"0.01\""})
    void depositsMinimumAmountAndRecordsTransaction(String amount) throws Exception {
        long userId = createUserWithBalance("alex", "10.00");

        mvc.perform(amountRequest("deposit", userId, amount))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(10.01));

        assertBooking(userId, TransactionType.DEPOSIT, "0.01", "10.01");
    }

    @Test
    void withdrawsExactBalanceAndRecordsTransaction() throws Exception {
        long userId = createUserWithBalance("alex", "25.50");

        mvc.perform(amountRequest("withdraw", userId, "\"25.50\""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(0.0));

        assertBooking(userId, TransactionType.WITHDRAWAL, "25.50", "0.00");
    }

    @ParameterizedTest
    @ValueSource(strings = {"deposit", "withdraw"})
    void rejectsBookingForUnknownAccount(String operation) throws Exception {
        mvc.perform(amountRequest(operation, Long.MAX_VALUE, "1.00"))
                .andExpect(status().isNotFound())
                .andExpect(content().string("Konto wurde nicht gefunden."));

        assertThat(transactionRepository.count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "0", "-1", "1.001", "100000000000000000"})
    void rejectsInvalidDepositsBeforeBooking(String amount) throws Exception {
        long userId = createUserWithBalance("alex", "10.00");

        mvc.perform(amountRequest("deposit", userId, amount))
                .andExpect(status().isBadRequest());

        assertUnchangedAccount(userId, "10.00");
    }

    @Test
    void rejectsWithdrawalWithZeroAmount() throws Exception {
        long userId = createUserWithBalance("alex", "10.00");

        mvc.perform(amountRequest("withdraw", userId, "0"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Der Betrag muss mindestens 0,01 Euro sein."));

        assertUnchangedAccount(userId, "10.00");
    }

    @Test
    void rejectsWithdrawalWithInsufficientFunds() throws Exception {
        long userId = createUserWithBalance("alex", "10.00");

        mvc.perform(amountRequest("withdraw", userId, "10.01"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Nicht genügend Guthaben."));

        assertUnchangedAccount(userId, "10.00");
    }

    @Test
    void transfersMoneyAndRecordsBothSides() throws Exception {
        long senderId = createUserWithBalance("alex", "100.00");
        long receiverId = createUserWithBalance("kim", "20.00");
        String receiverNumber = storedAccount(receiverId).getAccountNumber();

        // Leerzeichen um die Empfängernummer werden vor der Suche entfernt.
        mvc.perform(transfer(senderId, " " + receiverNumber + " ", "\"35.25\""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(senderId))
                .andExpect(jsonPath("$.balance").value(64.75));

        assertBooking(senderId, TransactionType.TRANSFER_OUT, "35.25", "64.75");
        assertBooking(receiverId, TransactionType.TRANSFER_IN, "35.25", "55.25");
        assertThat(transactionRepository.count()).isEqualTo(2);
    }

    @Test
    void rejectsTransferWithoutReceiverNumber() throws Exception {
        long senderId = createUserWithBalance("alex", "100.00");

        mvc.perform(transfer(senderId, " ", "5.00"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Empfänger Kontonummer darf nicht leer sein."));

        assertUnchangedAccount(senderId, "100.00");
    }

    @Test
    void rejectsTransferWithNegativeAmount() throws Exception {
        long senderId = createUserWithBalance("alex", "100.00");
        long receiverId = createUser("kim");

        mvc.perform(transfer(senderId, storedAccount(receiverId).getAccountNumber(), "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Der Betrag muss mindestens 0,01 Euro sein."));

        assertUnchangedAccount(senderId, "100.00");
        assertUnchangedAccount(receiverId, "0.00");
    }

    @Test
    void rejectsTransferWhenSenderOrReceiverDoesNotExist() throws Exception {
        long userId = createUserWithBalance("alex", "100.00");

        mvc.perform(transfer(Long.MAX_VALUE, storedAccount(userId).getAccountNumber(), "1.00"))
                .andExpect(status().isNotFound())
                .andExpect(content().string("Senderkonto wurde nicht gefunden."));

        mvc.perform(transfer(userId, "NICHT-VORHANDEN", "1.00"))
                .andExpect(status().isNotFound())
                .andExpect(content().string("Empfängerkonto wurde nicht gefunden."));

        assertUnchangedAccount(userId, "100.00");
    }

    @Test
    void rejectsTransferToOwnAccount() throws Exception {
        long userId = createUserWithBalance("alex", "100.00");

        mvc.perform(transfer(userId, storedAccount(userId).getAccountNumber(), "5.00"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Eine Überweisung auf das eigene Konto ist nicht möglich."));

        assertUnchangedAccount(userId, "100.00");
    }

    @Test
    void rejectsTransferWithInsufficientFunds() throws Exception {
        long senderId = createUserWithBalance("alex", "10.00");
        long receiverId = createUser("kim");

        mvc.perform(transfer(senderId, storedAccount(receiverId).getAccountNumber(), "10.01"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Nicht genügend Guthaben."));

        assertUnchangedAccount(senderId, "10.00");
        assertUnchangedAccount(receiverId, "0.00");
    }

    @Test
    void rollsBackBothBalancesAndBookingsWhenTransferCannotBeSaved() throws Exception {
        long senderId = createUserWithBalance("alex", "10.00");
        // Der Empfängersaldo liegt bereits am Limit der Datenbankspalte.
        long receiverId = createUserWithBalance("kim", "99999999999999999.99");

        mvc.perform(transfer(senderId, storedAccount(receiverId).getAccountNumber(), "0.01"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string("Ein interner Serverfehler ist aufgetreten."));

        assertUnchangedAccount(senderId, "10.00");
        assertUnchangedAccount(receiverId, "99999999999999999.99");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"0", "-1"})
    void rejectsNonPositiveAmountsWhenServiceIsCalledDirectly(BigDecimal amount) {
        // Die Services prüfen Beträge auch bei Aufrufen ohne REST-Validierung.
        assertThatThrownBy(() -> accountService.deposit(Long.MAX_VALUE, amount))
                .isInstanceOf(InvalidAmountException.class);
        assertThatThrownBy(() -> accountService.withdraw(Long.MAX_VALUE, amount))
                .isInstanceOf(InvalidAmountException.class);
        assertThatThrownBy(() -> accountService.transfer(Long.MAX_VALUE, "BKTEST", amount))
                .isInstanceOf(InvalidAmountException.class);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = " ")
    void rejectsMissingReceiverWhenServiceIsCalledDirectly(String receiverNumber) {
        assertThatThrownBy(() -> accountService.transfer(Long.MAX_VALUE, receiverNumber, BigDecimal.ONE))
                .isInstanceOf(InvalidTransferException.class);
    }

    private long createUserWithBalance(String username, String balance) {
        long userId = createUser(username);
        Account account = storedAccount(userId);
        account.setBalance(new BigDecimal(balance));
        accountRepository.save(account);
        return userId;
    }

    private void assertBooking(long userId, TransactionType type, String amount, String balance) {
        Account account = storedAccount(userId);
        assertThat(account.getBalance()).isEqualByComparingTo(balance);
        assertThat(transactionRepository.findAllByAccountIdOrderByCreatedAtDesc(account.getId()))
                .singleElement().satisfies(transaction -> {
                    assertThat(transaction.getType()).isEqualTo(type);
                    assertThat(transaction.getAmount()).isEqualByComparingTo(amount);
                    assertThat(transaction.getBalanceAfter()).isEqualByComparingTo(balance);
                    assertThat(transaction.getCreatedAt()).isNotNull();
                });
    }

    private void assertUnchangedAccount(long userId, String balance) {
        Account account = storedAccount(userId);
        assertThat(account.getBalance()).isEqualByComparingTo(balance);
        assertThat(transactionRepository.findAllByAccountIdOrderByCreatedAtDesc(account.getId())).isEmpty();
    }

    private MockHttpServletRequestBuilder amountRequest(String operation, long userId, String amount) {
        return post("/api/accounts/user/{userId}/" + operation, userId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"amount": %s}
                        """.formatted(amount));
    }

    private MockHttpServletRequestBuilder transfer(long userId, String receiverAccountNumber, String amount) {
        return post("/api/accounts/user/{userId}/transfer", userId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"receiverAccountNumber": "%s", "amount": %s}
                        """.formatted(receiverAccountNumber, amount));
    }
}
