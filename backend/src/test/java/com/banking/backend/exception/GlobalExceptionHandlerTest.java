package com.banking.backend.exception;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.banking.backend.account.controller.AccountController;
import com.banking.backend.account.model.Account;
import com.banking.backend.account.repository.AccountRepository;
import com.banking.backend.account.service.AccountService;
import com.banking.backend.logging.AppLogger;
import com.banking.backend.transaction.repository.TransactionRepository;
import com.banking.backend.transaction.service.TransactionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.MockMakers.PROXY;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Prüft die HTTP-Fehlerantworten und die dazugehörigen Logeinträge. */
@Isolated
class GlobalExceptionHandlerTest {

    private final AccountRepository accountRepository = mock(AccountRepository.class, withSettings().mockMaker(PROXY));
    private final TransactionRepository transactionRepository = mock(TransactionRepository.class, withSettings().mockMaker(PROXY));
    private final Logger appLogger = (Logger) LoggerFactory.getLogger(AppLogger.class);
    private final ListAppender<ILoggingEvent> log = new ListAppender<>();
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        AccountController controller = new AccountController(
                new AccountService(accountRepository, transactionRepository),
                new TransactionService(accountRepository, transactionRepository)
        );
        mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        // Der Appender sammelt die Logeinträge für die Assertions.
        log.start();
        appLogger.addAppender(log);
    }

    @AfterEach
    void stopCapturingLogs() {
        appLogger.detachAppender(log);
        log.stop();
    }

    @Test
    void logsNegativeDepositSentAsTextByTheClient() throws Exception {
        String message = "Der Betrag muss mindestens 0,01 Euro sein.";
        mvc.perform(post("/api/accounts/user/{userId}/deposit", 7)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": \"-1\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(message));

        ILoggingEvent entry = onlyLogEntry();
        assertThat(entry.getLevel()).isEqualTo(Level.WARN);
        assertThat(entry.getFormattedMessage())
                .isEqualTo("HTTP 400 MethodArgumentNotValidException POST /api/accounts/user/{userId}/deposit - " + message);
        verifyNoInteractions(accountRepository, transactionRepository);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"amount\": ", "{\"amount\": \"abc\"}"})
    void logsUnreadableDepositAndReturnsBadRequest(String body) throws Exception {
        String message = "Der Anfrageinhalt ist ungültig.";
        mvc.perform(post("/api/accounts/user/{userId}/deposit", 7)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(message));

        ILoggingEvent entry = onlyLogEntry();
        assertThat(entry.getLevel()).isEqualTo(Level.WARN);
        assertThat(entry.getFormattedMessage()).contains("HTTP 400 HttpMessageNotReadableException", message);
        verifyNoInteractions(accountRepository, transactionRepository);
    }

    @Test
    void logsInsufficientFundsOnceAndReturnsTheBusinessMessage() throws Exception {
        Account account = new Account();
        account.setBalance(BigDecimal.ONE);
        when(accountRepository.findByUserId(7L)).thenReturn(Optional.of(account));

        mvc.perform(post("/api/accounts/user/{userId}/withdraw", 7)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 2}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Nicht genügend Guthaben."));

        ILoggingEvent entry = onlyLogEntry();
        assertThat(entry.getLevel()).isEqualTo(Level.WARN);
        assertThat(entry.getFormattedMessage())
                .isEqualTo("HTTP 400 InsufficientFundsException POST /api/accounts/user/{userId}/withdraw"
                        + " - Nicht genügend Guthaben.");
        assertThat(entry.getThrowableProxy()).isNull();
        verifyNoInteractions(transactionRepository);
    }

    @Test
    void logsTheCauseOfUnexpectedErrorsAndReturnsAGenericMessage() throws Exception {
        when(accountRepository.findByUserId(7L)).thenThrow(new IllegalStateException("Fehler beim Kontozugriff"));

        mvc.perform(get("/api/accounts/user/{userId}", 7))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string("Ein interner Serverfehler ist aufgetreten."));

        ILoggingEvent entry = onlyLogEntry();
        assertThat(entry.getLevel()).isEqualTo(Level.ERROR);
        assertThat(entry.getThrowableProxy().getClassName()).isEqualTo(IllegalStateException.class.getName());
    }

    private ILoggingEvent onlyLogEntry() {
        assertThat(log.list).hasSize(1);
        return log.list.getFirst();
    }
}
