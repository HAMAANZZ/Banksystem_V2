package com.banking.backend.transaction;

import com.banking.backend.account.model.Account;
import com.banking.backend.support.BackendApiTest;
import com.banking.backend.transaction.model.BankTransaction;
import com.banking.backend.transaction.model.TransactionType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Prüft, welche Buchungen die Transaktionshistorie enthält und wie sie sortiert sind. */
class TransactionHistoryApiTest extends BackendApiTest {

    @Test
    void returnsOnlyTransactionsForTheRequestedAccountNewestFirst() throws Exception {
        long userId = createUser("alex");
        Account account = storedAccount(userId);
        Account otherAccount = storedAccount(createUser("kim"));
        LocalDateTime latest = LocalDateTime.of(2026, 1, 10, 12, 30, 1);

        // Die Buchungen werden in einer anderen Reihenfolge als nach Buchungsdatum gespeichert.
        BankTransaction newest = saveTransaction(account, TransactionType.WITHDRAWAL, "2.50", "7.50", latest);
        BankTransaction oldest = saveTransaction(account, TransactionType.DEPOSIT, "5.00", "5.00", latest.minusDays(2));
        BankTransaction middle = saveTransaction(account, TransactionType.DEPOSIT, "5.00", "10.00", latest.minusDays(1));
        saveTransaction(otherAccount, TransactionType.DEPOSIT, "5.00", "5.00", latest.plusDays(1));

        mvc.perform(get("/api/accounts/user/{userId}/transactions", userId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].id").value(newest.getId()))
                .andExpect(jsonPath("$[0].type").value("WITHDRAWAL"))
                .andExpect(jsonPath("$[0].amount").value(2.50))
                .andExpect(jsonPath("$[0].balanceAfter").value(7.50))
                .andExpect(jsonPath("$[0].createdAt").value(latest.toString()))
                .andExpect(jsonPath("$[1].id").value(middle.getId()))
                .andExpect(jsonPath("$[2].id").value(oldest.getId()));
    }

    @Test
    void returnsEmptyHistoryForNewAccount() throws Exception {
        long userId = createUser("alex");

        mvc.perform(get("/api/accounts/user/{userId}/transactions", userId))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void returnsNotFoundWhenAccountDoesNotExist() throws Exception {
        mvc.perform(get("/api/accounts/user/{userId}/transactions", Long.MAX_VALUE))
                .andExpect(status().isNotFound())
                .andExpect(content().string("Konto wurde nicht gefunden."));
    }

    private BankTransaction saveTransaction(
            Account account, TransactionType type, String amount, String balance, LocalDateTime createdAt
    ) {
        BankTransaction transaction = new BankTransaction();
        transaction.setAccount(account);
        transaction.setType(type);
        transaction.setAmount(new BigDecimal(amount));
        transaction.setBalanceAfter(new BigDecimal(balance));
        transaction.setCreatedAt(createdAt);
        return transactionRepository.save(transaction);
    }
}
