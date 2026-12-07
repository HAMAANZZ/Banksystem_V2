package com.banking.backend.support;

import com.banking.backend.account.model.Account;
import com.banking.backend.account.repository.AccountRepository;
import com.banking.backend.transaction.repository.TransactionRepository;
import com.banking.backend.user.dto.CreateUserRequest;
import com.banking.backend.user.model.User;
import com.banking.backend.user.repository.UserRepository;
import com.banking.backend.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

/** Stellt für die API-Tests den Spring-Kontext und eine flüchtige Testdatenbank bereit. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:banksystem-api-tests;MODE=PostgreSQL",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false"
})
@ResourceLock("banksystem-api-test-database")
public abstract class BackendApiTest {

    protected static final String TEST_PASSWORD = "Banktest-123!";

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private UserService userService;
    @Autowired
    protected UserRepository userRepository;
    @Autowired
    protected AccountRepository accountRepository;
    @Autowired
    protected TransactionRepository transactionRepository;
    @Autowired
    protected PasswordEncoder passwordEncoder;

    protected MockMvc mvc;

    @BeforeEach
    void setUpApi() {
        // Fremdschlüssel geben die Reihenfolge beim Löschen vor.
        transactionRepository.deleteAllInBatch();
        accountRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    protected long createUser(String username) {
        CreateUserRequest request = new CreateUserRequest();
        request.setUsername(username);
        request.setEmail(username + "@example.test");
        request.setPassword(TEST_PASSWORD);
        request.setFirstName("Alex");
        request.setLastName("Test");
        request.setGeburtstag("01.01.2000");
        return userService.createUser(request).getId();
    }

    protected User storedUser(long userId) {
        return userRepository.findById(userId).orElseThrow();
    }

    protected Account storedAccount(long userId) {
        return accountRepository.findByUserId(userId).orElseThrow();
    }
}
