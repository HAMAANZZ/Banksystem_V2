package com.banking.backend.auth;

import com.banking.backend.support.BackendApiTest;
import com.banking.backend.user.model.Role;
import com.banking.backend.user.model.User;
import com.banking.backend.user.model.UserStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Prüft die Anmeldung mit gespeicherten Passwörtern, Rollen und Benutzerstatus. */
class AuthApiTest extends BackendApiTest {

    @ParameterizedTest
    @EnumSource(Role.class)
    void logsInActiveUsersWithTheirRole(Role role) throws Exception {
        long userId = createUser("alex");
        User user = storedUser(userId);
        user.setRole(role);
        userRepository.save(user);

        mvc.perform(login("alex", TEST_PASSWORD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(userId))
                .andExpect(jsonPath("$.username").value("alex"))
                .andExpect(jsonPath("$.role").value(role.name()))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @ParameterizedTest
    @CsvSource({
            "alex, falsches-passwort",
            "unbekannt, " + TEST_PASSWORD
    })
    void rejectsInvalidCredentialsWithTheSameMessage(String username, String password) throws Exception {
        createUser("alex");

        mvc.perform(login(username, password))
                .andExpect(status().isUnauthorized())
                .andExpect(content().string("Benutzername oder Passwort ist falsch."));
    }

    @Test
    void rejectsDisabledUserWithCorrectPassword() throws Exception {
        long userId = createUser("alex");
        User user = storedUser(userId);
        user.setStatus(UserStatus.DISABLED);
        userRepository.save(user);

        mvc.perform(login("alex", TEST_PASSWORD))
                .andExpect(status().isForbidden())
                .andExpect(content().string("Benutzerkonto ist nicht aktiv."));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"password\": \"" + TEST_PASSWORD + "\"}",
            "{\"username\": \"alex\", \"password\": \" \"}"
    })
    void rejectsMissingOrBlankLoginFields(String body) throws Exception {
        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    void requiresAuthenticationOutsideThePublicRoutes() throws Exception {
        mvc.perform(get("/intern"))
                .andExpect(status().isForbidden());
    }

    private MockHttpServletRequestBuilder login(String username, String password) {
        return post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"username": "%s", "password": "%s"}
                        """.formatted(username, password));
    }
}
