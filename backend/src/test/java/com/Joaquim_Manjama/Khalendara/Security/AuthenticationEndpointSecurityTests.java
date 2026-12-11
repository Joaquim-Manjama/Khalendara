package com.Joaquim_Manjama.Khalendara.Security;

import com.Joaquim_Manjama.Khalendara.Repository.UserRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.MapPropertySource;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import java.util.Map;

import static org.mockito.Mockito.mock;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthenticationEndpointSecurityTests {
    @Test
    void staleCookieDoesNotBlockPublicAuthenticationButStillBlocksProtectedEndpoints() throws Exception {
        try (var context = new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test", Map.of(
                    "jwt.secret", "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
                    "app.frontend-origin", "http://localhost:5173")));
            context.register(TestConfiguration.class);
            context.refresh();
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();

            for (String path : new String[]{"/auth/register", "/auth/login"}) {
                mvc.perform(post(path).servletPath(path)
                                .cookie(new Cookie("access_token", "invalid-token")))
                        .andExpect(status().isOk());
                mvc.perform(post(path).servletPath(path)).andExpect(status().isOk());
            }
            mvc.perform(post("/protected").servletPath("/protected")
                            .cookie(new Cookie("access_token", "invalid-token")))
                    .andExpect(status().isUnauthorized());
            mvc.perform(post("/protected").servletPath("/protected"))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Configuration
    @EnableWebMvc
    @Import(SecurityConfigurations.class)
    static class TestConfiguration {
        @Bean UserRepository users() { return mock(UserRepository.class); }
        @Bean TestController controller() { return new TestController(); }
    }

    @RestController
    static class TestController {
        @PostMapping({"/auth/register", "/auth/login", "/protected"})
        String handle() { return "OK"; }
    }
}
